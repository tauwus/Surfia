package com.ayomancing.surfia.child.browser

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ayomancing.surfia.classifier.ContentClassifier
import com.ayomancing.surfia.classifier.ImageFormat
import com.ayomancing.surfia.classifier.Verdict
import com.ayomancing.surfia.data.FamilyRepository
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.Visit
import com.ayomancing.surfia.data.model.normalizeDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant

/** The Savior status of the page on screen, shown in the top bar pill. */
enum class PageStatus {
    /** Nothing loaded (start page). */
    Idle,
    /** Loading or being classified; images and videos are hidden. */
    Checking,
    /** The page text was judged safe. */
    Safe,
    /** The page is blocked; the block page is showing. */
    Blocked,
}

/**
 * A blocked page. [committed] is true when the blocked page is in the WebView's history (it
 * started loading), so closing the block page has to go back; false when the navigation was
 * stopped before it happened and the previous page is still underneath.
 */
data class BlockedPage(val url: String, val category: ContentCategory, val committed: Boolean)

data class BrowserUiState(
    /** The page URL ("" on the start page). */
    val url: String = "",
    val loading: Boolean = false,
    /** Load progress, 0..100. */
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val status: PageStatus = PageStatus.Idle,
    /** Non-null while the block page is showing. */
    val blocked: BlockedPage? = null,
)

/** One-off things the screen does to the WebView for the ViewModel. */
sealed interface BrowserCommand {
    data class Load(val url: String) : BrowserCommand
    /** After closing the block page of a page in history: go back (or to the start page). */
    data object GoBack : BrowserCommand
    /** The page text is safe: let videos play and show them. */
    data object MarkPageSafe : BrowserCommand
    data class RevealImages(val ids: List<String>) : BrowserCommand
    data class CoverImages(val ids: List<String>) : BrowserCommand
}

/**
 * Surfia's child browser (Fungsi 1, in-app path). The screen reports WebView events here; this
 * class decides what is blocked, reports incidents and logs visits.
 *
 * - Navigations are checked against the family's rules first ([shouldBlockNavigation]).
 * - Page text is classified after load ([onPageTextExtracted]); a blocked page shows the block
 *   page, creates a Text incident with a screenshot from [setScreenshotSource], and logs a
 *   blocked visit. Safe pages log a visit with their category.
 * - Images are hidden by the page script until checked ([onImagesFound]).
 * - The same URL is not classified or logged again within [RECLASSIFY_WINDOW].
 *
 * Everything except [shouldBlockNavigation] must be called on the main thread.
 *
 * @param loadImage downloads an image and returns a JPEG the classifier accepts, or null.
 */
