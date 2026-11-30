package com.ayomancing.surfia.child.browser

import com.ayomancing.surfia.classifier.ContentClassifier
import com.ayomancing.surfia.classifier.ImageContext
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
import com.ayomancing.surfia.ui.screens.child.BlockReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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

    /** A whole page of text: a safe answer on it is final at once. */
    private val fullText = List(40) { "teks halaman berita olahraga" }.joinToString(" ")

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
            vm.onPageTextExtracted(url, "Berita", fullText)
        }
        vm.onPageStarted("$url#bagian")
        vm.onPageTextExtracted("$url#bagian", "Berita", fullText)
        assertEquals(1, classifier.textCalls)
        assertEquals(1, family.visits.size)
        assertEquals(PageStatus.Safe, vm.state.value.status)

        now = now.plusSeconds(61)
        vm.onPageStarted(url)
        vm.onPageTextExtracted(url, "Berita", fullText)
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

        vm.onPageTextExtracted(url, "A", fullText)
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
        vm.onPageTextExtracted(url, "Slot", "deposit slot gacor bonus new member hari ini, daftar sekarang juga")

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
    fun `large images are checked, harmful ones covered and reported`() = runTest {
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
        assertEquals(5, downloads.size)
        assertTrue(BrowserCommand.CoverImages(listOf("2")) in commands)
        val revealed = commands.filterIsInstance<BrowserCommand.RevealImages>().flatMap { it.ids }
        assertEquals(setOf("1", "3", "4", "5"), revealed.toSet())
        val (incident, evidence) = family.incidents.single()
        assertEquals(ContentKind.Image, incident.kind)
        assertEquals(ContentCategory.Pornografi, incident.category)
        assertArrayEquals("https://cdn.test/bad.jpg".toByteArray(), evidence)

        // The same image elsewhere on the next page reuses the result: no new download or incident.
        vm.onPageStarted("https://gambar.test/2")
        vm.onImagesFound("https://gambar.test/2", listOf(PageImage("9", "https://cdn.test/bad.jpg", 800, 600)))
        assertEquals(5, downloads.size)
        assertEquals(BrowserCommand.CoverImages(listOf("9")), commands.last())
        assertTrue("not even downloaded by the WebView again", vm.isBlockedImage("https://cdn.test/bad.jpg"))
        assertEquals(1, family.incidents.size)
    }

    @Test
    fun `an image the llm censors is covered, and the parent is told only when it says so`() = runTest {
        classifier.imageVerdict = { bytes ->
            when {
                String(bytes).contains("ranjang") -> censored(ContentCategory.Pornografi, notifyParent = false)
                String(bytes).contains("iklan") -> censored(ContentCategory.Judi, notifyParent = true)
                else -> verdict(ContentCategory.Aman, 1f, blocked = false)
            }
        }
        val vm = viewModel()
        val commands = commandsOf(vm)
        val url = "https://www.google.test/search?q=x"
        vm.onPageStarted(url)
        vm.onImagesFound(
            url,
            listOf(
                PageImage("1", "https://cdn.test/ranjang.jpg", 300, 300),
                PageImage("2", "https://cdn.test/tangan.jpg", 300, 300),
            ),
        )
        assertEquals(ImageContext.Page, classifier.lastImageContext)
        assertTrue(BrowserCommand.CoverImages(listOf("1")) in commands)
        assertTrue(BrowserCommand.RevealImages(listOf("2")) in commands)
        assertTrue("not downloaded again", vm.isBlockedImage("https://cdn.test/ranjang.jpg"))
        assertTrue("the llm didn't ask to tell the parent", family.incidents.isEmpty())
        assertNull("only the image is hidden, the page stays open", vm.state.value.blocked)

        vm.onImagesFound(url, listOf(PageImage("3", "https://cdn.test/iklan.jpg", 300, 300)))
        assertTrue(BrowserCommand.CoverImages(listOf("3")) in commands)
        assertEquals(ContentCategory.Judi, family.incidents.single().first.category)
        assertNull(vm.state.value.blocked)
    }

    @Test
    fun `an image the llm blocks blocks its whole page, also after a reload`() = runTest {
        classifier.imageVerdict = { verdict(ContentCategory.Kekerasan, 1f, blocked = true) }
        val vm = viewModel()
        val commands = commandsOf(vm)
        val url = "https://berita.test/sadis"
        vm.onPageStarted(url)
        vm.onImagesFound(url, listOf(PageImage("1", "https://cdn.test/gore.jpg", 800, 600)))

        assertTrue(BrowserCommand.CoverImages(listOf("1")) in commands)
        assertEquals(BlockedPage(url, ContentCategory.Kekerasan, committed = true), vm.state.value.blocked)
        val (incident, evidence) = family.incidents.single()
        assertEquals(ContentKind.Image, incident.kind)
        assertArrayEquals("https://cdn.test/gore.jpg".toByteArray(), evidence)
        assertEquals(listOf(true), family.visits.map { it.blocked })

        vm.onCloseBlockPage()
        assertTrue("a reload shows the block page again", vm.onPageStarted(url))
        assertEquals(1, family.incidents.size)
    }

    @Test
    fun `a block the llm doesn't report files no incident`() = runTest {
        classifier.textVerdict = verdict(ContentCategory.Judi, 1f, blocked = true).copy(notifyParent = false)
        var captured = false
        val vm = viewModel()
        vm.setScreenshotSource {
            captured = true
            byteArrayOf(1)
        }
        val url = "https://slot.test/promo"
        vm.onPageStarted(url)
        vm.onPageTextExtracted(url, "Slot", "deposit slot gacor bonus new member hari ini, daftar sekarang juga")

        assertEquals(BlockedPage(url, ContentCategory.Judi, committed = true), vm.state.value.blocked)
        assertTrue(family.incidents.isEmpty())
        assertFalse("no evidence is taken when nobody is told", captured)
        assertEquals(listOf(true), family.visits.map { it.blocked })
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

    // ---- Text read before the page finished loading ----------------------------------------------

    @Test
    fun `text too short to judge is ignored until there is more`() = runTest {
        val vm = viewModel()
        val url = "https://memuat.test/"
        vm.onPageStarted(url)
        vm.onPageTextExtracted(url, "", "Memuat… Menu Masuk")
        assertEquals(0, classifier.textCalls)
        assertEquals("not called safe yet", PageStatus.Checking, vm.state.value.status)
    }

    @Test
    fun `safe text sent early is checked again once the page grew, and logged once`() = runTest {
        val vm = viewModel()
        val url = "https://berita.test/a"
        vm.onPageStarted(url)
        vm.onPageTextExtracted(url, "A", "Judul berita dan menu situs saja, halaman masih dimuat oleh browser")
        assertEquals(PageStatus.Safe, vm.state.value.status)
        assertTrue("not logged before the page is complete", family.visits.isEmpty())

        classifier.textVerdict = verdict(ContentCategory.Judi, 0.9f, blocked = true)
        vm.onPageTextExtracted(url, "A", fullText)
        assertEquals(2, classifier.textCalls)
        assertEquals(ContentCategory.Judi, vm.state.value.blocked?.category)
        assertTrue("only the blocked visit", family.visits.single().blocked)
    }

    @Test
    fun `a short safe page is logged when the child moves on, text that barely grew is not sent again`() = runTest {
        val vm = viewModel()
        val url = "https://pendek.test/"
        vm.onPageStarted(url)
        vm.onPageTextExtracted(url, "P", "Halaman pendek dengan sedikit teks tentang kegiatan sekolah minggu ini")
        vm.onPageTextExtracted(url, "P", "Halaman pendek dengan sedikit teks tentang kegiatan sekolah minggu ini saja")
        assertEquals(1, classifier.textCalls)
        assertTrue(family.visits.isEmpty())

        vm.onPageStarted("https://lain.test/")
        assertEquals(url, family.visits.single().url)
        assertFalse(family.visits.single().blocked)
    }

    // ---- The site's name, and images the LLM couldn't judge ------------------------------------------

    @Test
    fun `a site whose name is on the keyword list is blocked before it loads, once reported`() = runTest {
        val vm = viewModel()
        assertTrue(vm.shouldBlockNavigation("https://bokep-indo.test/video"))
        assertTrue("its ad frames and images too", vm.shouldBlockNavigation("https://cdn.xnxx.test/banner.jpg"))

        vm.onNavigationBlocked("https://bokep-indo.test/video", committed = false)
        vm.onNavigationBlocked("https://bokep-indo.test/lain", committed = false)
        val blocked = vm.state.value.blocked!!
        assertEquals(BlockReason.DetectedSite, blocked.reason)
        assertEquals(ContentCategory.Pornografi, blocked.category)
        val incident = family.incidents.single().first
        assertTrue(incident.siteWide)
        assertEquals("bokep-indo.test", incident.domain)
        assertEquals(1, family.visits.count { it.blocked })
    }

    @Test
    fun `a site the parent allowed is not blocked by its name`() {
        classifier.allowedDomains += "bokep-indo.test"
        assertFalse(viewModel().shouldBlockNavigation("https://bokep-indo.test/"))
    }

    @Test
    fun `a rule block says the parent blocked it`() {
        classifier.blockedDomains += "judi.test"
        val vm = viewModel()
        vm.onNavigationBlocked("https://judi.test/", committed = false)
        assertEquals(BlockReason.ParentRule, vm.state.value.blocked!!.reason)
    }

    @Test
    fun `the llm judging the site's name negative blocks the page and the rest of the site`() = runTest {
        classifier.domainVerdict = { domain ->
            if (domain == "situs-dewasa.test") verdict(ContentCategory.Pornografi, 0.85f, blocked = true) else null
        }
        val vm = viewModel()
        assertFalse(vm.onPageStarted("https://situs-dewasa.test/a"))
        assertEquals(BlockReason.DetectedSite, vm.state.value.blocked!!.reason)
        assertTrue(family.incidents.single().first.siteWide)

        vm.onCloseBlockPage()
        assertTrue("next page opens on the block page", vm.onPageStarted("https://situs-dewasa.test/b"))
        assertEquals(listOf("situs-dewasa.test"), classifier.domainCalls)
        assertEquals(1, family.incidents.size)
    }

    @Test
    fun `an image the llm couldn't judge stays hidden and is asked about again by itself`() = runTest {
        var answer = verdict(ContentCategory.Aman, 1f, blocked = false, source = VerdictSource.Unavailable)
        classifier.imageVerdict = { answer }
        val vm = viewModel()
        val commands = commandsOf(vm)
        val url = "https://gambar.test/"
        vm.onPageStarted(url)
        val image = PageImage("1", "https://cdn.test/foto.jpg", 800, 600)

        vm.onImagesFound(url, listOf(image))
        assertTrue("neither shown nor covered", commands.none { it is BrowserCommand.RevealImages || it is BrowserCommand.CoverImages })
        assertFalse(vm.isBlockedImage(image.src))
        vm.onImagesFound(url, listOf(image.copy(id = "2")))
        assertEquals("waits for the retry, no second download", 1, downloads.size)

        answer = verdict(ContentCategory.Aman, 0.9f, blocked = false)
        advanceTimeBy(BrowserViewModel.IMAGE_RETRY_DELAYS_MS[0] + 1)
        assertEquals(2, downloads.size)
        assertTrue(BrowserCommand.RevealImages(listOf("1", "2")) in commands)
    }

    @Test
    fun `an image the llm never answers for stays hidden after the retries`() = runTest {
        classifier.imageVerdict = { verdict(ContentCategory.Aman, 1f, blocked = false, source = VerdictSource.Unavailable) }
        val vm = viewModel()
        val commands = commandsOf(vm)
        vm.onPageStarted("https://gambar.test/")
        vm.onImagesFound("https://gambar.test/", listOf(PageImage("1", "https://cdn.test/foto.jpg", 800, 600)))
        advanceTimeBy(60_000)
        assertEquals(1 + BrowserViewModel.IMAGE_RETRY_DELAYS_MS.size, downloads.size)
        assertTrue(commands.none { it is BrowserCommand.RevealImages || it is BrowserCommand.CoverImages })
    }

    @Test
    fun `image checks keep a per-minute budget, the rest wait their turn`() = runTest {
        val vm = viewModel()
        val commands = commandsOf(vm)
        val url = "https://galeri.test/"
        vm.onPageStarted(url)
        val max = BrowserViewModel.MAX_IMAGE_CHECKS_PER_MINUTE
        vm.onImagesFound(url, (1..max + 2).map { PageImage("i$it", "https://cdn.test/$it.jpg", 300, 300) })
        assertEquals(max, downloads.size)

        now = now.plusSeconds(61)
        advanceTimeBy(61_000)
        assertEquals(max + 2, downloads.size)
        val revealed = commands.filterIsInstance<BrowserCommand.RevealImages>().flatMap { it.ids }
        assertEquals(max + 2, revealed.size)
    }

    @Test
    fun `many harmful images on one page make one incident`() = runTest {
        classifier.imageVerdict = { verdict(ContentCategory.Pornografi, 0.9f, blocked = true) }
        val vm = viewModel()
        val commands = commandsOf(vm)
        val url = "https://hasil.test/"
        vm.onPageStarted(url)
        vm.onImagesFound(url, (1..5).map { PageImage("i$it", "https://cdn.test/$it.jpg", 300, 300) })
        assertEquals(5, commands.filterIsInstance<BrowserCommand.CoverImages>().flatMap { it.ids }.size)
        assertEquals(1, family.incidents.size)

        vm.onPageStarted("https://hasil.test/2")
        vm.onImagesFound("https://hasil.test/2", listOf(PageImage("x", "https://cdn.test/new.jpg", 300, 300)))
        assertEquals("the next page reports again", 2, family.incidents.size)
    }
}

