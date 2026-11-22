package com.ayomancing.surfia.child.monitor

import com.ayomancing.surfia.ui.screens.child.BlockReason
import com.ayomancing.surfia.classifier.ContentClassifier
import com.ayomancing.surfia.classifier.ImageFormat
import com.ayomancing.surfia.classifier.Verdict
import com.ayomancing.surfia.data.FamilyRepository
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
        verdict ?: return
        log("screenshot of $packageName: ${verdict.category.id} blocked=${verdict.blocked} source=${verdict.source}")
        if (!verdict.blocked || child() == null) return

        blockedUntil[packageName] = nowProvider().plus(blockCooldown)
        onBlock(BlockedContent(url = "", category = verdict.category, packageName = packageName, reason = BlockReason.DetectedApp))
        family.reportIncident(incident(who, packageName, verdict, nowProvider()), screenshot = jpeg)
    }

    private fun cooling(packageName: String, now: Instant): Boolean {
        val until = blockedUntil[packageName] ?: return false
        if (now.isAfter(until)) {
            blockedUntil.remove(packageName)
            return false
        }
        return true
    }

    private fun incident(who: MonitoredChild, packageName: String, verdict: Verdict, now: Instant) = Incident(
        id = "",
        childId = who.id,
        childName = who.name,
        // Apps have no URL; the package is the source and stands in for the domain in reports.
        url = "",
        domain = packageName,
        category = verdict.category,
        confidence = verdict.confidence,
        kind = ContentKind.Image,
        screenshotPath = null,
        sourceApp = packageName,
        createdAt = now,
        decision = Decision.Pending,
    )
}
