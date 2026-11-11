package com.ayomancing.surfia.data.report

import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentCategory.Aman
import com.ayomancing.surfia.data.model.ContentCategory.Judi
import com.ayomancing.surfia.data.model.ContentCategory.Kekerasan
import com.ayomancing.surfia.data.model.ContentCategory.Pornografi
import com.ayomancing.surfia.data.model.Visit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class ReportAggregatorTest {

    private val jakarta: ZoneId = ZoneId.of("Asia/Jakarta")

    /** Sunday 8 November 2026, 12:00 WIB. */
    private val sundayNoon: Instant = wib(2026, 11, 8, 12)

    private var nextId = 0

    private fun wib(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Instant =
        LocalDateTime.of(year, month, day, hour, minute).atZone(jakarta).toInstant()

    private fun visit(at: Instant, category: ContentCategory = Aman, blocked: Boolean = category.isNegative) = Visit(
        id = "v${nextId++}",
        childId = "c1",
        url = "https://example.com/",
        domain = "example.com",
        title = "",
        category = category,
        blocked = blocked,
        sourceApp = null,
        createdAt = at,
    )

    /** [count] visits of [category] at noon WIB, [daysAgo] days before 8 Nov 2026. */
    private fun visitsDaysAgo(daysAgo: Long, count: Int, category: ContentCategory = Pornografi): List<Visit> {
        val date = LocalDate.of(2026, 11, 8).minusDays(daysAgo)
        return List(count) { visit(wib(date.year, date.monthValue, date.dayOfMonth, 12), category) }
    }

    private fun <T : Any> notNull(value: T?): T {
        assertNotNull(value)
        return value!!
    }

    // --- Empty and all-safe input ---

    @Test
    fun emptyInputGivesZerosAndSevenEmptyDays() {
        for (period in ReportPeriod.entries) {
            val report = ReportAggregator.aggregate(emptyList(), period, sundayNoon, jakarta)
            assertEquals(0, report.visited)
            assertEquals(0, report.blocked)
            assertEquals(0, report.total)
            assertEquals(7, report.daily.size)
            assertTrue(report.daily.all { it.negativeCount == 0 })
            assertTrue(report.categories.isEmpty())
            assertTrue(report.riskyHours.isEmpty())
            assertNull(report.anomaly)
            assertEquals(HomeSummaryData(0, 0, 0), ReportAggregator.summarize(emptyList(), period, sundayNoon, jakarta))
        }
    }

    @Test
    fun onlySafeVisitsHaveNoNegativeData() {
        val visits = visitsDaysAgo(0, 4, Aman) + visitsDaysAgo(10, 6, Aman)
        val report = ReportAggregator.aggregate(visits, ReportPeriod.All, sundayNoon, jakarta)
        assertEquals(10, report.visited)
        assertEquals(0, report.blocked)
        assertEquals(10, report.total)
        assertTrue(report.daily.all { it.negativeCount == 0 })
        assertTrue(report.categories.isEmpty())
        assertTrue(report.riskyHours.isEmpty())
        assertNull(report.anomaly)
        assertEquals(HomeSummaryData(100, 10, 0), ReportAggregator.summarize(visits, ReportPeriod.All, sundayNoon, jakarta))
    }

    // --- Totals per period ---

    @Test
    fun totalsFollowThePeriod() {
        val visits = visitsDaysAgo(0, 2, Aman) + // today, allowed
            visitsDaysAgo(0, 1, Judi) + // today, blocked
            visitsDaysAgo(1, 3, Aman) + // yesterday
            visitsDaysAgo(29, 1, Kekerasan) + // first day of the 30-day window
            visitsDaysAgo(30, 5, Aman) // just outside it

        fun totals(period: ReportPeriod) = ReportAggregator.aggregate(visits, period, sundayNoon, jakarta)
            .let { Triple(it.visited, it.blocked, it.total) }

        assertEquals(Triple(2, 1, 3), totals(ReportPeriod.Daily))
        assertEquals(Triple(5, 2, 7), totals(ReportPeriod.Monthly))
        assertEquals(Triple(10, 2, 12), totals(ReportPeriod.All))
    }

    @Test
    fun allowedNegativeVisitCountsAsVisitedAndNegative() {
        val visits = listOf(visit(sundayNoon, Judi, blocked = false))
        val report = ReportAggregator.aggregate(visits, ReportPeriod.Daily, sundayNoon, jakarta)
        assertEquals(1, report.visited)
        assertEquals(0, report.blocked)
        assertEquals(1, report.daily.last().negativeCount)
        assertEquals(listOf(CategoryShareData(Judi, 100)), report.categories)
    }

    // --- Category percents ---

    @Test
    fun categoryPercentsUseLargestRemainder() {
        // 5 / 3 / 1 of 9 = 55.6 / 33.3 / 11.1 → floors 55 + 33 + 11 = 99; the largest remainder gets +1.
        val visits = visitsDaysAgo(0, 5, Pornografi) + visitsDaysAgo(0, 3, Judi) +
            visitsDaysAgo(0, 1, Kekerasan) + visitsDaysAgo(0, 7, Aman)
        val categories = ReportAggregator.aggregate(visits, ReportPeriod.Daily, sundayNoon, jakarta).categories
        assertEquals(
            listOf(CategoryShareData(Pornografi, 56), CategoryShareData(Judi, 33), CategoryShareData(Kekerasan, 11)),
            categories,
        )
    }

    @Test
    fun equalCategoriesStillSumToHundred() {
        val visits = visitsDaysAgo(0, 1, Kekerasan) + visitsDaysAgo(0, 1, Judi) + visitsDaysAgo(0, 1, Pornografi)
        val categories = ReportAggregator.aggregate(visits, ReportPeriod.Daily, sundayNoon, jakarta).categories
        assertEquals(100, categories.sumOf { it.percent })
        // Ties keep the enum order; the first gets the leftover point.
        assertEquals(
            listOf(CategoryShareData(Pornografi, 34), CategoryShareData(Judi, 33), CategoryShareData(Kekerasan, 33)),
            categories,
        )
    }

    @Test
    fun categoriesAreSortedDescendingAndOnlyNegative() {
        val visits = visitsDaysAgo(0, 1, Pornografi) + visitsDaysAgo(0, 2, Kekerasan) + visitsDaysAgo(0, 50, Aman)
        val categories = ReportAggregator.aggregate(visits, ReportPeriod.All, sundayNoon, jakarta).categories
        assertEquals(listOf(CategoryShareData(Kekerasan, 67), CategoryShareData(Pornografi, 33)), categories)
    }

    @Test
    fun categoriesOnlyCountThePeriod() {
        val visits = visitsDaysAgo(0, 1, Judi) + visitsDaysAgo(3, 4, Pornografi)
        val daily = ReportAggregator.aggregate(visits, ReportPeriod.Daily, sundayNoon, jakarta).categories
        assertEquals(listOf(CategoryShareData(Judi, 100)), daily)
        val monthly = ReportAggregator.aggregate(visits, ReportPeriod.Monthly, sundayNoon, jakarta).categories
        assertEquals(listOf(CategoryShareData(Pornografi, 80), CategoryShareData(Judi, 20)), monthly)
    }

    // --- Daily chart ---

    @Test
    fun dailyChartEndingOnSundayRunsMondayToSunday() {
        val visits = visitsDaysAgo(0, 1) + visitsDaysAgo(3, 4) + visitsDaysAgo(6, 2) +
            visitsDaysAgo(7, 9) + // older than the chart
            visitsDaysAgo(3, 5, Aman) // safe visits are not counted
        val daily = ReportAggregator.aggregate(visits, ReportPeriod.Daily, sundayNoon, jakarta).daily
        assertEquals(listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min"), daily.map { it.label })
        assertEquals((2..8).map { LocalDate.of(2026, 11, it) }, daily.map { it.date })
        assertEquals(listOf(2, 0, 0, 4, 0, 0, 1), daily.map { it.negativeCount })
    }

    @Test
    fun dailyChartCrossesTheWeekBoundary() {
        // Wednesday 11 November 2026: Thursday 5 Nov .. Wednesday 11 Nov.
        val wednesday = wib(2026, 11, 11, 9)
        val visits = listOf(
            visit(wib(2026, 11, 8, 23), Judi), // Sunday
            visit(wib(2026, 11, 9, 0, 30), Judi), // Monday
            visit(wib(2026, 11, 9, 0, 45), Judi), // Monday
        )
        val daily = ReportAggregator.aggregate(visits, ReportPeriod.All, wednesday, jakarta).daily
        assertEquals(listOf("Kam", "Jum", "Sab", "Min", "Sen", "Sel", "Rab"), daily.map { it.label })
        assertEquals(LocalDate.of(2026, 11, 11), daily.last().date)
        assertEquals(listOf(0, 0, 0, 1, 2, 0, 0), daily.map { it.negativeCount })
    }

    @Test
    fun dailyChartCrossesMonthAndYearBoundaries() {
        val newYear = wib(2027, 1, 2, 8)
        val daily = ReportAggregator.aggregate(emptyList(), ReportPeriod.All, newYear, jakarta).daily
        assertEquals(LocalDate.of(2026, 12, 27), daily.first().date)
        assertEquals(LocalDate.of(2027, 1, 2), daily.last().date)
        assertEquals(listOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab"), daily.map { it.label })
    }

    // --- Zones ---

    @Test
    fun daysAndHoursFollowTheZone() {
        // 18:30 UTC on Saturday 7 Nov = 01:30 WIB on Sunday 8 Nov.
        val at = LocalDateTime.of(2026, 11, 7, 18, 30).toInstant(ZoneOffset.UTC)
        val now = LocalDateTime.of(2026, 11, 8, 3, 0).toInstant(ZoneOffset.UTC) // 10:00 WIB, Sunday in both
        val visits = listOf(visit(at, Pornografi))

        val inJakarta = ReportAggregator.aggregate(visits, ReportPeriod.Daily, now, jakarta)
        assertEquals(1, inJakarta.total)
        assertEquals(1, inJakarta.daily.last().negativeCount)
        assertEquals(listOf(RiskyHour(1, 1)), inJakarta.riskyHours)

        val inUtc = ReportAggregator.aggregate(visits, ReportPeriod.Daily, now, ZoneOffset.UTC)
        assertEquals(0, inUtc.total) // it was yesterday in UTC
        assertEquals(listOf(0, 0, 0, 0, 0, 1, 0), inUtc.daily.map { it.negativeCount })
        assertEquals("Sab", inUtc.daily[5].label)
        assertTrue(inUtc.riskyHours.isEmpty())
        assertEquals(listOf(RiskyHour(18, 1)), ReportAggregator.aggregate(visits, ReportPeriod.All, now, ZoneOffset.UTC).riskyHours)
    }

    // --- Risky hours ---

    @Test
    fun riskyHoursAreTheTopThreeNegativeHours() {
        val visits = List(3) { visit(wib(2026, 11, 8, 2, it), Pornografi) } +
            List(3) { visit(wib(2026, 11, 7, 22, it), Judi) } +
            List(2) { visit(wib(2026, 11, 6, 15, it), Kekerasan) } +
            List(1) { visit(wib(2026, 11, 6, 10), Judi) } +
            List(9) { visit(wib(2026, 11, 6, 9, it), Aman) } // safe browsing never makes an hour risky
        val risky = ReportAggregator.aggregate(visits, ReportPeriod.All, sundayNoon, jakarta).riskyHours
        // Ties go to the earlier hour.
        assertEquals(listOf(RiskyHour(2, 3), RiskyHour(22, 3), RiskyHour(15, 2)), risky)
    }

    @Test
    fun fewerThanThreeRiskyHours() {
        val visits = listOf(visit(wib(2026, 11, 8, 7), Judi))
        assertEquals(listOf(RiskyHour(7, 1)), ReportAggregator.aggregate(visits, ReportPeriod.Daily, sundayNoon, jakarta).riskyHours)
    }

    // --- Anomaly ---

    /** Two negatives a week for the 3 weeks before the last 7 days (average 2 a week). */
    private val steadyBaseline = visitsDaysAgo(8, 2) + visitsDaysAgo(15, 2) + visitsDaysAgo(25, 2)

    @Test
    fun weeklyAnomalyWhenNegativesJump() {
        val visits = steadyBaseline + visitsDaysAgo(0, 3) + visitsDaysAgo(6, 3)
        for (period in listOf(ReportPeriod.Monthly, ReportPeriod.All)) {
            val anomaly = notNull(ReportAggregator.aggregate(visits, period, sundayNoon, jakarta).anomaly)
            assertEquals(6, anomaly.currentCount)
            assertEquals(2.0, anomaly.previousAverage, 1e-9)
            assertEquals(3.0, anomaly.ratio, 1e-9)
            assertEquals(
                "Percobaan akses konten negatif minggu ini naik 3,0× dibanding rata-rata 3 minggu sebelumnya.",
                anomaly.message,
            )
        }
    }

    @Test
    fun anomalyRatioIsFormattedWithAComma() {
        // 9 negatives in the 3 weeks before (average 3), 7 now → 2.33×.
        val visits = visitsDaysAgo(9, 9) + visitsDaysAgo(1, 7)
        val anomaly = notNull(ReportAggregator.aggregate(visits, ReportPeriod.Monthly, sundayNoon, jakarta).anomaly)
        assertTrue(anomaly.message, anomaly.message.contains("naik 2,3×"))
    }

    @Test
    fun exactlyOneAndAHalfTimesIsAnAnomaly() {
        val visits = steadyBaseline + visitsDaysAgo(2, 3)
        val anomaly = notNull(ReportAggregator.aggregate(visits, ReportPeriod.Monthly, sundayNoon, jakarta).anomaly)
        assertEquals(1.5, anomaly.ratio, 1e-9)
    }

    @Test
    fun noAnomalyBelowOneAndAHalfTimes() {
        // 9 in the baseline (average 3), 4 now → 1.33×.
        val visits = visitsDaysAgo(9, 3) + visitsDaysAgo(16, 3) + visitsDaysAgo(23, 3) + visitsDaysAgo(0, 4)
        assertNull(ReportAggregator.aggregate(visits, ReportPeriod.Monthly, sundayNoon, jakarta).anomaly)
    }

    @Test
    fun noAnomalyBelowThreeAttempts() {
        // Baseline has visits but no negatives; 2 negatives now is too few to flag.
        val visits = visitsDaysAgo(10, 20, Aman) + visitsDaysAgo(0, 2)
        assertNull(ReportAggregator.aggregate(visits, ReportPeriod.Monthly, sundayNoon, jakarta).anomaly)
    }

    @Test
    fun anomalyFromZeroNegativesBefore() {
        val visits = visitsDaysAgo(10, 20, Aman) + visitsDaysAgo(0, 4)
        val anomaly = notNull(ReportAggregator.aggregate(visits, ReportPeriod.Monthly, sundayNoon, jakarta).anomaly)
        assertEquals(0.0, anomaly.previousAverage, 0.0)
        assertTrue(anomaly.ratio.isInfinite())
        assertEquals(
            "Ada 4 percobaan akses konten negatif minggu ini, padahal 3 minggu sebelumnya tidak ada.",
            anomaly.message,
        )
    }

    @Test
    fun noAnomalyWithoutAnyHistory() {
        // A new install: lots of negatives, but nothing to compare with.
        val visits = visitsDaysAgo(0, 10)
        assertNull(ReportAggregator.aggregate(visits, ReportPeriod.Monthly, sundayNoon, jakarta).anomaly)
        assertNull(ReportAggregator.aggregate(visits, ReportPeriod.Daily, sundayNoon, jakarta).anomaly)
    }

    @Test
    fun visitsOlderThanTheBaselineAreIgnored() {
        // 28+ days ago is outside the 3 baseline weeks, so the history is empty.
        val visits = visitsDaysAgo(28, 30, Aman) + visitsDaysAgo(0, 5)
        assertNull(ReportAggregator.aggregate(visits, ReportPeriod.All, sundayNoon, jakarta).anomaly)
    }

    @Test
    fun dailyAnomalyComparesTodayWithThePreviousWeek() {
        // 7 negatives over the previous 7 days (average 1 a day), 3 today → 3×.
        val visits = (1L..7L).flatMap { visitsDaysAgo(it, 1) } + visitsDaysAgo(0, 3)
        val anomaly = notNull(ReportAggregator.aggregate(visits, ReportPeriod.Daily, sundayNoon, jakarta).anomaly)
        assertEquals(3, anomaly.currentCount)
        assertEquals(1.0, anomaly.previousAverage, 1e-9)
        assertEquals(
            "Percobaan akses konten negatif hari ini naik 3,0× dibanding rata-rata harian minggu sebelumnya.",
            anomaly.message,
        )
        // The same data seen weekly: 9 negatives in the last 7 days vs 1 in the 3 weeks before.
        val weekly = notNull(ReportAggregator.aggregate(visits, ReportPeriod.Monthly, sundayNoon, jakarta).anomaly)
        assertEquals(9, weekly.currentCount)
    }

    @Test
    fun noDailyAnomalyOnAnOrdinaryDay() {
        val visits = (1L..7L).flatMap { visitsDaysAgo(it, 2) } + visitsDaysAgo(0, 2)
        assertNull(ReportAggregator.aggregate(visits, ReportPeriod.Daily, sundayNoon, jakarta).anomaly)
    }

    // --- Home summary ---

    @Test
    fun summaryCountsPositiveAndNegative() {
        val visits = visitsDaysAgo(0, 2, Aman) + visitsDaysAgo(0, 1, Judi) + visitsDaysAgo(5, 7, Aman)
        assertEquals(HomeSummaryData(67, 2, 1), ReportAggregator.summarize(visits, ReportPeriod.Daily, sundayNoon, jakarta))
        assertEquals(HomeSummaryData(90, 9, 1), ReportAggregator.summarize(visits, ReportPeriod.Monthly, sundayNoon, jakarta))
    }

    @Test
    fun summaryPercentRoundsButNeverHidesTheMinority() {
        fun percent(positive: Int, negative: Int) = ReportAggregator.summarize(
            visitsDaysAgo(0, positive, Aman) + visitsDaysAgo(0, negative, Kekerasan),
            ReportPeriod.All,
            sundayNoon,
            jakarta,
        ).positivePercent

        assertEquals(50, percent(1, 1))
        assertEquals(33, percent(1, 2))
        assertEquals(99, percent(199, 1)) // 99.5 would round to 100
        assertEquals(1, percent(1, 199)) // 0.5 rounds up to 1
        assertEquals(1, percent(1, 299)) // 0.33 would round to 0
        assertEquals(0, percent(0, 3))
        assertEquals(100, percent(3, 0))
    }

    // --- Period helpers ---

    @Test
    fun periodWindowsAndQueryStart() {
        val todayStart = wib(2026, 11, 8, 0)
        assertNull(ReportPeriod.All.periodStart(sundayNoon, jakarta))
        assertEquals(todayStart, ReportPeriod.Daily.periodStart(sundayNoon, jakarta))
        assertEquals(wib(2026, 10, 10, 0), ReportPeriod.Monthly.periodStart(sundayNoon, jakarta))

        assertEquals(Instant.EPOCH, ReportPeriod.All.since(sundayNoon, jakarta))
        assertEquals(wib(2026, 11, 1, 0), ReportPeriod.Daily.since(sundayNoon, jakarta))
        assertEquals(wib(2026, 10, 10, 0), ReportPeriod.Monthly.since(sundayNoon, jakarta))
    }

    @Test
    fun querySinceCoversEverythingTheReportUses() {
        val visits = (0L..40L).flatMap { visitsDaysAgo(it, (it % 4).toInt() + 1, if (it % 3 == 0L) Aman else Judi) }
        for (period in ReportPeriod.entries) {
            val since = period.since(sundayNoon, jakarta)
            val queried = visits.filter { !it.createdAt.isBefore(since) }
            assertEquals(
                period.name,
                ReportAggregator.aggregate(visits, period, sundayNoon, jakarta),
                ReportAggregator.aggregate(queried, period, sundayNoon, jakarta),
            )
        }
    }

    @Test
    fun periodFromTabIndex() {
        assertEquals(ReportPeriod.All, ReportPeriod.fromIndex(0))
        assertEquals(ReportPeriod.Daily, ReportPeriod.fromIndex(1))
        assertEquals(ReportPeriod.Monthly, ReportPeriod.fromIndex(2))
        assertEquals(ReportPeriod.All, ReportPeriod.fromIndex(7))
    }
}
