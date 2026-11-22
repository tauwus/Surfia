package com.ayomancing.surfia.child.browser

import com.ayomancing.surfia.classifier.ContentClassifier
import com.ayomancing.surfia.classifier.ImageFormat
import com.ayomancing.surfia.classifier.Verdict
import com.ayomancing.surfia.classifier.VerdictSource
import com.ayomancing.surfia.data.FamilyRepository
import com.ayomancing.surfia.data.model.BlockRule
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.DeviceRole
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.RuleSource
import com.ayomancing.surfia.data.model.Visit
import com.ayomancing.surfia.data.model.normalizeDomain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class BrowserViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val classifier = FakeClassifier()
    private val family = FakeFamily()
    private var now = Instant.parse("2026-11-08T10:00:00Z")
    private val downloads = mutableListOf<String>()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = BrowserViewModel(
        classifier = classifier,
        family = family,
        childId = "c1",
        childName = "Naruto",
        nowProvider = { now },
        loadImage = { src, _ ->
            downloads += src
            src.toByteArray()
        },
    )

    private fun TestScope.commandsOf(vm: BrowserViewModel): MutableList<BrowserCommand> {
        val list = mutableListOf<BrowserCommand>()
        backgroundScope.launch(dispatcher) { vm.commands.collect { list += it } }
        return list
    }

    @Test
    fun `typed text becomes a SafeSearch search`() = runTest {
        val vm = viewModel()
        val commands = commandsOf(vm)
        vm.onUrlSubmitted("cerita rakyat")
        assertEquals(
            listOf(BrowserCommand.Load("https://www.google.com/search?q=cerita+rakyat&safe=active")),
            commands,
        )
    }

    @Test
    fun `a blacklisted site is blocked before loading`() = runTest {
        classifier.blockedDomains += "judi.test"
        val vm = viewModel()
        val commands = commandsOf(vm)
        vm.onUrlSubmitted("judi.test/slot")
        assertTrue(commands.isEmpty())
        val blocked = vm.state.value.blocked!!
        assertEquals("https://judi.test/slot", blocked.url)
        assertFalse(blocked.committed)
        assertEquals(PageStatus.Blocked, vm.state.value.status)
        assertEquals(listOf(true), family.visits.map { it.blocked })
        assertTrue(family.incidents.isEmpty())

        vm.onCloseBlockPage()
        assertNull(vm.state.value.blocked)
        assertTrue(commands.isEmpty()) // nothing was loaded, so nothing to go back from
    }

    @Test
    fun `the same page is classified and logged once per minute`() = runTest {
        val vm = viewModel()
        val url = "https://kompas.com/berita"
        repeat(2) {
            vm.onPageStarted(url)
            vm.onPageTextExtracted(url, "Berita", "teks halaman")
        }
        vm.onPageStarted("$url#bagian")
        vm.onPageTextExtracted("$url#bagian", "Berita", "teks halaman")
        assertEquals(1, classifier.textCalls)
        assertEquals(1, family.visits.size)
        assertEquals(PageStatus.Safe, vm.state.value.status)

        now = now.plusSeconds(61)
        vm.onPageStarted(url)
        vm.onPageTextExtracted(url, "Berita", "teks halaman")
        assertEquals(2, classifier.textCalls)
        assertEquals(2, family.visits.size)
    }

    @Test
    fun `a safe page logs its category and shows its small images`() = runTest {
        val vm = viewModel()
        val commands = commandsOf(vm)
        val url = "https://a.test/"
        vm.onPageStarted(url)
        vm.onImagesFound(url, listOf(PageImage("s1", "https://a.test/icon.png", 24, 24)))
        assertTrue(commands.isEmpty()) // small images wait for the page verdict

        vm.onPageTextExtracted(url, "A", "halo")
        assertEquals(
            listOf(BrowserCommand.MarkPageSafe, BrowserCommand.RevealImages(listOf("s1"))),
            commands,
        )
        val visit = family.visits.single()
        assertEquals(ContentCategory.Aman, visit.category)
        assertFalse(visit.blocked)
        assertEquals("a.test", visit.domain)
        assertEquals("c1", visit.childId)
        assertNull(visit.sourceApp)
    }

    @Test
    fun `a harmful page is blocked, reported with a screenshot and logged`() = runTest {
        classifier.textVerdict = verdict(ContentCategory.Judi, 0.9f, blocked = true)
        val vm = viewModel()
        val commands = commandsOf(vm)
        val shot = byteArrayOf(1, 2, 3)
        var blockedWhenCaptured: BlockedPage? = BlockedPage("x", ContentCategory.Aman, false)
        vm.setScreenshotSource {
            blockedWhenCaptured = vm.state.value.blocked
            shot
        }
        val url = "https://slot.test/main"
        vm.onPageStarted(url)
        vm.onPageTextExtracted(url, "Slot", "deposit slot gacor")

        assertNull(blockedWhenCaptured) // evidence is taken before the block page shows
        assertEquals(BlockedPage(url, ContentCategory.Judi, committed = true), vm.state.value.blocked)
        val (incident, screenshot) = family.incidents.single()
        assertEquals(ContentKind.Text, incident.kind)
        assertEquals(ContentCategory.Judi, incident.category)
        assertEquals(0.9f, incident.confidence, 0.0001f)
        assertEquals("slot.test", incident.domain)
        assertEquals("Naruto", incident.childName)
        assertNull(incident.sourceApp)
        assertArrayEquals(shot, screenshot)
        assertEquals(listOf(true), family.visits.map { it.blocked })

        vm.onCloseBlockPage()
        assertEquals(listOf<BrowserCommand>(BrowserCommand.GoBack), commands)

        // Coming back to it shows the block page straight away, without a second incident.
        assertTrue(vm.onPageStarted(url))
        assertEquals(1, family.incidents.size)
    }

    @Test
    fun `large images are checked up to four per page, harmful ones covered and reported`() = runTest {
        classifier.imageVerdict = { bytes ->
            val blocked = String(bytes).contains("bad")
            verdict(if (blocked) ContentCategory.Pornografi else ContentCategory.Aman, 0.8f, blocked)
        }
        val vm = viewModel()
        val commands = commandsOf(vm)
        val url = "https://gambar.test/"
        vm.onPageStarted(url)
        vm.onImagesFound(
            url,
            listOf(
                PageImage("1", "https://cdn.test/ok1.jpg", 800, 600),
                PageImage("2", "https://cdn.test/bad.jpg", 800, 600),
                PageImage("3", "https://cdn.test/ok2.jpg", 300, 300),
                PageImage("4", "https://cdn.test/ok3.jpg", 300, 300),
                PageImage("5", "https://cdn.test/ok4.jpg", 300, 300),
                PageImage("6", "https://cdn.test/tiny.png", 50, 50),
            ),
        )
        assertEquals(4, downloads.size)
        assertTrue(BrowserCommand.CoverImages(listOf("2")) in commands)
        val revealed = commands.filterIsInstance<BrowserCommand.RevealImages>().flatMap { it.ids }
        assertEquals(setOf("1", "3", "4"), revealed.toSet())
        val (incident, evidence) = family.incidents.single()
        assertEquals(ContentKind.Image, incident.kind)
        assertEquals(ContentCategory.Pornografi, incident.category)
        assertArrayEquals("https://cdn.test/bad.jpg".toByteArray(), evidence)

        // The same image elsewhere on the next page reuses the result: no new download or incident.
        vm.onPageStarted("https://gambar.test/2")
        vm.onImagesFound("https://gambar.test/2", listOf(PageImage("9", "https://cdn.test/bad.jpg", 800, 600)))
        assertEquals(4, downloads.size)
        assertEquals(BrowserCommand.CoverImages(listOf("9")), commands.last())
        assertEquals(1, family.incidents.size)
    }

    @Test
    fun `whitelisted sites show their images without checks`() = runTest {
        classifier.allowedDomains += "sekolah.test"
        val vm = viewModel()
        val commands = commandsOf(vm)
        vm.onImagesFound("https://sekolah.test/", listOf(PageImage("1", "https://cdn.test/a.jpg", 800, 600)))
        assertTrue(downloads.isEmpty())
        assertEquals(listOf(BrowserCommand.RevealImages(listOf("1"))), commands)
    }

    @Test
    fun `navigation check uses only the family rules`() {
        classifier.blockedDomains += "judi.test"
        val vm = viewModel()
        assertTrue(vm.shouldBlockNavigation("https://m.judi.test/x"))
        assertFalse(vm.shouldBlockNavigation("https://kompas.com/"))
        assertFalse(vm.shouldBlockNavigation("about:blank"))
        assertEquals(0, classifier.textCalls)
    }
}

