package com.ayomancing.surfia

import com.ayomancing.surfia.classifier.SurfiaContentClassifier
import com.ayomancing.surfia.data.demo.DemoAuthRepository
import com.ayomancing.surfia.data.demo.DemoFamilyRepository
import com.ayomancing.surfia.data.firebase.AuthMessages
import com.ayomancing.surfia.data.model.BlockRule
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.ProtectionStatus
import com.ayomancing.surfia.data.model.RuleSource
import com.ayomancing.surfia.data.model.decisionTarget
import com.ayomancing.surfia.data.model.pagePath
import com.ayomancing.surfia.data.model.protectionStatus
import com.ayomancing.surfia.data.model.ruleKey
import com.ayomancing.surfia.ui.viewmodel.SaviorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

/** The four safety fixes after the two-device test of 2026-11-22. */
@OptIn(ExperimentalCoroutinesApi::class)
class SafetyFixesTest {

    private val dispatcher = StandardTestDispatcher()
    private val now = Instant.parse("2026-11-22T06:00:00Z")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    // ---- Page rules -----------------------------------------------------------------------------

    @Test
    fun `page paths ignore the scheme, fragment and a trailing slash`() {
        assertEquals("/wiki/Perjudian_daring", pagePath("https://id.wikipedia.org/wiki/Perjudian_daring"))
        assertEquals("/wiki/Perjudian_daring", pagePath("id.wikipedia.org/wiki/Perjudian_daring/"))
        assertEquals("/watch?v=abc", pagePath("https://m.youtube.com/watch?v=abc#t=10"))
        assertEquals("/", pagePath("https://example.com"))
        assertEquals("/", pagePath("example.com/"))
        assertEquals("", pagePath(""))
        assertEquals("example.com", ruleKey("example.com", ""))
        assertNotEquals(ruleKey("a.com", "/x"), ruleKey("a.com", "/y"))
        assertFalse('/' in ruleKey("id.wikipedia.org", "/wiki/Perjudian_daring"))
    }

    private val rules = MutableStateFlow<List<BlockRule>>(emptyList())
    private val classifier = SurfiaContentClassifier(remote = null, rules = rules)

    private fun rule(domain: String, blocked: Boolean, path: String = "") =
        BlockRule(domain, blocked, ContentCategory.Judi, RuleSource.Parent, Instant.EPOCH, path)

    @Test
    fun `blocking one article blocks only that page`() {
        rules.value = listOf(rule("id.wikipedia.org", blocked = true, path = "/wiki/Perjudian_daring"))

        assertEquals(true, classifier.ruleVerdict("https://id.wikipedia.org/wiki/Perjudian_daring")?.blocked)
        assertNull("other pages are still checked normally", classifier.ruleVerdict("https://id.wikipedia.org/wiki/Matematika"))
    }

    @Test
    fun `allowing one page does not whitelist the whole site`() {
        rules.value = listOf(rule("youtube.com", blocked = false, path = "/watch?v=aman"))

        assertEquals(false, classifier.ruleVerdict("https://www.youtube.com/watch?v=aman")?.blocked)
        assertNull(classifier.ruleVerdict("https://www.youtube.com/watch?v=lain"))
    }

    @Test
    fun `a page rule beats the site's rule on that page only`() {
        rules.value = listOf(
            rule("contoh.com", blocked = true),
            rule("contoh.com", blocked = false, path = "/belajar"),
        )

        assertEquals(false, classifier.ruleVerdict("https://contoh.com/belajar")?.blocked)
        assertEquals(true, classifier.ruleVerdict("https://contoh.com/lain")?.blocked)
    }

    private fun incident(url: String, domain: String) = Incident(
        id = "", childId = "budi", childName = "Budi", url = url, domain = domain,
        category = ContentCategory.Judi, confidence = 0.9f, kind = ContentKind.Text, screenshotPath = null,
        sourceApp = null, createdAt = Instant.EPOCH, decision = Decision.Pending,
    )

