package com.ayomancing.surfia.child.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class AppUsageTrackerTest {

    private val chunks = mutableListOf<AppUsageChunk>()
    private val tracker = AppUsageTracker(onUsage = { chunks += it }, zone = ZoneOffset.UTC)
    private val start = Instant.parse("2026-11-20T10:00:00Z")

    /** Calls [AppUsageTracker.update] once a second for [seconds] seconds from [from]. */
    private fun hold(app: String?, from: Long, seconds: Long) {
        for (s in 0 until seconds) tracker.update(app, start.plusSeconds(from + s))
    }

    @Test
    fun `a session is reported when another app comes to the front`() {
        hold("com.tiktok", from = 0, seconds = 60)
        tracker.update("com.youtube", start.plusSeconds(60))

        assertEquals(listOf(AppUsageChunk("com.tiktok", LocalDate.of(2026, 11, 20), 60, opened = true, at = start.plusSeconds(60))), chunks)
    }

    @Test
    fun `passing through an app for a moment is not counted`() {
        hold("com.tiktok", from = 0, seconds = 2)
        tracker.update("com.youtube", start.plusSeconds(2))

        assertTrue(chunks.isEmpty())
    }

    @Test
    fun `screen off ends the session`() {
        hold("com.tiktok", from = 0, seconds = 10)
        tracker.update(null, start.plusSeconds(10))
        tracker.update(null, start.plusSeconds(500))

        assertEquals(1, chunks.size)
        assertEquals(10, chunks.single().seconds)
    }

    @Test
    fun `a long session is reported every five minutes and opened counts once`() {
        hold("com.tiktok", from = 0, seconds = 12 * 60)
        tracker.stop(start.plusSeconds(12 * 60))

        assertEquals(listOf(300L, 300L, 120L), chunks.map { it.seconds })
        assertEquals(listOf(true, false, false), chunks.map { it.opened })
        assertEquals(12 * 60L, chunks.sumOf { it.seconds })
    }

    @Test
    fun `a gap without updates is not counted as use`() {
        hold("com.tiktok", from = 0, seconds = 20)
        // The service was paused for ten minutes; then the same app is in front again.
        hold("com.tiktok", from = 620, seconds = 10)
        tracker.stop(start.plusSeconds(630))

        assertEquals(listOf(19L, 10L), chunks.map { it.seconds })
        assertEquals(listOf(true, true), chunks.map { it.opened })
    }

    @Test
    fun `a session over midnight goes to the day it ends on`() {
        val late = Instant.parse("2026-11-20T23:59:00Z")
        for (s in 0 until 120L) tracker.update("com.tiktok", late.plusSeconds(s))
        tracker.stop(late.plusSeconds(120))

        assertEquals(LocalDate.of(2026, 11, 21), chunks.single().day)
    }

    @Test
    fun `coming back after a moment away is the same open`() {
        hold("com.tiktok", from = 0, seconds = 60)
        // The notification shade for 5 s, then TikTok again.
        hold(null, from = 60, seconds = 5)
        hold("com.tiktok", from = 65, seconds = 30)
        tracker.stop(start.plusSeconds(95))

        assertEquals(listOf(60L, 30L), chunks.map { it.seconds })
        assertEquals(listOf(true, false), chunks.map { it.opened })
    }

    @Test
    fun `coming back much later is a new open`() {
        hold("com.tiktok", from = 0, seconds = 60)
        hold("com.youtube", from = 60, seconds = 120)
        hold("com.tiktok", from = 180, seconds = 30)
        tracker.stop(start.plusSeconds(210))

        assertEquals(listOf(true, true, true), chunks.map { it.opened })
    }

    @Test
    fun `switching apps reports each one`() {
        hold("com.tiktok", from = 0, seconds = 30)
        hold("com.youtube", from = 30, seconds = 45)
        tracker.stop(start.plusSeconds(75))

        assertEquals(listOf("com.tiktok" to 30L, "com.youtube" to 45L), chunks.map { it.packageName to it.seconds })
    }
}
