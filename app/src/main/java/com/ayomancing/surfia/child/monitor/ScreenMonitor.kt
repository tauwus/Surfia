package com.ayomancing.surfia.child.monitor

import com.ayomancing.surfia.child.browser.RECLASSIFY_WINDOW
import com.ayomancing.surfia.child.browser.RecentCache
import com.ayomancing.surfia.child.browser.isWebUrl
import com.ayomancing.surfia.child.browser.throttleKey
import com.ayomancing.surfia.classifier.ContentClassifier
import com.ayomancing.surfia.classifier.SurfiaContentClassifier
import com.ayomancing.surfia.classifier.Verdict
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.Instant

/** The child this device protects right now. */
data class MonitoredChild(val id: String, val name: String)

/** A page the service has to take off the screen. [packageName] is the browser showing it. */
data class BlockedContent(val url: String, val category: ContentCategory, val packageName: String)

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
 * - A blacklisted domain is blocked as soon as its URL shows, before any text is read.
 * - Otherwise the visible page text is classified, at most once per URL per [RECLASSIFY_WINDOW].
 *   A blocked page creates a Text incident (no screenshot) and a blocked visit; a safe page
 *   logs a visit with its category.
 * - A page blocked earlier stays blocked when it shows again, until the parent allows its
 *   domain (the whitelist rule wins).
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
    private val textVerdicts = RecentCache<Verdict>(RECLASSIFY_WINDOW)
    private val textInFlight = mutableSetOf<String>()
    private val ruleBlockLogged = RecentCache<Unit>(RECLASSIFY_WINDOW)

    /** Pages the classifier blocked, by throttle key. The service can run for days, so it is capped. */
    private val blockedPages = LinkedHashMap<String, ContentCategory>()

    /** The page last seen on screen; a verdict only takes a page off the screen if it is still this one. */
    private var currentKey: String? = null

    /**
     * A browser shows [url]. Blocks it when a rule or an earlier verdict says so. Returns true
     * when the page's text is needed next ([onPageText]); false when there is nothing to check.
     */
    fun onUrl(packageName: String, url: String): Boolean {
        val who = child() ?: return false
        if (!isWebUrl(url)) return false
        val key = throttleKey(url)
        val now = nowProvider()
        currentKey = key

        val rule = classifier.ruleVerdict(url)
        if (rule?.blocked == true) {
            log("rule blocks ${normalizeDomain(url)} (${rule.category.id})")
            onBlock(BlockedContent(url, rule.category, packageName))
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
        }
        return textVerdicts.get(key, now) == null && key !in textInFlight
    }

    /**
     * The visible text of the page at [url]. Text too short to judge is ignored, so a page that
     * is still loading is checked again on its next change instead of being remembered as safe.
     */
    fun onPageText(packageName: String, url: String, title: String, text: String) {
        val who = child() ?: return
        if (!isWebUrl(url) || !hasEnoughText(text)) return
        val key = throttleKey(url)
        if (textVerdicts.get(key, nowProvider()) != null || !textInFlight.add(key)) return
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
            log("verdict for ${normalizeDomain(url)}: ${result?.category?.id} blocked=${result?.blocked} source=${result?.source}")
            val verdict = result ?: return@launch
            val now = nowProvider()
            textVerdicts.put(key, verdict, now)
            if (!verdict.blocked) {
                family.logVisit(visit(who, url, title, verdict.category, blocked = false, packageName, now))
                return@launch
            }
            rememberBlocked(key, verdict.category)
            // Only if the child is still on that page (and still protected); otherwise it is
            // blocked when it shows again.
            if (currentKey == key && child() != null) onBlock(BlockedContent(url, verdict.category, packageName))
            family.reportIncident(incident(who, url, verdict, packageName, now), screenshot = null)
            family.logVisit(visit(who, url, title, verdict.category, blocked = true, packageName, now))
        }
    }

    private fun rememberBlocked(key: String, category: ContentCategory) {
        blockedPages[key] = category
        if (blockedPages.size > MAX_BLOCKED_PAGES) blockedPages.remove(blockedPages.keys.first())
    }

    private fun hasEnoughText(text: String): Boolean {
        var count = 0
        for (c in text) {
            if (c.isLetterOrDigit() && ++count >= SurfiaContentClassifier.MIN_TEXT_CHARS) return true
        }
        return false
    }

    private fun incident(who: MonitoredChild, url: String, verdict: Verdict, packageName: String, now: Instant) = Incident(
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
    }
}
