package com.ayomancing.surfia.child.monitor

import com.ayomancing.surfia.ui.screens.child.BlockReason
import com.ayomancing.surfia.child.browser.RECLASSIFY_WINDOW
import com.ayomancing.surfia.child.browser.RecentCache
import com.ayomancing.surfia.child.browser.isWebUrl
import com.ayomancing.surfia.child.browser.throttleKey
import com.ayomancing.surfia.classifier.ContentClassifier
import com.ayomancing.surfia.classifier.SurfiaContentClassifier
import com.ayomancing.surfia.classifier.DomainKeywords
import com.ayomancing.surfia.classifier.Verdict
import com.ayomancing.surfia.classifier.VerdictSource
import com.ayomancing.surfia.data.FamilyRepository
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.DeviceRole
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.Visit
import com.ayomancing.surfia.data.model.normalizeDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/** The child this device protects right now. */
data class MonitoredChild(val id: String, val name: String)

/** A page the service has to take off the screen. [packageName] is the browser showing it. */
data class BlockedContent(
    val url: String,
    val category: ContentCategory,
    val packageName: String,
    val reason: BlockReason = BlockReason.DetectedPage,
)

/**
 * Who is being protected on this device: the child chosen on Pilih Anak, while their Savior is
 * on. Null on a parent device, before a role is chosen, when signed out (no children) or while
 * Savior is off; the service does nothing then.
 */
internal fun monitoredChild(role: Flow<DeviceRole?>, children: Flow<List<Child>>): Flow<MonitoredChild?> =
    combine(role, children) { deviceRole, list ->
        val id = (deviceRole as? DeviceRole.ChildDevice)?.childId
        list.firstOrNull { it.id == id && it.saviorActive }?.let { MonitoredChild(it.id, it.name) }
    }.distinctUntilChanged()

/**
 * Fungsi 1 for other browsers: decides what [SurfiaAccessibilityService] blocks, reports and
 * logs. The service reads the screen and calls [onUrl], then [onPageText] when asked; this
 * class holds no Android types, so it is unit-tested like the in-app browser's ViewModel.
 *
 * In order, as soon as a page's address shows:
 * 1. **Rules.** A blacklisted page or site is blocked from the URL alone; a whitelisted one
 *    skips the name check.
 * 2. **The site's name** ([ContentClassifier.classifyDomain]): [DomainKeywords] at once, then
 *    the LLM. A negative name blocks the whole site before its page is read, with one site-wide
 *    incident (the parent's decision then covers the site) and one blocked visit. Each domain is
 *    judged once per [DOMAIN_WINDOW]; a failed check is retried after [DOMAIN_RETRY]. The text
 *    check below runs alongside it, never waiting for it.
 * 3. **The page text.** A page is often read while it is still loading (a title and a menu), so
 *    a safe answer on little text is only provisional: the text is read again ([onPageText]
 *    asks for it) and classified again when it has grown a lot, up to [MAX_TEXT_CHECKS] times,
 *    until the page has had [SETTLE_WINDOW] or the child moves on. Only then is the page logged
 *    as a safe visit, once. A blocked page creates a Text incident (no screenshot) and a
 *    blocked visit. A final answer is kept for [RECLASSIFY_WINDOW].
 * - A page blocked earlier stays blocked when it shows again, until the parent allows it (the
 *   whitelist rule wins).
 *
 * Not thread-safe: call everything, and run [scope], on one thread (the service's main thread).
 */
