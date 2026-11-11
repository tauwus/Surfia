package com.ayomancing.surfia.data.demo

import com.ayomancing.surfia.data.firebase.AuthMessages
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.RuleSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class DemoRepositoriesTest {

    private val now = Instant.parse("2026-11-08T13:00:00Z")
    private val auth = DemoAuthRepository()
    private val family = DemoFamilyRepository(auth, now, ZoneOffset.UTC, clock = { now })

    private suspend fun signIn() {
        assertTrue(auth.login("naruto@gmail.com", "rahasia").isSuccess)
    }

    @Test
    fun auth_validatesInput() = runTest {
        assertEquals(AuthMessages.WRONG_CREDENTIALS, auth.login("naruto@gmail.com", "123").exceptionOrNull()?.message)
        assertEquals(AuthMessages.INVALID_EMAIL, auth.login("naruto", "123456").exceptionOrNull()?.message)
        assertEquals(AuthMessages.WEAK_PASSWORD, auth.register("Naruto", "a@b.co", "12").exceptionOrNull()?.message)
        assertNull(auth.account.value)
    }

    @Test
    fun auth_loginRegisterLogout() = runTest {
        val account = auth.login("siapa@saja.com", "123456").getOrThrow()
        assertEquals("Naruto Uzumaki", account.name)
        assertEquals("naruto@gmail.com", account.email)
        assertEquals(account, auth.account.value)

        auth.updateProfile("Naruto", "0812")
        assertEquals("0812", auth.account.value?.phone)

        auth.logout()
        assertNull(auth.account.value)

        val registered = auth.register("Hinata", "hinata@gmail.com", "rahasia").getOrThrow()
        assertEquals("Hinata", auth.account.value?.name)
        assertEquals("hinata@gmail.com", registered.email)
    }

    @Test
    fun family_isEmptyWhileSignedOut() = runTest {
        assertTrue(family.children().first().isEmpty())
        assertTrue(family.visits(null, Instant.EPOCH).first().isEmpty())
        assertNull(family.incident("demo-incident-1").first())
        assertTrue(family.setRule("a.example", true, null, RuleSource.Parent).isFailure)
    }

    @Test
    fun family_hasSampleDataWhenSignedIn() = runTest {
        signIn()
        val children = family.children().first()
        assertEquals(listOf("Budi", "Sari"), children.map { it.name })
        assertTrue(children[0].saviorActive)
        assertFalse(children[1].saviorActive)
        assertTrue(family.visits(null, now.minus(Duration.ofDays(46))).first().size > 200)
        val budiOnly = family.visits(DemoSampleData.BUDI_ID, Instant.EPOCH).first()
        assertTrue(budiOnly.isNotEmpty() && budiOnly.all { it.childId == DemoSampleData.BUDI_ID })
    }

    @Test
    fun addAndUpdateChild() = runTest {
        signIn()
        val child = family.addChild("Rina", null, Gender.Female).getOrThrow()
        assertTrue(family.setSaviorActive(child.id, true).isSuccess)
        assertTrue(family.children().first().first { it.id == child.id }.saviorActive)
        assertTrue(family.setSaviorActive("missing", true).isFailure)
    }

    @Test
    fun setRule_normalizesAndReplaces() = runTest {
        signIn()
        family.setRule("https://www.Contoh.example/path", blocked = true, ContentCategory.Judi, RuleSource.Parent)
        family.setRule("contoh.example", blocked = false, null, RuleSource.Parent)
        val rules = family.rules().first().filter { it.domain == "contoh.example" }
        assertEquals(1, rules.size)
        assertFalse(rules[0].blocked)
        assertTrue(family.deleteRule("contoh.example").isSuccess)
        assertTrue(family.rules().first().none { it.domain == "contoh.example" })
    }

    @Test
    fun reportThenDecide_writesBlacklistRule() = runTest {
        signIn()
        val id = family.reportIncident(
            Incident(
                id = "", childId = "budi", childName = "Budi", url = "https://www.Baru-Judi.example/x", domain = "",
                category = ContentCategory.Judi, confidence = 0.9f, kind = ContentKind.Text, screenshotPath = null,
                sourceApp = null, createdAt = Instant.EPOCH, decision = Decision.Allowed,
            ),
            screenshot = byteArrayOf(1, 2, 3),
        ).getOrThrow()

        val saved = requireNotNull(family.incident(id).first())
        assertEquals(Decision.Pending, saved.decision)
        assertEquals("baru-judi.example", saved.domain)
        assertEquals(now, saved.createdAt)
        assertNotNull(saved.screenshotPath)
        assertArrayEquals(byteArrayOf(1, 2, 3), family.screenshot(saved.id))

        assertTrue(family.decide(id, Decision.Blocked).isSuccess)
        assertEquals(Decision.Blocked, family.incident(id).first()?.decision)
        val rule = family.rules().first().first { it.domain == "baru-judi.example" }
        assertTrue(rule.blocked)
        assertEquals(ContentCategory.Judi, rule.category)
        assertEquals(RuleSource.Parent, rule.source)

        assertTrue(family.decide(id, Decision.Allowed).isSuccess)
        assertFalse(family.rules().first().first { it.domain == "baru-judi.example" }.blocked)
    }
}
