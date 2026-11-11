package com.ayomancing.surfia.data.demo

import com.ayomancing.surfia.data.model.Decision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class DemoSampleDataTest {

    private val now = Instant.parse("2026-11-08T13:00:00Z")
    private val zone = ZoneOffset.UTC
    private val visits = DemoSampleData.visits(now, zone)

    @Test
    fun visits_areDeterministic() {
        assertEquals(visits, DemoSampleData.visits(now, zone))
    }

    @Test
    fun visits_coverTheLast45DaysNewestFirst() {
        assertTrue("count ${visits.size}", visits.size in 220..280)
        val oldest = now.minus(Duration.ofDays(DemoSampleData.VISIT_DAYS.toLong()))
        assertTrue(visits.all { !it.createdAt.isAfter(now) && it.createdAt.isAfter(oldest) })
        assertEquals(visits.sortedByDescending { it.createdAt }, visits)
        assertEquals(visits.size, visits.map { it.id }.toSet().size)
        assertTrue(visits.map { it.childId }.toSet() == setOf(DemoSampleData.BUDI_ID, DemoSampleData.SARI_ID))
    }

    @Test
    fun visits_areMostlySafe_andNegativeOnesAreBlocked() {
        val negative = visits.filter { it.category.isNegative }
        assertTrue(negative.size * 2 < visits.size)
        assertTrue(negative.isNotEmpty())
        assertTrue(visits.all { it.blocked == it.category.isNegative })
    }

    @Test
    fun negativeContent_peaksInTheEveningAndLateNight() {
        fun ratio(hours: IntRange?) = visits
            .filter { val h = it.createdAt.atZone(zone).hour; if (hours == null) h !in 7..17 else h in hours }
            .let { list -> list.count { it.category.isNegative }.toDouble() / list.size }
        assertTrue(ratio(null) > ratio(7..17))
    }

    @Test
    fun lastWeek_hasASpikeOfNegativeContent() {
        val weekAgo = now.minus(Duration.ofDays(7))
        val twoWeeksAgo = now.minus(Duration.ofDays(14))
        val lastWeek = visits.count { it.category.isNegative && it.createdAt.isAfter(weekAgo) }
        val weekBefore = visits.count {
            it.category.isNegative && it.createdAt.isAfter(twoWeeksAgo) && !it.createdAt.isAfter(weekAgo)
        }
        assertTrue("last week $lastWeek, week before $weekBefore", lastWeek > weekBefore * 2)
    }

    @Test
    fun incidents_coverEachDecision() {
        val decisions = DemoSampleData.incidents(now).map { it.decision }.toSet()
        assertEquals(setOf(Decision.Pending, Decision.Blocked, Decision.Allowed), decisions)
    }

    @Test
    fun rules_haveWhitelistAndBlacklist() {
        val rules = DemoSampleData.rules(now)
        assertTrue(rules.any { it.blocked } && rules.any { !it.blocked })
        assertEquals(rules.sortedByDescending { it.updatedAt }, rules)
    }
}
