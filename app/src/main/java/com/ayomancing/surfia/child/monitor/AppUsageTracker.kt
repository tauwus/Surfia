package com.ayomancing.surfia.child.monitor

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Time spent in one app, ready to be added to that app's total of [day]. */
data class AppUsageChunk(
    val packageName: String,
    val day: LocalDate,
    val seconds: Long,
    /** True for the first chunk of a session: the app was opened (once per session). */
    val opened: Boolean,
    /** The last moment of use in this chunk. */
    val at: Instant,
)

/**
 * Turns "which app is in front now" (asked about once a second by [SurfiaAccessibilityService])
 * into usage chunks for the parent's app report. Pure Kotlin, unit-tested.
 *
 * - A session is the time one app stays in front. It ends when another app comes to the front,
 *   or [update] gets null (screen off, an app Surfia doesn't track, protection stopped).
 * - Sessions shorter than [minSession] (passing through an app) are not counted.
 * - A long session is reported every [flushEvery] so the parent sees it while it lasts and
 *   little is lost if the process dies; only its first chunk counts as an open.
 * - A chunk belongs to the day its last moment falls on.
 * - A gap longer than [maxGap] between two updates (the service was paused, the phone slept
 *   without a screen-off update) ends the session at the last update instead of counting the gap.
 * - Coming back to the same app within [resumeGrace] (after pulling down the notification shade,
 *   a call, a quick screen off) continues its session: the time away isn't counted, and it is
 *   not a new open.
 */
class AppUsageTracker(
    private val onUsage: (AppUsageChunk) -> Unit,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val minSession: Duration = Duration.ofSeconds(3),
    private val flushEvery: Duration = Duration.ofMinutes(5),
    private val maxGap: Duration = Duration.ofSeconds(30),
    private val resumeGrace: Duration = Duration.ofSeconds(15),
) {
    private var current: String? = null
    private var sessionStart: Instant = Instant.EPOCH
    private var counted: Instant = Instant.EPOCH
    private var lastSeen: Instant = Instant.EPOCH
    private var reported = false

    /** The app whose session ended last, when, and whether it already counted as an open. */
    private var lastEnded: String? = null
    private var lastEndedAt: Instant = Instant.EPOCH
    private var lastEndedReported = false

    /** [packageName] is in front at [now]; null when nothing should be counted. */
    fun update(packageName: String?, now: Instant) {
        val active = current
        if (active != null && Duration.between(lastSeen, now) > maxGap) {
            close(lastSeen)
        }
        if (current != null && packageName == current) {
            lastSeen = now
            if (Duration.between(counted, now) >= flushEvery) emit(now)
            return
        }
        if (current != null) close(now)
        if (packageName != null) {
            val resumed = packageName == lastEnded && Duration.between(lastEndedAt, now) <= resumeGrace
            current = packageName
            sessionStart = if (resumed) now.minus(minSession) else now
            counted = now
            lastSeen = now
            reported = resumed && lastEndedReported
        }
    }

    /** Ends the session now, e.g. when the service stops. */
    fun stop(now: Instant) = update(null, now)

    private fun close(end: Instant) {
        val pkg = current ?: return
        emit(end)
        lastEnded = pkg
        lastEndedAt = end
        lastEndedReported = reported
        current = null
    }

    private fun emit(end: Instant) {
        val pkg = current ?: return
        val sessionLong = Duration.between(sessionStart, end) >= minSession
        val seconds = Duration.between(counted, end).seconds
        if (sessionLong && seconds > 0) {
            onUsage(AppUsageChunk(pkg, end.atZone(zone).toLocalDate(), seconds, opened = !reported, at = end))
            reported = true
            counted = end
        }
    }
}