// Shared with the accessibility monitor's tests (child/monitor/ScreenMonitorTest).
internal fun verdict(category: ContentCategory, confidence: Float, blocked: Boolean, source: VerdictSource = VerdictSource.Jev) =
    Verdict(category, confidence, mapOf(category to confidence), blocked, source)

internal class FakeClassifier : ContentClassifier {
    var textVerdict = verdict(ContentCategory.Aman, 0.95f, blocked = false)
    var imageVerdict: (ByteArray) -> Verdict = { verdict(ContentCategory.Aman, 0.95f, blocked = false) }
    val blockedDomains = mutableSetOf<String>()
    val allowedDomains = mutableSetOf<String>()
    var textCalls = 0

    /** Runs while a text verdict is "on its way", e.g. to move to another page meanwhile. */
    var beforeTextVerdict: () -> Unit = {}

    /** The site-name verdict; null = the check failed. Safe by default, so text tests are unaffected. */
    var domainVerdict: (String) -> Verdict? = { verdict(ContentCategory.Aman, 0.9f, blocked = false) }
    val domainCalls = mutableListOf<String>()

    /** Runs while a site-name verdict is "on its way" (suspends there when set). */
    var domainGate: (suspend () -> Unit)? = null

    override suspend fun classifyDomain(domain: String): Verdict? {
        domainCalls += domain
        domainGate?.invoke()
        return domainVerdict(domain)
    }

