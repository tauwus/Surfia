package com.ayomancing.surfia.data.local

import com.ayomancing.surfia.data.demo.DemoAuthRepository
import com.ayomancing.surfia.data.demo.DemoFamilyRepository
import com.ayomancing.surfia.data.demo.DemoSampleData
import com.ayomancing.surfia.data.model.BlockRule
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.RuleSource
import com.ayomancing.surfia.data.model.Visit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class CachedFamilyRepositoryTest {

    private val now = Instant.parse("2026-11-15T10:00:00Z")
    private val auth = DemoAuthRepository()
    private val remote = DemoFamilyRepository(auth, now, ZoneOffset.UTC, clock = { now })
    private val dao = FakeFamilyDao()

    private fun TestScope.repository() = CachedFamilyRepository(remote, dao, auth, backgroundScope)

    private suspend fun signIn() {
        assertTrue(auth.login("naruto@gmail.com", "rahasia").isSuccess)
    }

    @Test
    fun `nothing is cached while signed out`() = runTest(UnconfinedTestDispatcher()) {
        val repository = repository()
        advanceUntilIdle()

        assertTrue(repository.children().first().isEmpty())
        assertEquals("", dao.owner)
    }

    @Test
    fun `signing in fills the local tables from the server`() = runTest(UnconfinedTestDispatcher()) {
        val repository = repository()
        signIn()
        advanceUntilIdle()

        assertEquals(DemoSampleData.children().map { it.name }, repository.children().first().map { it.name })
        assertEquals(DemoSampleData.rules(now).size, repository.rules().first().size)
        assertEquals(DemoSampleData.incidents(now).size, repository.incidents().first().size)
        assertEquals(DemoSampleData.PARENT_UID, dao.owner)
    }

    @Test
    fun `a write goes to the server and comes back through the cache`() = runTest(UnconfinedTestDispatcher()) {
        val repository = repository()
        signIn()
        advanceUntilIdle()

        assertTrue(repository.addChild("Boruto", LocalDate.of(2020, 3, 27), Gender.Male).isSuccess)
        assertTrue(repository.setRule("https://www.Contoh.com/x", blocked = true, ContentCategory.Judi, RuleSource.Parent).isSuccess)
        advanceUntilIdle()

        assertEquals("Boruto", repository.children().first().last().name)
        val rule = repository.rules().first().first { it.domain == "contoh.com" }
        assertTrue(rule.blocked)
        assertEquals(ContentCategory.Judi, rule.category)
    }

    @Test
    fun `deciding an incident updates it and its rule locally`() = runTest(UnconfinedTestDispatcher()) {
        val repository = repository()
        signIn()
        advanceUntilIdle()
        val pending = repository.incidents().first().first { it.decision == Decision.Pending }

        assertTrue(repository.decide(pending.id, Decision.Allowed).isSuccess)
        advanceUntilIdle()

        assertEquals(Decision.Allowed, repository.incident(pending.id).first()?.decision)
        assertEquals(false, repository.rules().first().first { it.domain == pending.domain }.blocked)
    }

    @Test
    fun `visits are synced while they are being read`() = runTest(UnconfinedTestDispatcher()) {
        val repository = repository()
        signIn()
        advanceUntilIdle()
        assertTrue(dao.visitRows.value.isEmpty())

        val seen = mutableListOf<List<Visit>>()
        val reading = backgroundScope.launch { repository.visits(childId = null, since = Instant.EPOCH).collect { seen += it } }
        advanceUntilIdle()
        reading.cancel()

        assertEquals(DemoSampleData.visits(now, ZoneOffset.UTC).size, seen.last().size)
        // Newest first, as the screens expect.
        assertEquals(seen.last().sortedByDescending { it.createdAt }, seen.last())
    }

    @Test
    fun `the cache is emptied when the account signs out`() = runTest(UnconfinedTestDispatcher()) {
        val repository = repository()
        signIn()
        advanceUntilIdle()
        assertTrue(repository.children().first().isNotEmpty())

        auth.logout()
        advanceUntilIdle()

        assertTrue(repository.children().first().isEmpty())
        assertTrue(repository.rules().first().isEmpty())
        assertTrue(repository.incidents().first().isEmpty())
        assertEquals("", dao.owner)
    }

    @Test
    fun `data cached for the same account is kept on the next start`() = runTest(UnconfinedTestDispatcher()) {
        dao.owner = DemoSampleData.PARENT_UID
        dao.upsertIncidents(listOf(sampleIncident.toEntity()))
        signIn()

        // Before the first server snapshot arrives, the cached row is still there.
        assertEquals(DemoSampleData.PARENT_UID, dao.ownerUid())
        assertEquals("cached", dao.incidentRows.value.single().id)
        repository()
        advanceUntilIdle()
        // Afterwards the table mirrors the server (the stale row is gone).
        assertNull(dao.incidentRows.value.firstOrNull { it.id == "cached" })
    }

    @Test
    fun `rows survive the round trip through the entities`() {
        val child = Child("c1", "Naruto", LocalDate.of(2019, 10, 10), Gender.Female, saviorActive = true)
        assertEquals(child, child.toEntity(position = 3).toChild())
        assertEquals(child.copy(birthDate = null), child.copy(birthDate = null).toEntity(0).toChild())

        val rule = BlockRule("contoh.com", blocked = true, category = null, source = RuleSource.Auto, updatedAt = now)
        assertEquals(rule, rule.toEntity().toRule())
        assertEquals(rule.copy(category = ContentCategory.Kekerasan), rule.copy(category = ContentCategory.Kekerasan).toEntity().toRule())

        assertEquals(sampleIncident, sampleIncident.toEntity().toIncident())

        val visit = Visit("v1", "c1", "https://a.b/c", "a.b", "Judul", ContentCategory.Aman, blocked = false, sourceApp = null, createdAt = now)
        assertEquals(visit, visit.toEntity().toVisit())
    }

    private val sampleIncident = Incident(
        id = "cached",
        childId = "c1",
        childName = "Naruto",
        url = "",
        domain = "com.example.app",
        category = ContentCategory.Pornografi,
        confidence = 0.9f,
        kind = ContentKind.Image,
        screenshotPath = "incidentScreenshots/cached",
        sourceApp = "com.example.app",
        createdAt = now,
        decision = Decision.Blocked,
    )
}