// Shared with the accessibility monitor's tests (child/monitor/ScreenMonitorTest).
internal fun verdict(category: ContentCategory, confidence: Float, blocked: Boolean, source: VerdictSource = VerdictSource.Llm) =
    Verdict(category, confidence, mapOf(category to confidence), blocked, source)

/** An image the LLM decided to cover on its own, leaving the page open. */
internal fun censored(category: ContentCategory, notifyParent: Boolean) =
    Verdict(category, 1f, mapOf(category to 1f), blocked = false, source = VerdictSource.Llm, censor = true, notifyParent = notifyParent)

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

    var lastImageContext: ImageContext? = null

    override suspend fun classifyImage(url: String?, image: ByteArray, format: ImageFormat, context: ImageContext): Verdict {
        assertEquals(ImageFormat.Jpeg, format)
        lastImageContext = context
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
    override suspend fun setRule(domain: String, blocked: Boolean, category: ContentCategory?, source: RuleSource, path: String, childId: String?): Result<Unit> =
        Result.success(Unit)
    override suspend fun deleteRule(domain: String, path: String, childId: String?): Result<Unit> = Result.success(Unit)
    override suspend fun reportProtection(childId: String, running: Boolean): Result<Unit> = Result.success(Unit)
    override fun incidents(): Flow<List<Incident>> = flowOf(emptyList())
    override fun incident(id: String): Flow<Incident?> = emptyFlow()
    override suspend fun decide(incidentId: String, decision: Decision): Result<Unit> = Result.success(Unit)
    override suspend fun screenshot(incidentId: String): ByteArray? = null
    override fun visits(childId: String?, since: Instant): Flow<List<Visit>> = flowOf(emptyList())
    override suspend fun setAppBlocked(packageName: String, appName: String, blocked: Boolean, childId: String?): Result<Unit> = Result.success(Unit)
    override fun appUsage(childId: String?, since: LocalDate): Flow<List<com.ayomancing.surfia.data.model.AppUsage>> = flowOf(emptyList())

    /** Each addAppUsage call, in order. */
    val appUsageAdded = mutableListOf<com.ayomancing.surfia.data.model.AppUsage>()
    override suspend fun addAppUsage(
        childId: String,
        packageName: String,
        appName: String,
        day: LocalDate,
        seconds: Long,
        opened: Boolean,
        at: Instant,
    ): Result<Unit> {
        appUsageAdded += com.ayomancing.surfia.data.model.AppUsage(childId, day, packageName, appName, seconds, if (opened) 1 else 0, at)
        return Result.success(Unit)
    }
    override suspend fun registerDevice(token: String, role: DeviceRole): Result<Unit> = Result.success(Unit)
}
