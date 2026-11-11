package com.ayomancing.surfia.notifications

import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.Incident
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class NewIncidentFilterTest {

    private val start = Instant.parse("2026-11-08T05:00:00Z")

    private fun incident(id: String, createdAt: Instant, decision: Decision = Decision.Pending) = Incident(
        id = id,
        childId = "c1",
        childName = "Boruto",
        url = "https://situs-judi.example/",
        domain = "situs-judi.example",
        category = ContentCategory.Judi,
        confidence = 0.9f,
        kind = ContentKind.Text,
        screenshotPath = null,
        sourceApp = null,
        createdAt = createdAt,
        decision = decision,
    )

    @Test
    fun ignoresIncidentsFromBeforeTheStart() {
        val filter = NewIncidentFilter(start)
        val old = incident("old", start.minusSeconds(60))
        assertTrue(filter.take(listOf(old)).isEmpty())
    }

    @Test
    fun returnsEachNewPendingIncidentOnce() {
        val filter = NewIncidentFilter(start)
        val first = incident("a", start.plusSeconds(1))
        assertEquals(listOf(first), filter.take(listOf(first)))

        val second = incident("b", start.plusSeconds(5))
        // Newest first, as the repository emits; "a" was already shown.
        assertEquals(listOf(second), filter.take(listOf(second, first)))
        assertTrue(filter.take(listOf(second, first)).isEmpty())
    }

    @Test
    fun skipsDecidedIncidents() {
        val filter = NewIncidentFilter(start)
        val decided = incident("a", start.plusSeconds(1), Decision.Blocked)
        assertTrue(filter.take(listOf(decided)).isEmpty())
    }

    @Test
    fun anIncidentAtTheStartCounts() {
        val filter = NewIncidentFilter(start)
        val exact = incident("a", start)
        assertEquals(listOf(exact), filter.take(listOf(exact)))
    }
}