    override suspend fun classifyText(url: String?, text: String): Verdict {
        textCalls++
        beforeTextVerdict()
        return textVerdict
    }

    override suspend fun classifyImage(url: String?, image: ByteArray, format: ImageFormat): Verdict {
        assertEquals(ImageFormat.Jpeg, format)
        return imageVerdict(image)
    }

    override fun ruleVerdict(url: String): Verdict? {
        val domain = normalizeDomain(url)
        return when {
            blockedDomains.any { domain == it || domain.endsWith(".$it") } ->
                verdict(ContentCategory.Judi, 1f, blocked = true, source = VerdictSource.Rule)
            allowedDomains.any { domain == it || domain.endsWith(".$it") } ->
                verdict(ContentCategory.Aman, 1f, blocked = false, source = VerdictSource.Rule)
            else -> null
        }
    }
}

internal class FakeFamily : FamilyRepository {
    val incidents = mutableListOf<Pair<Incident, ByteArray?>>()
    val visits = mutableListOf<Visit>()

    override suspend fun reportIncident(incident: Incident, screenshot: ByteArray?): Result<String> {
        incidents += incident to screenshot
        return Result.success("i${incidents.size}")
    }

    override suspend fun logVisit(visit: Visit): Result<Unit> {
        visits += visit
        return Result.success(Unit)
    }

    override fun children(): Flow<List<Child>> = flowOf(emptyList())
    override suspend fun addChild(name: String, birthDate: LocalDate?, gender: Gender): Result<Child> =
        Result.failure(UnsupportedOperationException())
    override suspend fun updateChild(child: Child): Result<Unit> = Result.success(Unit)
    override suspend fun setSaviorActive(childId: String, active: Boolean): Result<Unit> = Result.success(Unit)
    override fun rules(): Flow<List<BlockRule>> = flowOf(emptyList())
    override suspend fun setRule(domain: String, blocked: Boolean, category: ContentCategory?, source: RuleSource, path: String): Result<Unit> =
        Result.success(Unit)
    override suspend fun deleteRule(domain: String, path: String): Result<Unit> = Result.success(Unit)
    override suspend fun reportProtection(childId: String, running: Boolean): Result<Unit> = Result.success(Unit)
    override fun incidents(): Flow<List<Incident>> = flowOf(emptyList())
    override fun incident(id: String): Flow<Incident?> = emptyFlow()
    override suspend fun decide(incidentId: String, decision: Decision): Result<Unit> = Result.success(Unit)
    override suspend fun screenshot(incidentId: String): ByteArray? = null
    override fun visits(childId: String?, since: Instant): Flow<List<Visit>> = flowOf(emptyList())
    override suspend fun registerDevice(token: String, role: DeviceRole): Result<Unit> = Result.success(Unit)
}
