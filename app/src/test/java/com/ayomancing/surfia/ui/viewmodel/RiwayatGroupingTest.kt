package com.ayomancing.surfia.ui.viewmodel

import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.Visit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class RiwayatGroupingTest {

    private val zone = ZoneId.of("Asia/Jakarta")
    private val today = LocalDate.of(2026, 11, 27)

    private fun visit(id: String, domain: String, at: LocalDateTime, category: ContentCategory = ContentCategory.Aman) = Visit(
        id = id,
        childId = "c1",
        url = "https://$domain/",
        domain = domain,
        title = "",
        category = category,
        blocked = category.isNegative,
        sourceApp = null,
        createdAt = at.atZone(zone).toInstant(),
    )

    private val visits = listOf(
        visit("a", "wikipedia.org", LocalDateTime.of(2026, 11, 27, 10, 0)),
        visit("b", "youtube.com", LocalDateTime.of(2026, 11, 27, 8, 0)),
        visit("c", "situs-judi.example", LocalDateTime.of(2026, 11, 26, 22, 0), ContentCategory.Judi),
        visit("d", "wikipedia.org", LocalDateTime.of(2026, 11, 20, 9, 0)),
    )

    @Test
    fun `groups per day, newest day first, with today and yesterday labels`() {
        val days = groupVisitsByDay(visits.shuffled(), query = "", zone = zone, today = today)

        assertEquals(listOf("2026-11-27", "2026-11-26", "2026-11-20"), days.map { it.key })
        assertTrue(days[0].title.startsWith("Hari ini · "))
        assertTrue(days[1].title.startsWith("Kemarin · "))
        assertFalse(days[2].title.startsWith("Hari ini") || days[2].title.startsWith("Kemarin"))
        // Newest visit first inside a day.
        assertEquals(listOf("a", "b"), days[0].items.map { it.id })
    }

    @Test
    fun `negative visits are shown as negative`() {
        val days = groupVisitsByDay(visits, query = "", zone = zone, today = today)

        val judi = days.single { it.key == "2026-11-26" }.items.single()
        assertFalse(judi.isPositive)
        assertTrue(judi.isBlocked)
    }

    @Test
    fun `search keeps only matching visits, ignoring case and spaces`() {
        val days = groupVisitsByDay(visits, query = "  WIKI ", zone = zone, today = today)

        assertEquals(listOf("2026-11-27", "2026-11-20"), days.map { it.key })
        assertEquals(listOf("a"), days[0].items.map { it.id })
    }

    @Test
    fun `no match gives no days`() {
        assertTrue(groupVisitsByDay(visits, query = "tidak-ada", zone = zone, today = today).isEmpty())
    }
}