    @Test
    fun `a decision on a web page writes a rule for that page, on an app none`() = runTest(dispatcher) {
        val auth = DemoAuthRepository()
        val family = DemoFamilyRepository(auth, now, ZoneOffset.UTC, clock = { now })
        auth.login("naruto@gmail.com", "rahasia")
        val before = family.rules().first().size

        val web = family.reportIncident(incident("https://id.wikipedia.org/wiki/Perjudian_daring", ""), null).getOrThrow()
        family.decide(web, Decision.Allowed).getOrThrow()
        val written = family.rules().first().first { it.domain == "id.wikipedia.org" }
        assertEquals("/wiki/Perjudian_daring", written.path)
        assertFalse(written.blocked)

        val app = family.reportIncident(incident(url = "", domain = "com.zhiliaoapp.musically"), null).getOrThrow()
        family.decide(app, Decision.Allowed).getOrThrow()
        assertEquals(Decision.Allowed, family.incident(app).first()?.decision)
        assertEquals("no whitelist for an app", before + 1, family.rules().first().size)
        assertNull(incident("", "com.zhiliaoapp.musically").decisionTarget())
    }

    @Test
    fun `a decision on a site judged by its name covers the whole site`() = runTest(dispatcher) {
        val siteWide = incident("https://dewasa.example/video/1", "").copy(siteWide = true)
        assertEquals("dewasa.example" to "", siteWide.decisionTarget())

        val auth = DemoAuthRepository()
        val family = DemoFamilyRepository(auth, now, ZoneOffset.UTC, clock = { now })
        auth.login("naruto@gmail.com", "rahasia")
        val id = family.reportIncident(siteWide, null).getOrThrow()
        assertTrue(family.incident(id).first()!!.siteWide)
        family.decide(id, Decision.Blocked).getOrThrow()
        val rule = family.rules().first().first { it.domain == "dewasa.example" }
        assertEquals("", rule.path)
        assertTrue(rule.blocked)
    }

    // ---- Protection status ----------------------------------------------------------------------

    private val child = Child("c1", "Andi", null, Gender.Male, saviorActive = true)

    @Test
    fun `the parent sees whether protection really runs`() {
        assertEquals(ProtectionStatus.Off, child.copy(saviorActive = false).protectionStatus(now))
        assertEquals(ProtectionStatus.NotConnected, child.protectionStatus(now))
        assertEquals(
            ProtectionStatus.ServiceOff,
            child.copy(protectionOn = false, protectionSeenAt = now).protectionStatus(now),
        )
        assertEquals(
            ProtectionStatus.Active,
            child.copy(protectionOn = true, protectionSeenAt = now.minus(Duration.ofMinutes(20))).protectionStatus(now),
        )
        assertEquals(
            ProtectionStatus.NotConnected,
            child.copy(protectionOn = true, protectionSeenAt = now.minus(Duration.ofHours(2))).protectionStatus(now),
        )
    }

    @Test
    fun `a protection report reaches the parent's list`() = runTest(dispatcher) {
        val auth = DemoAuthRepository()
        val family = DemoFamilyRepository(auth, now, ZoneOffset.UTC, clock = { now })
        auth.login("naruto@gmail.com", "rahasia")
        val id = family.children().first().first().id

        family.reportProtection(id, running = true).getOrThrow()
        val reported = family.children().first().first { it.id == id }
        assertTrue(reported.protectionOn)
        assertEquals(now, reported.protectionSeenAt)
    }

    // ---- Savior off needs the parent's password -------------------------------------------------

    @Test
    fun `savior goes off only with the parent's password`() = runTest(dispatcher) {
        val auth = DemoAuthRepository()
        val family = DemoFamilyRepository(auth, now, ZoneOffset.UTC, clock = { now })
        auth.login("naruto@gmail.com", "rahasia")
        val id = family.children().first().first { it.saviorActive }.id
        val vm = SaviorViewModel(family, id, auth)
        backgroundScope.launch { vm.child.collect { } }
        advanceUntilIdle()

        var done = false
        vm.turnOff("123") { done = true }
        assertEquals(AuthMessages.WRONG_PASSWORD, vm.messages.first())
        advanceUntilIdle()
        assertFalse(done)
        assertTrue(family.children().first().first { it.id == id }.saviorActive)

        vm.turnOff("rahasia") { done = true }
        advanceUntilIdle()
        assertTrue(done)
        assertFalse(family.children().first().first { it.id == id }.saviorActive)
    }
}