class BrowserViewModel(
    private val classifier: ContentClassifier,
    private val family: FamilyRepository,
    private val childId: String,
    private val childName: String,
    private val nowProvider: () -> Instant = Instant::now,
    private val loadImage: suspend (src: String, pageUrl: String) -> ByteArray? = ::loadImageForClassifier,
) : ViewModel() {

    private val _state = MutableStateFlow(BrowserUiState())
    val state: StateFlow<BrowserUiState> = _state.asStateFlow()

    private val _commands = Channel<BrowserCommand>(Channel.BUFFERED)

    /** Collected by the screen (one collector). */
    val commands: Flow<BrowserCommand> = _commands.receiveAsFlow()

    private var screenshotSource: (suspend () -> ByteArray?)? = null

    // Verdicts by throttle key; text URLs and image sources share no keys (pages vs. images).
    private val textVerdicts = RecentCache<Verdict>(RECLASSIFY_WINDOW)
    private val textInFlight = mutableSetOf<String>()
    private val ruleBlockLogged = RecentCache<Unit>(RECLASSIFY_WINDOW)

    /** Pages blocked in this session open straight onto the block page (e.g. when going back to one). */
    private val blockedThisSession = mutableMapOf<String, ContentCategory>()

    // Image results last for the whole session: a source is downloaded and classified once.
    private val imageResults = LinkedHashMap<String, Boolean>() // src -> blocked
    private val imagesInFlight = mutableMapOf<String, MutableSet<String>>() // src -> ids waiting

    // Per page (reset in onPageStarted).
    private var page = 0
    private var checksUsed = 0
    private val revealWhenSafe = mutableListOf<String>()
    private var statusBeforeBlock = PageStatus.Idle

    /**
     * The screen sets this while its WebView exists: it returns a JPEG of the visible page
     * (≤ 1080 px wide), or null. Pass null on dispose so the ViewModel doesn't keep the view.
     */
    fun setScreenshotSource(source: (suspend () -> ByteArray?)?) {
        screenshotSource = source
    }

    /** The child pressed Go in the address bar. */
    fun onUrlSubmitted(text: String) {
        val parsed = toBrowserUrl(text) ?: return
        val url = enforceSafeSearch(parsed) ?: parsed
        if (shouldBlockNavigation(url)) {
            onNavigationBlocked(url, committed = false)
            return
        }
        _state.update { it.copy(url = url) }
        _commands.trySend(BrowserCommand.Load(url))
    }

    /**
     * Rule-only check (no network, via [ContentClassifier.ruleVerdict]), safe to call from any
     * thread, including WebView's shouldInterceptRequest thread. True when the family
     * blacklisted the URL's domain. (Pages the classifier blocked earlier in this session are
     * caught in [onPageStarted].)
     */
    fun shouldBlockNavigation(url: String): Boolean {
        if (!isWebUrl(url)) return false
        return classifier.ruleVerdict(url)?.blocked == true
    }

    /**
     * A main-frame navigation the WebView client stopped because [shouldBlockNavigation] said so.
     * [committed]: see [BlockedPage].
     */
    fun onNavigationBlocked(url: String, committed: Boolean) {
        val category = classifier.ruleVerdict(url)?.category?.takeIf { it.isNegative }
            ?: blockedThisSession[throttleKey(url)]
            ?: ContentCategory.Aman
        showBlockPage(url, category, committed)
        val now = nowProvider()
        if (ruleBlockLogged.tryAcquire(throttleKey(url), now, Unit)) {
            logVisit(url, title = "", category = category, blocked = true, now = now)
        }
    }

    /** WebViewClient.onPageStarted. Returns true when the page is blocked (the screen stops loading). */
    fun onPageStarted(url: String): Boolean {
        page++
        checksUsed = 0
        revealWhenSafe.clear()
        if (!isWebUrl(url)) {
            _state.update { it.copy(url = "", loading = false, progress = 0, status = PageStatus.Idle, blocked = null) }
            return false
        }
        _state.update { it.copy(url = url, loading = true, progress = 0, status = PageStatus.Checking, blocked = null) }
        val key = throttleKey(url)
        val earlier = blockedThisSession[key] ?: textVerdicts.get(key, nowProvider())?.takeIf { it.blocked }?.category
        return when {
            shouldBlockNavigation(url) -> {
                onNavigationBlocked(url, committed = true)
                true
            }
            earlier != null -> {
                showBlockPage(url, earlier, committed = true)
                true
            }
            else -> false
        }
    }

    fun onPageFinished(url: String) {
        _state.update { it.copy(loading = false, progress = 100) }
    }

    fun onProgressChanged(progress: Int) {
        _state.update { it.copy(progress = progress.coerceIn(0, 100)) }
    }

    /** WebViewClient.doUpdateVisitedHistory (also covers in-page URL changes of single-page sites). */
    fun onHistoryChanged(url: String?, canGoBack: Boolean, canGoForward: Boolean) {
        _state.update {
            it.copy(
                url = url?.takeIf(::isWebUrl) ?: it.url,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
            )
        }
    }

    /** The page script sent the page's title and visible text (first ~15k characters). */
    fun onPageTextExtracted(url: String, title: String, text: String) {
        if (!isWebUrl(url) || _state.value.blocked != null) return
        val key = throttleKey(url)
        val pageAtStart = page
        val cached = textVerdicts.get(key, nowProvider())
        if (cached != null) {
            applyTextVerdict(url, title, cached, pageAtStart, fresh = false)
            return
        }
        if (!textInFlight.add(key)) return
        viewModelScope.launch {
            // The classifier has its own offline fallback; a failure here is only a last resort.
            val verdict = attempt { classifier.classifyText(url, text) }
            textInFlight.remove(key)
            if (verdict == null) {
                if (page == pageAtStart && _state.value.blocked == null) markPageSafe()
                return@launch
            }
            textVerdicts.put(key, verdict, nowProvider())
            applyTextVerdict(url, title, verdict, pageAtStart, fresh = true)
        }
    }

    /** The page script found loaded images (any size). Decides which to show, check or cover. */
    fun onImagesFound(url: String, images: List<PageImage>) {
        if (images.isEmpty() || _state.value.blocked != null) return
        val pageUrl = url.takeIf(::isWebUrl) ?: _state.value.url
        // A parent whitelist covers the whole site, images included.
        if (pageUrl.isNotEmpty() && classifier.ruleVerdict(pageUrl)?.blocked == false) {
            _commands.trySend(BrowserCommand.RevealImages(images.map { it.id }))
            return
        }
        val plan = planImages(
            images = images,
            statusOf = { src ->
                when {
                    src in imagesInFlight -> ImageCheck.Checking
                    else -> imageResults[src]?.let { blocked -> if (blocked) ImageCheck.Blocked else ImageCheck.Safe }
                }
            },
            checksUsed = checksUsed,
        )
        checksUsed += plan.check.size
        if (plan.reveal.isNotEmpty()) _commands.trySend(BrowserCommand.RevealImages(plan.reveal))
        if (plan.cover.isNotEmpty()) _commands.trySend(BrowserCommand.CoverImages(plan.cover))
        if (plan.revealWhenPageSafe.isNotEmpty()) {
            if (_state.value.status == PageStatus.Safe) {
                _commands.trySend(BrowserCommand.RevealImages(plan.revealWhenPageSafe))
            } else {
                revealWhenSafe += plan.revealWhenPageSafe
            }
        }
        plan.waiting.forEach { (src, ids) -> imagesInFlight[src]?.addAll(ids) }
        plan.check.forEach { (src, ids) ->
            imagesInFlight[src] = ids.toMutableSet()
            checkImage(src, pageUrl)
        }
    }

    /** "Tutup" on the block page (or system back while it shows). */
    fun onCloseBlockPage() {
        val blocked = _state.value.blocked ?: return
        _state.update { it.copy(blocked = null, status = if (blocked.committed) it.status else statusBeforeBlock) }
        if (blocked.committed) _commands.trySend(BrowserCommand.GoBack)
    }

    // ---------------------------------------------------------------------------------------

    private fun applyTextVerdict(url: String, title: String, verdict: Verdict, pageAtStart: Int, fresh: Boolean) {
        val isCurrent = page == pageAtStart
        if (!verdict.blocked) {
            if (isCurrent && _state.value.blocked == null) markPageSafe()
            if (fresh) logVisit(url, title, verdict.category, blocked = false, now = nowProvider())
            return
        }
        blockedThisSession[throttleKey(url)] = verdict.category
        if (!fresh) {
            if (isCurrent) showBlockPage(url, verdict.category, committed = true)
            return
        }
        viewModelScope.launch {
            // Take the evidence first, while the page is still on screen, then block.
            val screenshot = if (isCurrent) captureScreenshot() else null
            if (isCurrent && page == pageAtStart) showBlockPage(url, verdict.category, committed = true)
            val now = nowProvider()
            family.reportIncident(incident(url, verdict, ContentKind.Text, now), screenshot)
            logVisit(url, title, verdict.category, blocked = true, now = now)
        }
    }

    private fun checkImage(src: String, pageUrl: String) {
        val pageAtStart = page
        viewModelScope.launch {
            val jpeg = attempt { loadImage(src, pageUrl) }
            val verdict = jpeg?.let { attempt { classifier.classifyImage(pageUrl.ifEmpty { null }, it, ImageFormat.Jpeg) } }
            val ids = imagesInFlight.remove(src).orEmpty().toList()
            // Can't download or classify: the image stays blurred (fail safe) and may be retried later.
            if (jpeg == null || verdict == null) return@launch
            rememberImage(src, verdict.blocked)
            if (page != pageAtStart || ids.isEmpty()) {
                if (verdict.blocked) reportImage(pageUrl, verdict, jpeg)
                return@launch
            }
            if (verdict.blocked) {
                _commands.trySend(BrowserCommand.CoverImages(ids))
                reportImage(pageUrl, verdict, jpeg)
            } else {
                _commands.trySend(BrowserCommand.RevealImages(ids))
            }
        }
    }

    private suspend fun reportImage(pageUrl: String, verdict: Verdict, jpeg: ByteArray) {
        // The classified image itself is the evidence (a screenshot would only show it blurred).
        family.reportIncident(incident(pageUrl, verdict, ContentKind.Image, nowProvider()), jpeg)
    }

    private fun rememberImage(src: String, blocked: Boolean) {
        imageResults[src] = blocked
        if (imageResults.size > MAX_REMEMBERED_IMAGES) imageResults.remove(imageResults.keys.first())
    }

    private fun markPageSafe() {
        _state.update { it.copy(status = PageStatus.Safe) }
        _commands.trySend(BrowserCommand.MarkPageSafe)
        if (revealWhenSafe.isNotEmpty()) {
            _commands.trySend(BrowserCommand.RevealImages(revealWhenSafe.toList()))
            revealWhenSafe.clear()
        }
    }

    private fun showBlockPage(url: String, category: ContentCategory, committed: Boolean) {
        if (_state.value.blocked == null) statusBeforeBlock = _state.value.status
        _state.update {
            it.copy(
                blocked = BlockedPage(url, category, committed),
                status = PageStatus.Blocked,
                url = if (committed) url else it.url,
            )
        }
    }

    private suspend fun captureScreenshot(): ByteArray? {
        val source = screenshotSource ?: return null
        return attempt { withTimeoutOrNull(SCREENSHOT_TIMEOUT_MS) { source() } }
    }

    /** Runs [block], turning failures (but not cancellation) into null. */
    private inline fun <T> attempt(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun incident(url: String, verdict: Verdict, kind: ContentKind, now: Instant) = Incident(
        id = "",
        childId = childId,
        childName = childName,
        url = url,
        domain = normalizeDomain(url),
        category = verdict.category,
        confidence = verdict.confidence,
        kind = kind,
        screenshotPath = null,
        sourceApp = null,
        createdAt = now,
        decision = Decision.Pending,
    )

    private fun logVisit(url: String, title: String, category: ContentCategory, blocked: Boolean, now: Instant) {
        val visit = Visit(
            id = "",
            childId = childId,
            url = url,
            domain = normalizeDomain(url),
            title = title,
            category = category,
            blocked = blocked,
            sourceApp = null,
            createdAt = now,
        )
        viewModelScope.launch { family.logVisit(visit) }
    }

    private companion object {
        const val SCREENSHOT_TIMEOUT_MS = 2_000L
        const val MAX_REMEMBERED_IMAGES = 500
    }
}