class ScreenMonitor(
    private val classifier: ContentClassifier,
    private val family: FamilyRepository,
    private val scope: CoroutineScope,
    private val child: () -> MonitoredChild?,
    private val onBlock: (BlockedContent) -> Unit,
    private val nowProvider: () -> Instant = Instant::now,
    /** Debug trace of each decision (domains, categories, lengths; never page text). */
    private val log: (String) -> Unit = {},
) {
    /** Final text verdicts by throttle key. */
    private val textVerdicts = RecentCache<Verdict>(RECLASSIFY_WINDOW)
    private val textInFlight = mutableSetOf<String>()
    private val ruleBlockLogged = RecentCache<Unit>(RECLASSIFY_WINDOW)

    /** Pages whose text is still being checked (no final verdict yet), by throttle key. */
    private val pendingPages = LinkedHashMap<String, PendingPage>()

    private val domainVerdicts = RecentCache<Verdict>(DOMAIN_WINDOW, maxSize = MAX_DOMAINS)
    private val domainInFlight = mutableSetOf<String>()
    private val domainRetryAt = HashMap<String, Instant>()

    /** Pages the classifier blocked, by throttle key. The service can run for days, so it is capped. */
    private val blockedPages = LinkedHashMap<String, ContentCategory>()

    /** The page last seen on screen; a verdict only takes a page off the screen if it is still this one. */
    private var currentKey: String? = null
    private var currentUrl: String? = null
    private var currentPackage: String? = null

    private class PendingPage(
        val url: String,
        val startedAt: Instant,
        var packageName: String,
        var title: String = "",
        var checks: Int = 0,
        var checkedLetters: Int = 0,
        /** The latest safe (provisional) answer, if the text was classified at all. */
        var verdict: Verdict? = null,
    )

    /**
     * A browser shows [url]. Blocks it when a rule, its site's name or an earlier verdict says
     * so. Returns true when the page's text is needed next ([onPageText]); false when there is
     * nothing (more) to check.
     */
    fun onUrl(packageName: String, url: String): Boolean {
        val who = child() ?: return false
        if (!isWebUrl(url)) return false
        val key = throttleKey(url)
        val now = nowProvider()
        if (currentKey != key) currentKey?.let { settle(it, now) }
        currentKey = key
        currentUrl = url
        currentPackage = packageName

        val rule = classifier.ruleVerdict(url)
        if (rule?.blocked == true) {
            log("rule blocks ${normalizeDomain(url)} (${rule.category.id})")
            onBlock(BlockedContent(url, rule.category, packageName, BlockReason.ParentRule))
            if (ruleBlockLogged.tryAcquire(key, now, Unit)) {
                scope.launch { family.logVisit(visit(who, url, title = "", rule.category, blocked = true, packageName, now)) }
            }
            return false
        }
        if (rule != null) {
            // Whitelisted, possibly after the parent allowed a page blocked earlier.
            blockedPages.remove(key)
        } else {
            val earlier = blockedPages[key] ?: textVerdicts.get(key, now)?.takeIf { it.blocked }?.category
            if (earlier != null) {
                log("blocked earlier: ${normalizeDomain(url)} (${earlier.id})")
                onBlock(BlockedContent(url, earlier, packageName))
                return false
            }
            if (checkSite(who, packageName, url, now)) return false
        }
        return textVerdicts.get(key, now) == null
    }

    /**
     * Judges the site of [url] by its name. True when it is blocked right now (a cached verdict,
     * or [DomainKeywords], which answers without suspending); an LLM answer may block it later.
     */
    private fun checkSite(who: MonitoredChild, packageName: String, url: String, now: Instant): Boolean {
        val domain = normalizeDomain(url)
        if (domain.isEmpty()) return false
        domainVerdicts.get(domain, now)?.let { verdict ->
            if (!verdict.blocked) return false
            log("site blocked earlier: $domain (${verdict.category.id})")
            onBlock(BlockedContent(url, verdict.category, packageName, BlockReason.DetectedSite))
            return true
        }
        if (domain in domainInFlight || domainRetryAt[domain]?.let { now.isBefore(it) } == true) return false
        domainInFlight += domain
        var blockedNow = false
        // UNDISPATCHED: a keyword hit returns without suspending, so it blocks before onUrl returns.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val verdict = try {
                classifier.classifyDomain(domain)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } finally {
                domainInFlight.remove(domain)
            }
            val at = nowProvider()
            if (verdict == null) {
                log("site check failed for $domain; page text only")
                domainRetryAt[domain] = at.plus(DOMAIN_RETRY)
                return@launch
            }
            domainRetryAt.remove(domain)
            domainVerdicts.put(domain, verdict, at)
            log("site verdict for $domain: ${verdict.category.id} blocked=${verdict.blocked} source=${verdict.source}")
            if (!verdict.blocked) return@launch
            // The page text of this site no longer matters.
            pendingPages.keys.removeAll { normalizeDomain(it) == domain }
            val shownUrl = currentUrl
            val shownPackage = currentPackage
            if (shownUrl != null && shownPackage != null && normalizeDomain(shownUrl) == domain && child() != null) {
                blockedNow = true
                onBlock(BlockedContent(shownUrl, verdict.category, shownPackage, BlockReason.DetectedSite))
            }
            if (verdict.notifyParent) {
                family.reportIncident(incident(who, url, verdict, packageName, at, siteWide = true), screenshot = null)
            }
            family.logVisit(visit(who, url, title = "", verdict.category, blocked = true, packageName, at))
        }
        return blockedNow
    }

    private fun siteBlocked(url: String, now: Instant): Boolean =
        domainVerdicts.get(normalizeDomain(url), now)?.blocked == true

    /**
     * The visible text of the page at [url]. Returns true when the page should be read again a
     * little later: its text is still being checked and may still be loading.
     */
    fun onPageText(packageName: String, url: String, title: String, text: String): Boolean {
        val who = child() ?: return false
        if (!isWebUrl(url)) return false
        val key = throttleKey(url)
        val now = nowProvider()
        if (textVerdicts.get(key, now) != null || siteBlocked(url, now)) return false
        val page = pendingPages[key] ?: PendingPage(url, now, packageName).also { remember(key, it) }
        page.packageName = packageName
        if (title.isNotBlank()) page.title = title
        if (key in textInFlight) return true

        val letters = letterCount(text)
        val grown = page.checks == 0 ||
            (letters >= page.checkedLetters * 2 && letters >= page.checkedLetters + MIN_TEXT_GROWTH)
        if (letters < SurfiaContentClassifier.MIN_TEXT_CHARS || page.checks >= MAX_TEXT_CHECKS || !grown) {
            // Nothing new to judge: done once the page has had time to load.
            if (Duration.between(page.startedAt, now) < SETTLE_WINDOW) return true
            settle(key, now)
            return false
        }

        page.checks++
        page.checkedLetters = letters
        textInFlight += key
        scope.launch {
            val result = try {
                classifier.classifyText(url, text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The classifier has its own offline fallback; a failure here is only a last resort.
                null
            } finally {
                textInFlight.remove(key)
            }
            log("verdict for ${normalizeDomain(url)} on $letters letters (check ${page.checks}): ${result?.category?.id} blocked=${result?.blocked} source=${result?.source}")
            val verdict = result ?: return@launch
            val at = nowProvider()
            if (siteBlocked(url, at)) return@launch
            if (!verdict.blocked) {
                page.verdict = verdict
                // Enough text to trust, or the child already moved on: final.
                if (letters >= FULL_TEXT_LETTERS || pendingPages[key] !== page) {
                    pendingPages[key] = page
                    settle(key, at)
                }
                return@launch
            }
            pendingPages.remove(key)
            textVerdicts.put(key, verdict, at)
            rememberBlocked(key, verdict.category)
            // Only if the child is still on that page (and still protected); otherwise it is
            // blocked when it shows again.
            if (currentKey == key && child() != null) onBlock(BlockedContent(url, verdict.category, page.packageName))
            if (verdict.notifyParent) family.reportIncident(incident(who, url, verdict, page.packageName, at), screenshot = null)
            family.logVisit(visit(who, url, page.title, verdict.category, blocked = true, page.packageName, at))
        }
        return true
    }

    /** Ends the text check of [key]: a safe answer becomes final and is logged as one visit. */
    private fun settle(key: String, now: Instant) {
        val page = pendingPages.remove(key) ?: return
        // Still being classified: its answer settles it when it comes back (no longer pending).
        if (key in textInFlight) return
        val verdict = page.verdict
        if (verdict == null) {
            // Never had enough text to judge; stop reading it for a while.
            textVerdicts.put(key, UNJUDGED, now)
            return
        }
        textVerdicts.put(key, verdict, now)
        val who = child() ?: return
        scope.launch { family.logVisit(visit(who, page.url, page.title, verdict.category, blocked = false, page.packageName, now)) }
    }

    private fun remember(key: String, page: PendingPage) {
        pendingPages[key] = page
        if (pendingPages.size > MAX_PENDING_PAGES) pendingPages.remove(pendingPages.keys.first())
    }

    private fun rememberBlocked(key: String, category: ContentCategory) {
        blockedPages[key] = category
        if (blockedPages.size > MAX_BLOCKED_PAGES) blockedPages.remove(blockedPages.keys.first())
    }

    private fun letterCount(text: String): Int = text.count { it.isLetterOrDigit() }

    private fun incident(
        who: MonitoredChild,
        url: String,
        verdict: Verdict,
        packageName: String,
        now: Instant,
        siteWide: Boolean = false,
    ) = Incident(
        id = "",
        childId = who.id,
        childName = who.name,
        url = url,
        domain = normalizeDomain(url),
        category = verdict.category,
        confidence = verdict.confidence,
        kind = ContentKind.Text,
        screenshotPath = null,
        sourceApp = packageName,
        createdAt = now,
        decision = Decision.Pending,
        siteWide = siteWide,
    )

    private fun visit(
        who: MonitoredChild,
        url: String,
        title: String,
        category: ContentCategory,
        blocked: Boolean,
        packageName: String,
        now: Instant,
    ) = Visit(
        id = "",
        childId = who.id,
        url = url,
        domain = normalizeDomain(url),
        title = title,
        category = category,
        blocked = blocked,
        sourceApp = packageName,
        createdAt = now,
    )

    private companion object {
        const val MAX_BLOCKED_PAGES = 500
        const val MAX_PENDING_PAGES = 50
        const val MAX_DOMAINS = 500

        /** A site's name is judged once per this window. */
        val DOMAIN_WINDOW: Duration = Duration.ofHours(6)

        /** After a failed name check (LLM unreachable), wait this long before asking again. */
        val DOMAIN_RETRY: Duration = Duration.ofSeconds(30)

        /** Safe text with at least this many letters is trusted at once. */
        const val FULL_TEXT_LETTERS = 600

        /** Text is classified again only when it at least doubled and grew by this many letters. */
        const val MIN_TEXT_GROWTH = 200

        /** At most this many text checks per page while it loads. */
        const val MAX_TEXT_CHECKS = 3

        /** How long a page may keep loading before its last safe answer counts as final. */
        val SETTLE_WINDOW: Duration = Duration.ofSeconds(8)

        /** Marks a page whose text never got long enough to judge. */
        val UNJUDGED = Verdict(ContentCategory.Aman, 0f, emptyMap(), blocked = false, source = VerdictSource.Keyword)
    }
}
