package com.ayomancing.surfia.child.monitor

import com.ayomancing.surfia.ui.screens.child.BlockReason
import com.ayomancing.surfia.classifier.ContentClassifier
import com.ayomancing.surfia.classifier.ImageFormat
import com.ayomancing.surfia.classifier.Verdict
import com.ayomancing.surfia.classifier.VerdictSource
import com.ayomancing.surfia.data.FamilyRepository
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.Incident
import kotlinx.coroutines.CancellationException
import java.time.Duration
import java.time.Instant

/**
 * Fungsi 1 for apps that are not browsers (media apps, galleries, social feeds): decides what
 * [SurfiaAccessibilityService] blocks and reports from a screenshot of the child's screen.
 *
 * The service captures a JPEG of the screen every few seconds while a monitored app is in the
 * foreground ([ScreenCapture]) and hands it here. Browsers keep their own text path
 * ([ScreenMonitor]); this is only the image path, so it holds no Android types and is unit-tested.
 *
 * - Identical consecutive frames (a still screen, a paused video) are skipped, so a motionless
 *   screen is classified once.
 * - A frame judged negative blocks the app (the service presses Back and shows Konten diblokir)
 *   and reports an Image incident with the frame as evidence to the parent.
 * - After a block, the same app is left alone for [blockCooldown] so one piece of content doesn't
 *   push a stream of incidents; the child has already been taken off it.
 *
 * Not thread-safe: call everything on the service's main thread, one screenshot at a time.
 */
class ScreenshotMonitor(
    private val classifier: ContentClassifier,
    private val family: FamilyRepository,
    private val child: () -> MonitoredChild?,
    private val onBlock: (BlockedContent) -> Unit,
    private val nowProvider: () -> Instant = Instant::now,
    private val blockCooldown: Duration = Duration.ofSeconds(30),
    /** Debug trace of each decision (package, category; never the screenshot). */
    private val log: (String) -> Unit = {},
    /** The name the phone shows for an app, saved on the incident for the parent. */
    private val appName: (String) -> String = { it },
) {
    private var lastHash: Int? = null
    private var inFlight = false
    private val blockedUntil = mutableMapOf<String, Instant>()

    /**
     * Whether a screenshot is worth taking for [packageName] now: a child is protected, none is
     * being classified, and this app isn't in its post-block cooldown. The service checks this
     * before capturing, so a cooling-down app costs no screenshot.
     */
    fun shouldCapture(packageName: String): Boolean =
        child() != null && !inFlight && !cooling(packageName, nowProvider())

    /** Classifies one screen frame of [packageName]; blocks and reports when it is negative. */
    suspend fun onScreenshot(packageName: String, jpeg: ByteArray) {
        val who = child() ?: return
        if (cooling(packageName, nowProvider())) return
        val hash = jpeg.contentHashCode()
        if (hash == lastHash) return
        lastHash = hash
        if (inFlight) return

        inFlight = true
        val verdict = try {
            classifier.classifyImage(null, jpeg, ImageFormat.Jpeg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The classifier has its own offline fallback; a failure here is a last resort.
            null
        } finally {
            inFlight = false
        }
        // Nothing was judged (offline, rate limit): forget the frame so the next screenshot of
        // the same screen is checked instead of being skipped as already seen.
        if (verdict == null || verdict.source == VerdictSource.Unavailable) lastHash = null
        verdict ?: return
        val top = verdict.probabilities.entries.sortedByDescending { it.value }.take(3)
            .joinToString { "${it.key.id} ${"%.2f".format(java.util.Locale.ROOT, it.value)}" }
        val category = blockedCategory(verdict)
        log("screenshot of $packageName: ${verdict.category.id} blocked=${category != null} ($top) source=${verdict.source}")
        if (category == null || child() == null) return

        blockedUntil[packageName] = nowProvider().plus(blockCooldown)
        onBlock(BlockedContent(url = "", category = category, packageName = packageName, reason = BlockReason.DetectedApp))
        family.reportIncident(incident(who, packageName, verdict, category, nowProvider()), screenshot = jpeg)
    }

    /**
     * Suggestive/soft-porn frames in social apps often score 0.35–0.59 on a negative category
     * while Aman still sits above 0.4. Block any frame whose top negative probability reaches
     * [SCREENSHOT_BLOCK_THRESHOLD].
     */
    private fun blockedCategory(verdict: Verdict): ContentCategory? {
        if (verdict.blocked) return verdict.category
        if (verdict.source == VerdictSource.Unavailable) return null
        val topNegative = verdict.probabilities.filterKeys { it.isNegative }.maxByOrNull { it.value } ?: return null
        return topNegative.key.takeIf { topNegative.value >= SCREENSHOT_BLOCK_THRESHOLD }
    }

    private fun cooling(packageName: String, now: Instant): Boolean {
        val until = blockedUntil[packageName] ?: return false
        if (now.isAfter(until)) {
            blockedUntil.remove(packageName)
            return false
        }
        return true
    }

    private fun incident(
        who: MonitoredChild,
        packageName: String,
        verdict: Verdict,
        category: ContentCategory,
        now: Instant,
    ) = Incident(
        id = "",
        childId = who.id,
        childName = who.name,
        // Apps have no URL; the package is the source and stands in for the domain in reports.
        url = "",
        domain = packageName,
        category = category,
        confidence = verdict.probabilities[category] ?: verdict.confidence,
        kind = ContentKind.Image,
        screenshotPath = null,
        sourceApp = packageName,
        sourceAppName = appName(packageName),
        createdAt = now,
        decision = Decision.Pending,
    )

    companion object {
        /** Negative probability threshold for blocking in-app screenshots (stricter than 0.6). */
        const val SCREENSHOT_BLOCK_THRESHOLD = 0.35f
    }
}
