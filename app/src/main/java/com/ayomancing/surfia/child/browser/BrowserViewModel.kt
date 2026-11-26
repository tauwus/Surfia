package com.ayomancing.surfia.child.browser

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ayomancing.surfia.classifier.ContentClassifier
import com.ayomancing.surfia.classifier.DomainKeywords
import com.ayomancing.surfia.classifier.SurfiaContentClassifier
import com.ayomancing.surfia.classifier.ImageFormat
import com.ayomancing.surfia.classifier.Verdict
import com.ayomancing.surfia.classifier.VerdictSource
import com.ayomancing.surfia.ui.screens.child.BlockReason
import com.ayomancing.surfia.data.FamilyRepository
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.Visit
import com.ayomancing.surfia.data.model.normalizeDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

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
data class BlockedPage(
    val url: String,
    val category: ContentCategory,
    val committed: Boolean,
    /** Why: picks the block page's message. */
    val reason: BlockReason = BlockReason.DetectedPage,
)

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
    /** Debug trace of each decision (domains, categories, probabilities; never page text). */
    private val log: (String) -> Unit = {},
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

    // Text checks per page (throttle key): letters judged last time and how many checks ran.
    private val textLetters = mutableMapOf<String, Int>()
    private val textChecks = mutableMapOf<String, Int>()

    /** A safe page judged on little text: logged as a visit when the page is left (once). */
    private var pendingSafeVisit: Visit? = null
    private val ruleBlockLogged = RecentCache<Unit>(RECLASSIFY_WINDOW)

    /** Pages blocked in this session open straight onto the block page (e.g. when going back to one). */
    private val blockedThisSession = mutableMapOf<String, ContentCategory>()

    // Image results last for the whole session: a source is downloaded and classified once.
    private val imageResults = LinkedHashMap<String, Boolean>() // src -> blocked

    /** Harmful image sources, read by WebView's request thread so they aren't even downloaded again. */
    private val blockedImageSources: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** At most this many images are downloaded and classified at once (the Worker has a rate limit). */
    private val imageChecks = Semaphore(MAX_PARALLEL_IMAGE_CHECKS)

    /** Start times (epoch ms) of image checks in the last minute, for [MAX_IMAGE_CHECKS_PER_MINUTE]. */
    private val imageCheckTimes = ArrayDeque<Long>()

    /** The page (counter) that already sent an image incident: one per page, not one per thumbnail. */
    private var imageIncidentPage = -1

    // Site names judged in this session (by the LLM; keyword hits need no memory).
    private val siteVerdicts = mutableMapOf<String, Verdict>()
    private val sitesInFlight = mutableSetOf<String>()
    private val siteIncidentReported = mutableSetOf<String>()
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
        checkSite(url)
        _commands.trySend(BrowserCommand.Load(url))
    }

    /** A link or redirect in the page is about to open [url] in the main frame (main thread). */
    fun onNavigationStarting(url: String) {
        if (isWebUrl(url)) checkSite(url)
    }

    /**
     * Rule-only check (no network, via [ContentClassifier.ruleVerdict]), safe to call from any
     * thread, including WebView's shouldInterceptRequest thread. True when the family
     * blacklisted the URL's domain. (Pages the classifier blocked earlier in this session are
     * caught in [onPageStarted].)
     */
    fun shouldBlockNavigation(url: String): Boolean = navigationBlock(url) != null

    /**
     * Why [url] is blocked before it loads, or null: a blacklist rule ([BlockReason.ParentRule]),
     * or a site name on [DomainKeywords] ([BlockReason.DetectedSite]) unless the parent allowed
     * it. No network; safe on any thread (also for subresources such as ad frames and images).
     */
    private fun navigationBlock(url: String): Pair<ContentCategory, BlockReason>? {
        if (!isWebUrl(url)) return null
        val rule = classifier.ruleVerdict(url)
        if (rule != null) return if (rule.blocked) rule.category to BlockReason.ParentRule else null
        val category = DomainKeywords.match(normalizeDomain(url)) ?: return null
        return category to BlockReason.DetectedSite
    }

    /** True for an image source already judged harmful in this session. Any thread. */
    fun isBlockedImage(src: String): Boolean = src in blockedImageSources

    /**
     * A main-frame navigation the WebView client stopped because [shouldBlockNavigation] said so.
     * [committed]: see [BlockedPage].
     */
    fun onNavigationBlocked(url: String, committed: Boolean) {
        val block = navigationBlock(url)
        val category = block?.first?.takeIf { it.isNegative }
            ?: blockedThisSession[throttleKey(url)]
            ?: ContentCategory.Aman
        val reason = block?.second ?: BlockReason.ParentRule
        showBlockPage(url, category, committed, reason)
        val now = nowProvider()
        if (reason == BlockReason.DetectedSite) {
            reportSite(url, Verdict(category, 1f, mapOf(category to 1f), blocked = true, source = VerdictSource.Keyword), now)
        } else if (ruleBlockLogged.tryAcquire(throttleKey(url), now, Unit)) {
            logVisit(url, title = "", category = category, blocked = true, now = now)
        }
    }

    /** WebViewClient.onPageStarted. Returns true when the page is blocked (the screen stops loading). */
    fun onPageStarted(url: String): Boolean {
        flushPendingVisit()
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
            siteVerdicts[normalizeDomain(url)]?.blocked == true -> {
                showBlockPage(url, siteVerdicts.getValue(normalizeDomain(url)).category, committed = true, BlockReason.DetectedSite)
                true
            }
            else -> {
                checkSite(url)
                false
            }
        }
    }

    /**
     * Asks the LLM about the site's name as soon as it is opened, before its page loads (the page text is checked as usual
     * meanwhile). A negative answer blocks the page if it is still on screen and reports the
     * site once. Skipped for sites the parent allowed. A failed check is simply tried again on
     * the next page of that site.
     */
    private fun checkSite(url: String) {
        val domain = normalizeDomain(url)
        if (domain.isEmpty() || domain in siteVerdicts || !sitesInFlight.add(domain)) return
        if (classifier.ruleVerdict(url) != null) {
            sitesInFlight.remove(domain)
            return
        }
        viewModelScope.launch {
            val verdict = attempt { classifier.classifyDomain(domain) }
            sitesInFlight.remove(domain)
            log("site $domain: ${verdict?.describe() ?: "check failed"}")
            verdict ?: return@launch
            siteVerdicts[domain] = verdict
            if (!verdict.blocked) return@launch
            val now = nowProvider()
            // Still on (or still opening) that site: block it now. The page may not have started yet.
            val shown = _state.value.url
            if (normalizeDomain(shown) == domain && _state.value.blocked == null) {
                showBlockPage(shown, verdict.category, committed = true, BlockReason.DetectedSite)
            }
            reportSite(url, verdict, now)
        }
    }

    /**
     * One blocked visit per site, and one site-wide incident (the decision then covers the site)
     * when the parent is to be told ([Verdict.notifyParent]).
     */
    private fun reportSite(url: String, verdict: Verdict, now: Instant) {
        val domain = normalizeDomain(url)
        if (!siteIncidentReported.add(domain)) return
        if (verdict.notifyParent) {
            viewModelScope.launch {
                family.reportIncident(incident(url, verdict, ContentKind.Text, now).copy(siteWide = true), screenshot = null)
            }
        }
        logVisit(url, title = "", category = verdict.category, blocked = true, now = now)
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
        val letters = text.count { it.isLetterOrDigit() }
        // Too little to judge (a page still loading): wait for more instead of calling it safe.
        if (letters < SurfiaContentClassifier.MIN_TEXT_CHARS) return
        val cached = textVerdicts.get(key, nowProvider())
        if (cached != null && !worthCheckingAgain(key, cached, letters)) {
            applyTextVerdict(url, title, cached, pageAtStart, fresh = false, letters = letters)
            return
        }
        if (!textInFlight.add(key)) return
        textLetters[key] = letters
        textChecks[key] = (textChecks[key] ?: 0) + 1
        viewModelScope.launch {
            // The classifier has its own offline fallback; a failure here is only a last resort.
            val verdict = attempt { classifier.classifyText(url, text) }
            textInFlight.remove(key)
            log("text ${normalizeDomain(url)} (${text.count { it.isLetterOrDigit() }} letters): ${verdict?.describe()}")
            if (verdict == null) {
                if (page == pageAtStart && _state.value.blocked == null) markPageSafe()
                return@launch
            }
            textVerdicts.put(key, verdict, nowProvider())
            applyTextVerdict(url, title, verdict, pageAtStart, fresh = true, letters = letters)
        }
    }

    /**
     * A page judged safe on little text (read while loading) is judged again once its text at
     * least doubled and grew by [MIN_TEXT_GROWTH] letters, at most [MAX_TEXT_CHECKS] times.
     */
    private fun worthCheckingAgain(key: String, cached: Verdict, letters: Int): Boolean {
        val before = textLetters[key] ?: return false
        return !cached.blocked && before < FULL_TEXT_LETTERS && (textChecks[key] ?: 0) < MAX_TEXT_CHECKS &&
            letters >= before * 2 && letters >= before + MIN_TEXT_GROWTH
    }

    private fun flushPendingVisit() {
        val visit = pendingSafeVisit ?: return
        pendingSafeVisit = null
        viewModelScope.launch { family.logVisit(visit) }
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
                val key = imageKey(src)
                when {
                    key in imagesInFlight -> ImageCheck.Checking
                    else -> imageResults[key]?.let { blocked -> if (blocked) ImageCheck.Blocked else ImageCheck.Safe }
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
        plan.waiting.forEach { (src, ids) -> imagesInFlight[imageKey(src)]?.addAll(ids) }
        plan.check.forEach { (src, ids) ->
            imagesInFlight[imageKey(src)] = ids.toMutableSet()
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

    private fun applyTextVerdict(
        url: String,
        title: String,
        verdict: Verdict,
        pageAtStart: Int,
        fresh: Boolean,
        letters: Int = FULL_TEXT_LETTERS,
    ) {
        val isCurrent = page == pageAtStart
        if (!verdict.blocked) {
            if (isCurrent && _state.value.blocked == null) markPageSafe()
            if (fresh) {
                // One visit per page: at once when the text was complete, else when the page is
                // left (a later check of the loaded text may still block it).
                val visit = visit(url, title, verdict.category, blocked = false, now = nowProvider())
                if (letters >= FULL_TEXT_LETTERS || !isCurrent) {
                    if (pendingSafeVisit?.url == url) pendingSafeVisit = null
                    viewModelScope.launch { family.logVisit(visit) }
                } else {
                    pendingSafeVisit = visit
                }
            }
            return
        }
        if (pendingSafeVisit?.url == url) pendingSafeVisit = null
        blockedThisSession[throttleKey(url)] = verdict.category
        if (!fresh) {
            if (isCurrent) showBlockPage(url, verdict.category, committed = true)
            return
        }
        viewModelScope.launch {
            // Take the evidence first, while the page is still on screen, then block. No evidence
            // is needed when the parent isn't told.
            val screenshot = if (isCurrent && verdict.notifyParent) captureScreenshot() else null
            if (isCurrent && page == pageAtStart) showBlockPage(url, verdict.category, committed = true)
            val now = nowProvider()
            if (verdict.notifyParent) family.reportIncident(incident(url, verdict, ContentKind.Text, now), screenshot)
            logVisit(url, title, verdict.category, blocked = true, now = now)
        }
    }

    private fun checkImage(src: String, pageUrl: String) {
        val pageAtStart = page
        viewModelScope.launch {
            var retries = 0
            var jpeg: ByteArray?
            var verdict: Verdict?
            while (true) {
                val result = imageChecks.withPermit {
                    awaitImageSlot()
                    val bytes = attempt { loadImage(src, pageUrl) }
                    bytes to bytes?.let { attempt { classifier.classifyImage(pageUrl.ifEmpty { null }, it, ImageFormat.Jpeg) } }
                }
                jpeg = result.first
                verdict = result.second
                // The LLM didn't answer (offline, rate limit): ask again a little later while the page is open.
                val unjudged = jpeg != null && (verdict == null || verdict.source == VerdictSource.Unavailable)
                if (!unjudged || retries >= IMAGE_RETRY_DELAYS_MS.size || page != pageAtStart) break
                log("image ${normalizeDomain(src)} …${src.takeLast(12)}: not judged, retrying")
                delay(IMAGE_RETRY_DELAYS_MS[retries++])
            }
            val ids = imagesInFlight.remove(imageKey(src)).orEmpty().toList()
            val covered = verdict != null && shouldCoverImage(verdict)
            log(
                "image ${normalizeDomain(src)} …${src.takeLast(12)} for ${normalizeDomain(pageUrl)}: " +
                    when {
                        jpeg == null -> "not downloaded"
                        verdict == null -> "check failed"
                        else -> verdict.describe()
                    },
            )
            // Can't download, or the LLM couldn't answer (offline, rate limit): nothing was judged, so
            // the image stays blurred (fail safe), isn't remembered, and may be retried later.
            if (jpeg == null || verdict == null || verdict.source == VerdictSource.Unavailable) return@launch
            rememberImage(src, covered)
            // The LLM decides: cover the image (censor) or block the whole page (blocked), and
            // whether the parent is told. Covering quietly keeps a page of borderline thumbnails
            // from flooding the parent with reports.
            if (verdict.blocked && verdict.source != VerdictSource.Rule) blockPageForImage(pageUrl, verdict, pageAtStart)
            if (page != pageAtStart || ids.isEmpty()) {
                if (verdict.notifyParent) reportImage(pageUrl, verdict, jpeg, pageAtStart)
                return@launch
            }
            if (covered) {
                _commands.trySend(BrowserCommand.CoverImages(ids))
                if (verdict.notifyParent) reportImage(pageUrl, verdict, jpeg, pageAtStart)
            } else {
                _commands.trySend(BrowserCommand.RevealImages(ids))
            }
        }
    }

    /**
     * An image so severe that the LLM blocked its whole page. Only while the child is still on that
     * page; the page is remembered so a reload or Back shows the block page again (the image itself
     * is not downloaded again, so it would not be judged again).
     */
    private fun blockPageForImage(pageUrl: String, verdict: Verdict, forPage: Int) {
        if (pageUrl.isEmpty()) return
        val key = throttleKey(pageUrl)
        if (blockedThisSession.containsKey(key)) return
        blockedThisSession[key] = verdict.category
        if (pendingSafeVisit?.url == pageUrl) pendingSafeVisit = null
        if (page == forPage && _state.value.blocked == null) showBlockPage(pageUrl, verdict.category, committed = true)
        logVisit(pageUrl, title = "", category = verdict.category, blocked = true, now = nowProvider())
    }

    /** One image incident per page: a results page full of harmful thumbnails is one report. */
    private suspend fun reportImage(pageUrl: String, verdict: Verdict, jpeg: ByteArray, forPage: Int) {
        if (imageIncidentPage == forPage) return
        imageIncidentPage = forPage
        // The classified image itself is the evidence (a screenshot would only show it blurred).
        family.reportIncident(incident(pageUrl, verdict, ContentKind.Image, nowProvider()), jpeg)
    }

    /**
     * Waits until fewer than [MAX_IMAGE_CHECKS_PER_MINUTE] image checks started in the last minute.
     * The Worker allows 60 calls a minute per account for text, site names and images together,
     * so images keep a share and page text and site checks are never starved by a long scroll.
     */
    private suspend fun awaitImageSlot() {
        while (true) {
            val now = nowProvider().toEpochMilli()
            while (imageCheckTimes.isNotEmpty() && now - imageCheckTimes.first() >= 60_000) imageCheckTimes.removeFirst()
            if (imageCheckTimes.size < MAX_IMAGE_CHECKS_PER_MINUTE) {
                imageCheckTimes.addLast(now)
                return
            }
            delay(60_000 - (now - imageCheckTimes.first()) + 50)
        }
    }

    /**
     * An image is covered when the verdict hides it: the LLM censored it or blocked its page, or a
     * parent rule blocks the site. There is no threshold.
     */
    private fun shouldCoverImage(verdict: Verdict): Boolean = verdict.hidden

    private fun rememberImage(src: String, blocked: Boolean) {
        imageResults[imageKey(src)] = blocked
        if (imageResults.size > MAX_REMEMBERED_IMAGES) imageResults.remove(imageResults.keys.first())
        // Only http(s) sources reach shouldInterceptRequest; data: URIs would just hold memory.
        if (blocked && isWebUrl(src)) {
            blockedImageSources += src
            if (blockedImageSources.size > MAX_REMEMBERED_IMAGES) {
                blockedImageSources.iterator().let { it.next(); it.remove() }
            }
        }
    }

    private fun markPageSafe() {
        _state.update { it.copy(status = PageStatus.Safe) }
        _commands.trySend(BrowserCommand.MarkPageSafe)
        if (revealWhenSafe.isNotEmpty()) {
            _commands.trySend(BrowserCommand.RevealImages(revealWhenSafe.toList()))
            revealWhenSafe.clear()
        }
    }

    private fun showBlockPage(
        url: String,
        category: ContentCategory,
        committed: Boolean,
        reason: BlockReason = BlockReason.DetectedPage,
    ) {
        if (_state.value.blocked == null) statusBeforeBlock = _state.value.status
        _state.update {
            it.copy(
                blocked = BlockedPage(url, category, committed, reason),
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
        val visit = visit(url, title, category, blocked, now)
        viewModelScope.launch { family.logVisit(visit) }
    }

    private fun visit(url: String, title: String, category: ContentCategory, blocked: Boolean, now: Instant) = Visit(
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

    /** "judi blocked (judi 0.72, pornografi 0.03, …) via the LLM", for the debug trace. */
    private fun Verdict.describe(): String {
        val top = probabilities.entries.sortedByDescending { it.value }.take(3)
            .joinToString { "${it.key.id} ${"%.2f".format(java.util.Locale.ROOT, it.value)}" }
        if (source == VerdictSource.Unavailable) return "not judged (the LLM didn't answer): stays hidden"
        val shown = when {
            blocked -> "BLOCKED"
            censor -> "censored"
            else -> "shown"
        }
        return "${category.id} $shown${if (notifyParent) ", parent told" else ""} ($top) via $source"
    }

    internal companion object {
        const val SCREENSHOT_TIMEOUT_MS = 2_000L
        const val MAX_REMEMBERED_IMAGES = 500
        const val MAX_PARALLEL_IMAGE_CHECKS = 3


        /** Image checks started per minute; the rest of the Worker's 60 a minute is for text and sites. */
        const val MAX_IMAGE_CHECKS_PER_MINUTE = 30

        /** Waits before asking again about an image the LLM didn't answer for. */
        val IMAGE_RETRY_DELAYS_MS = longArrayOf(3_000, 10_000)

        /** Safe text with at least this many letters counts as the whole page. */
        const val FULL_TEXT_LETTERS = 600
        const val MIN_TEXT_GROWTH = 200
        const val MAX_TEXT_CHECKS = 3
    }
}
