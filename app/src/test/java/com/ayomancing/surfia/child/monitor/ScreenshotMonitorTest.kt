package com.ayomancing.surfia.child.monitor

import com.ayomancing.surfia.classifier.VerdictSource
import com.ayomancing.surfia.child.browser.FakeClassifier
import com.ayomancing.surfia.child.browser.FakeFamily
import com.ayomancing.surfia.child.browser.verdict
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.ui.screens.child.BlockReason
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ScreenshotMonitorTest {

    private val classifier = FakeClassifier()
    private val family = FakeFamily()
    private val blocks = mutableListOf<BlockedContent>()
    private var now = Instant.parse("2026-11-15T10:00:00Z")
    private var child: MonitoredChild? = MonitoredChild("c1", "Naruto")
    private var imageCalls = 0

    private val monitor = ScreenshotMonitor(
        classifier = classifier,
        family = family,
        child = { child },
        onBlock = { blocks += it },
        nowProvider = { now },
        blockCooldown = Duration.ofSeconds(30),
    )

    /** A frame is "negative" when its first byte is 1; its content also makes a unique hash. */
    private fun frame(id: Int, negative: Boolean) = byteArrayOf(if (negative) 1 else 0, id.toByte())

    init {
        classifier.imageVerdict = { bytes ->
            imageCalls++
            if (bytes[0].toInt() == 1) {
                verdict(ContentCategory.Pornografi, 0.9f, blocked = true)
            } else {
                verdict(ContentCategory.Aman, 0.95f, blocked = false)
            }
        }
    }

    @Test
    fun `a safe frame is classified and nothing is blocked or reported`() = runTest {
        monitor.onScreenshot(TIKTOK, frame(1, negative = false))

        assertEquals(1, imageCalls)
        assertTrue(blocks.isEmpty())
        assertTrue(family.incidents.isEmpty())
    }

    @Test
    fun `an identical frame is not classified twice`() = runTest {
        val same = frame(1, negative = false)
        monitor.onScreenshot(TIKTOK, same)
        monitor.onScreenshot(TIKTOK, same.copyOf())

        assertEquals(1, imageCalls)
    }

    @Test
    fun `a frame jev couldn't judge is tried again on the next screenshot`() = runTest {
        val same = frame(1, negative = false)
        classifier.imageVerdict = { imageCalls++; verdict(ContentCategory.Aman, 1f, blocked = false, source = VerdictSource.Unavailable) }
        monitor.onScreenshot(TIKTOK, same)
        classifier.imageVerdict = { imageCalls++; verdict(ContentCategory.Pornografi, 0.9f, blocked = true) }
        monitor.onScreenshot(TIKTOK, same.copyOf())

        assertEquals(2, imageCalls)
        assertEquals(1, blocks.size)
    }

    @Test
    fun `a negative frame blocks the app and reports an image incident with the screenshot`() = runTest {
        val jpeg = frame(1, negative = true)
        monitor.onScreenshot(TIKTOK, jpeg)

        assertEquals(listOf(BlockedContent("", ContentCategory.Pornografi, TIKTOK, BlockReason.DetectedApp)), blocks)
        val (incident, screenshot) = family.incidents.single()
        assertEquals("c1", incident.childId)
        assertEquals("Naruto", incident.childName)
        assertEquals(ContentKind.Image, incident.kind)
        assertEquals(TIKTOK, incident.sourceApp)
        assertEquals(TIKTOK, incident.domain)
        assertEquals("", incident.url)
        assertEquals(ContentCategory.Pornografi, incident.category)
        assertArrayEquals(jpeg, screenshot)
    }

    @Test
    fun `after a block the same app cools down, then resumes`() = runTest {
        monitor.onScreenshot(TIKTOK, frame(1, negative = true))
        assertEquals(1, family.incidents.size)

        // Still cooling down: no capture, and a new negative frame is ignored.
        now += Duration.ofSeconds(10)
        assertFalse(monitor.shouldCapture(TIKTOK))
        monitor.onScreenshot(TIKTOK, frame(2, negative = true))
        assertEquals(1, family.incidents.size)

        // Cooldown over: the app is checked again.
        now += Duration.ofSeconds(21)
        assertTrue(monitor.shouldCapture(TIKTOK))
        monitor.onScreenshot(TIKTOK, frame(3, negative = true))
        assertEquals(2, family.incidents.size)
    }

    @Test
    fun `nothing is checked without a protected child`() = runTest {
        child = null
        assertFalse(monitor.shouldCapture(TIKTOK))
        monitor.onScreenshot(TIKTOK, frame(1, negative = true))

        assertEquals(0, imageCalls)
        assertTrue(blocks.isEmpty())
        assertTrue(family.incidents.isEmpty())
    }

    @Test
    fun `a suggestive frame above the screenshot threshold blocks even when verdict blocked is false`() = runTest {
        classifier.imageVerdict = {
            imageCalls++
            com.ayomancing.surfia.classifier.Verdict(
                category = ContentCategory.Aman,
                confidence = 0.6f,
                probabilities = mapOf(
                    ContentCategory.Aman to 0.6f,
                    ContentCategory.Pornografi to 0.38f,
                    ContentCategory.Judi to 0.01f,
                    ContentCategory.Kekerasan to 0.01f,
                ),
                blocked = false,
                source = VerdictSource.Jev,
            )
        }
        monitor.onScreenshot(TIKTOK, frame(1, negative = false))

        assertEquals(listOf(BlockedContent("", ContentCategory.Pornografi, TIKTOK, BlockReason.DetectedApp)), blocks)
        val (incident, _) = family.incidents.single()
        assertEquals(ContentCategory.Pornografi, incident.category)
        assertEquals(0.38f, incident.confidence)
    }

    private companion object {
        const val TIKTOK = "com.zhiliaoapp.musically"

        fun assertArrayEquals(expected: ByteArray, actual: ByteArray?) =
            org.junit.Assert.assertArrayEquals(expected, actual)
    }
}
