package com.ayomancing.surfia.child.monitor

import com.ayomancing.surfia.child.browser.FakeClassifier
import com.ayomancing.surfia.child.browser.FakeFamily
import com.ayomancing.surfia.child.browser.verdict
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.DeviceRole
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.ui.screens.child.BlockReason
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ScreenMonitorTest {

    private val classifier = FakeClassifier()
    private val family = FakeFamily()
    private val blocks = mutableListOf<BlockedContent>()
    private var now = Instant.parse("2026-11-11T10:00:00Z")
    private var child: MonitoredChild? = MonitoredChild("c1", "Naruto")

    // Unconfined: launched work runs right away, like on the service's immediate main dispatcher.
    private val scope = TestScope(UnconfinedTestDispatcher())

    private val monitor = ScreenMonitor(
        classifier = classifier,
        family = family,
        scope = scope,
        child = { child },
        onBlock = { blocks += it },
        nowProvider = { now },
    )

    private val pageText = "Berita olahraga hari ini: tim nasional menang tiga gol tanpa balas di kandang."

    /** A fully loaded page: enough text to trust a safe answer at once. */
    private val fullText = List(12) { pageText }.joinToString(" ")

    /** What the service does for one screen read. */
    private fun show(url: String, text: String = pageText, title: String = "Judul") {
        if (monitor.onUrl(CHROME, url)) monitor.onPageText(CHROME, url, title, text)
    }

    @Test
    fun `a safe page is classified once and logged as a visit`() {
        show("https://kompas.com/bola", text = fullText)
        show("https://kompas.com/bola", text = fullText)

        assertEquals(1, classifier.textCalls)
        assertTrue(blocks.isEmpty())
        assertTrue(family.incidents.isEmpty())
        val visit = family.visits.single()
        assertEquals("kompas.com", visit.domain)
        assertEquals("Judul", visit.title)
        assertEquals("c1", visit.childId)
        assertEquals(CHROME, visit.sourceApp)
        assertFalse(visit.blocked)
    }

    @Test
    fun `a page judged negative is blocked, reported and logged`() {
        classifier.textVerdict = verdict(ContentCategory.Judi, 0.9f, blocked = true)
        show("https://slot.test/main")

        assertEquals(listOf(BlockedContent("https://slot.test/main", ContentCategory.Judi, CHROME)), blocks)
        val (incident, screenshot) = family.incidents.single()
        assertEquals("c1", incident.childId)
        assertEquals("Naruto", incident.childName)
        assertEquals("slot.test", incident.domain)
        assertEquals(ContentCategory.Judi, incident.category)
        assertEquals(ContentKind.Text, incident.kind)
        assertEquals(CHROME, incident.sourceApp)
        assertNull(screenshot)
        assertTrue(family.visits.single().blocked)
    }

    @Test
    fun `a blocked page is blocked again when it comes back, without a second report`() {
        classifier.textVerdict = verdict(ContentCategory.Pornografi, 0.8f, blocked = true)
        show("https://dewasa.test/")
        now += Duration.ofMinutes(10)
        show("https://dewasa.test/#atas")

        assertEquals(2, blocks.size)
        assertEquals(1, classifier.textCalls)
        assertEquals(1, family.incidents.size)
    }

    @Test
    fun `a blacklisted domain is blocked from its URL alone`() {
        classifier.blockedDomains += "judi.test"

        assertFalse(monitor.onUrl(CHROME, "https://m.judi.test/x"))
        assertFalse(monitor.onUrl(CHROME, "https://m.judi.test/x"))

        assertEquals(2, blocks.size)
        assertEquals(0, classifier.textCalls)
        // The parent already decided about this site: a blocked visit, once, and no new incident.
        assertTrue(family.incidents.isEmpty())
        assertEquals(listOf(true), family.visits.map { it.blocked })
    }

    @Test
    fun `the parent allowing a domain lifts an earlier block`() {
        classifier.textVerdict = verdict(ContentCategory.Kekerasan, 0.7f, blocked = true)
        show("https://game.test/perang")
        assertEquals(1, blocks.size)

        classifier.allowedDomains += "game.test"
        classifier.textVerdict = verdict(ContentCategory.Aman, 1f, blocked = false)
        now += Duration.ofMinutes(2)
        show("https://game.test/perang")

        assertEquals(1, blocks.size)
    }

    @Test
    fun `a safe page is checked again after the window`() {
        show("https://forum.test/t/1", text = fullText)
        now += Duration.ofSeconds(61)
        show("https://forum.test/t/1", text = fullText)

        assertEquals(2, classifier.textCalls)
    }

    @Test
    fun `a page still loading is not remembered as safe`() {
        show("https://kompas.com/bola", text = "Memuat…")
        assertEquals(0, classifier.textCalls)
        assertTrue(family.visits.isEmpty())

        show("https://kompas.com/bola")
        assertEquals(1, classifier.textCalls)
    }

    @Test
    fun `nothing is checked without a protected child`() {
        child = null
        classifier.blockedDomains += "judi.test"
        classifier.textVerdict = verdict(ContentCategory.Judi, 0.9f, blocked = true)

        assertFalse(monitor.onUrl(CHROME, "https://judi.test/"))
        monitor.onPageText(CHROME, "https://slot.test/", "", pageText)

        assertEquals(0, classifier.textCalls)
        assertTrue(blocks.isEmpty())
        assertTrue(family.incidents.isEmpty())
        assertTrue(family.visits.isEmpty())
    }

    @Test
    fun `addresses that are not web pages are ignored`() {
        assertFalse(monitor.onUrl(CHROME, "chrome://newtab"))
        assertFalse(monitor.onUrl(CHROME, ""))
        assertEquals(0, classifier.textCalls)
    }

    @Test
    fun `a verdict for a page the child already left reports but does not block the new page`() {
        classifier.textVerdict = verdict(ContentCategory.Judi, 0.9f, blocked = true)
        // The verdict arrives while another page is on screen.
        classifier.beforeTextVerdict = { monitor.onUrl(CHROME, "https://kompas.com/") }
        show("https://slot.test/main")

        assertTrue(blocks.isEmpty())
        assertEquals(1, family.incidents.size)

        // Coming back to it blocks at once.
        classifier.beforeTextVerdict = {}
        show("https://slot.test/main")
        assertEquals(listOf("https://slot.test/main"), blocks.map { it.url })
    }

    @Test
    fun `monitoredChild is the chosen child while Savior is on`() = runTest {
        val role = MutableStateFlow<DeviceRole?>(null)
        val children = MutableStateFlow(
            listOf(
                Child("c1", "Naruto", null, Gender.Male, saviorActive = true),
                Child("c2", "Sakura", null, Gender.Female, saviorActive = false),
            ),
        )
        val who = monitoredChild(role, children)

        assertNull(who.first())
        role.value = DeviceRole.Parent
        assertNull(who.first())
        role.value = DeviceRole.ChildDevice("c2")
        assertNull(who.first())
        role.value = DeviceRole.ChildDevice("c1")
        assertEquals(MonitoredChild("c1", "Naruto"), who.first())
        // Signed out: the family has no children.
        children.value = emptyList()
        assertNull(who.first())
    }

    // ---- A page read while it is still loading ---------------------------------------------------

    @Test
    fun `safe text read while loading is provisional and checked again once the page loaded`() {
        show("https://kompas.com/bola")
        assertEquals(1, classifier.textCalls)
        assertTrue("not logged yet", family.visits.isEmpty())

        show("https://kompas.com/bola", text = fullText)
        assertEquals(2, classifier.textCalls)
        assertEquals(1, family.visits.size)
        show("https://kompas.com/bola", text = fullText)
        assertEquals(2, classifier.textCalls)
    }

    @Test
    fun `negative content that appears after loading is still blocked`() {
        show("https://situs.test/video")
        assertTrue(blocks.isEmpty())

        classifier.textVerdict = verdict(ContentCategory.Pornografi, 0.9f, blocked = true)
        show("https://situs.test/video", text = fullText)

        assertEquals(listOf(BlockedContent("https://situs.test/video", ContentCategory.Pornografi, CHROME)), blocks)
        assertEquals(1, family.incidents.size)
        assertTrue("only the blocked visit", family.visits.single().blocked)
    }

    @Test
    fun `text that barely grew is not sent again, and the page settles with one visit`() {
        val url = "https://kompas.com/bola"
        assertTrue(monitor.onUrl(CHROME, url))
        assertTrue("read it again", monitor.onPageText(CHROME, url, "Judul", pageText))
        assertTrue(monitor.onPageText(CHROME, url, "Judul", "$pageText Baca juga."))
        assertEquals(1, classifier.textCalls)

        now += Duration.ofSeconds(9)
        assertFalse("settled", monitor.onPageText(CHROME, url, "Judul", "$pageText Baca juga."))
        assertFalse(monitor.onUrl(CHROME, url))
        assertEquals(1, classifier.textCalls)
        assertEquals("kompas.com", family.visits.single().domain)
    }

    @Test
    fun `leaving a page whose text was still being checked logs its visit`() {
        show("https://kompas.com/bola")
        show("https://kompas.com/lain", text = fullText)

        assertEquals(listOf("https://kompas.com/bola", "https://kompas.com/lain"), family.visits.map { it.url }.sorted())
    }

    @Test
    fun `a page that never shows enough text is not logged`() {
        val url = "https://kosong.test/"
        assertTrue(monitor.onUrl(CHROME, url))
        assertTrue(monitor.onPageText(CHROME, url, "", "Memuat…"))
        now += Duration.ofSeconds(9)
        assertFalse(monitor.onPageText(CHROME, url, "", "Memuat…"))

        assertEquals(0, classifier.textCalls)
        assertTrue(family.visits.isEmpty())
    }

    // ---- The site's name ------------------------------------------------------------------------

    @Test
    fun `a negative site name blocks the whole site before its text, with one site-wide incident`() {
        classifier.domainVerdict = { verdict(ContentCategory.Pornografi, 1f, blocked = true) }
        show("https://dewasa.test/video/1")
        show("https://dewasa.test/video/2")

        assertEquals(0, classifier.textCalls)
        assertEquals(listOf("dewasa.test"), classifier.domainCalls)
        assertEquals(
            listOf(
                BlockedContent("https://dewasa.test/video/1", ContentCategory.Pornografi, CHROME, BlockReason.DetectedSite),
                BlockedContent("https://dewasa.test/video/2", ContentCategory.Pornografi, CHROME, BlockReason.DetectedSite),
            ),
            blocks,
        )
        val incident = family.incidents.single().first
        assertTrue(incident.siteWide)
        assertEquals("dewasa.test", incident.domain)
        assertEquals(ContentCategory.Pornografi, incident.category)
        assertTrue(family.visits.single().blocked)
    }

    @Test
    fun `a slow site check does not hold up the text check, and blocks when it answers`() {
        val answer = CompletableDeferred<Unit>()
        classifier.domainGate = { answer.await() }
        classifier.domainVerdict = { verdict(ContentCategory.Judi, 0.8f, blocked = true) }

        show("https://baru.test/")
        assertEquals("text checked meanwhile", 1, classifier.textCalls)
        assertTrue(blocks.isEmpty())

        answer.complete(Unit)
        assertEquals(listOf(BlockedContent("https://baru.test/", ContentCategory.Judi, CHROME, BlockReason.DetectedSite)), blocks)
        assertTrue(family.incidents.single().first.siteWide)
        assertTrue("the provisional safe text is dropped, not logged", family.visits.single().blocked)
    }

    @Test
    fun `a failed site check falls back to the text and is retried later`() {
        classifier.domainVerdict = { null }
        show("https://putus.test/a")
        show("https://putus.test/b")
        assertEquals(listOf("putus.test"), classifier.domainCalls)
        assertEquals(2, classifier.textCalls)

        now += Duration.ofSeconds(31)
        show("https://putus.test/c")
        assertEquals(listOf("putus.test", "putus.test"), classifier.domainCalls)
    }

    @Test
    fun `a whitelisted site skips the name check`() {
        classifier.allowedDomains += "dewasa.test"
        classifier.domainVerdict = { verdict(ContentCategory.Pornografi, 1f, blocked = true) }
        show("https://dewasa.test/", text = fullText)

        assertTrue(classifier.domainCalls.isEmpty())
        assertTrue(blocks.isEmpty())
    }

    private companion object {
        const val CHROME = "com.android.chrome"
    }
}
