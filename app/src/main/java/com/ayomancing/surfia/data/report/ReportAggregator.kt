package com.ayomancing.surfia.data.report

import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.Visit
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Fungsi 3: turns the raw visit log into the numbers of the Laporan Aktifitas and Home screens.
 * Pure and deterministic: the same visits, period, `now` and zone always give the same result.
 *
 * "Negative" means a visit whose category is not Aman, whether it was blocked or not.
 * Pass the visits of one child (or of all children) since [ReportPeriod.since].
 */
object ReportAggregator {
    /** Days in the "Konten Negatif per Hari" chart. */
    const val CHART_DAYS = 7

    /** Hours listed as risky. */
    const val RISKY_HOUR_COUNT = 3

    /** An anomaly needs at least this many negative attempts in the current window... */
    const val ANOMALY_MIN_COUNT = 3

    /** ...and at least 1.5× (3/2) the average of the preceding windows. */
    private const val ANOMALY_RATIO_NUMERATOR = 3
    private const val ANOMALY_RATIO_DENOMINATOR = 2

    fun aggregate(visits: List<Visit>, period: ReportPeriod, now: Instant, zone: ZoneId): ActivityReportData {
        val today = now.atZone(zone).toLocalDate()
        val inPeriod = visits.inPeriod(period, now, zone)
        val blocked = inPeriod.count { it.blocked }
        val negativeInPeriod = inPeriod.filter { it.category.isNegative }
        return ActivityReportData(
            visited = inPeriod.size - blocked,
            blocked = blocked,
            total = inPeriod.size,
            daily = dailyCounts(visits, today, zone),
            categories = categoryShares(negativeInPeriod),
            riskyHours = riskyHours(negativeInPeriod, zone),
            anomaly = anomaly(visits, period, today, zone),
        )
    }

    fun summarize(visits: List<Visit>, period: ReportPeriod, now: Instant, zone: ZoneId): HomeSummaryData {
        val inPeriod = visits.inPeriod(period, now, zone)
        val total = inPeriod.size
        val positive = inPeriod.count { it.category == ContentCategory.Aman }
        val negative = total - positive
        val percent = if (total == 0) {
            0
        } else {
            // Round half up, but never claim 100% (or 0%) when the other side is not empty.
            val rounded = (positive * 200 + total) / (2 * total)
            when {
                negative > 0 && rounded == 100 -> 99
                positive > 0 && rounded == 0 -> 1
                else -> rounded
            }
        }
        return HomeSummaryData(positivePercent = percent, positiveCount = positive, negativeCount = negative)
    }

    private fun List<Visit>.inPeriod(period: ReportPeriod, now: Instant, zone: ZoneId): List<Visit> {
        val start = period.periodStart(now, zone) ?: return this
        return filter { !it.createdAt.isBefore(start) }
    }

    private fun Visit.date(zone: ZoneId): LocalDate = createdAt.atZone(zone).toLocalDate()

    private fun dailyCounts(visits: List<Visit>, today: LocalDate, zone: ZoneId): List<DayCount> {
        val perDay = visits.filter { it.category.isNegative }.groupingBy { it.date(zone) }.eachCount()
        return (CHART_DAYS - 1 downTo 0).map { daysAgo ->
            val date = today.minusDays(daysAgo.toLong())
            DayCount(date = date, label = dayLabel(date.dayOfWeek), negativeCount = perDay[date] ?: 0)
        }
    }

    /** Largest-remainder rounding, so the percents always sum to exactly 100. */
    private fun categoryShares(negative: List<Visit>): List<CategoryShareData> {
        if (negative.isEmpty()) return emptyList()
        val total = negative.size
        // Most visits first; ties in enum order. This order survives the rounding below.
        val ordered = negative.groupingBy { it.category }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<ContentCategory, Int>> { it.value }.thenBy { it.key.ordinal })
        val percents = ordered.map { it.value * 100 / total }.toMutableList()
        var leftover = 100 - percents.sum()
        val byRemainder = ordered.indices.sortedWith(
            compareByDescending<Int> { ordered[it].value * 100 % total }.thenBy { it },
        )
        for (index in byRemainder) {
            if (leftover == 0) break
            percents[index]++
            leftover--
        }
        return ordered.mapIndexed { index, entry -> CategoryShareData(entry.key, percents[index]) }
    }

    private fun riskyHours(negative: List<Visit>, zone: ZoneId): List<RiskyHour> =
        negative.groupingBy { it.createdAt.atZone(zone).hour }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
            .take(RISKY_HOUR_COUNT)
            .map { RiskyHour(hour = it.key, negativeCount = it.value) }

    /**
     * Daily: today against the average day of the 7 days before. Monthly / All: the last 7 days
     * against the average week of the 3 weeks before. No baseline visits at all means there is
     * no history to compare with (e.g. a new install), so no anomaly.
     */
    private fun anomaly(visits: List<Visit>, period: ReportPeriod, today: LocalDate, zone: ZoneId): Anomaly? {
        val daily = period == ReportPeriod.Daily
        val windowDays = if (daily) 1 else 7
        val baselineWindows = if (daily) 7 else 3
        val currentStart = today.minusDays(windowDays - 1L)
        val baselineStart = currentStart.minusDays(windowDays.toLong() * baselineWindows)

        var current = 0
        var baselineNegative = 0
        var baselineVisits = 0
        for (visit in visits) {
            val date = visit.date(zone)
            if (date.isAfter(today) || date.isBefore(baselineStart)) continue
            if (date.isBefore(currentStart)) {
                baselineVisits++
                if (visit.category.isNegative) baselineNegative++
            } else if (visit.category.isNegative) {
                current++
            }
        }
        if (current < ANOMALY_MIN_COUNT || baselineVisits == 0) return null
        // current >= 1.5 × (baselineNegative / baselineWindows), in integers.
        if (current * baselineWindows * ANOMALY_RATIO_DENOMINATOR < baselineNegative * ANOMALY_RATIO_NUMERATOR) return null

        val average = baselineNegative.toDouble() / baselineWindows
        val ratio = if (baselineNegative > 0) current / average else Double.POSITIVE_INFINITY
        return Anomaly(
            currentCount = current,
            previousAverage = average,
            ratio = ratio,
            message = anomalyMessage(daily, current, ratio),
        )
    }

    private fun anomalyMessage(daily: Boolean, current: Int, ratio: Double): String {
        val window = if (daily) "hari ini" else "minggu ini"
        if (ratio.isInfinite()) {
            val before = if (daily) "minggu sebelumnya" else "3 minggu sebelumnya"
            return "Ada $current percobaan akses konten negatif $window, padahal $before tidak ada."
        }
        val baseline = if (daily) "rata-rata harian minggu sebelumnya" else "rata-rata 3 minggu sebelumnya"
        return "Percobaan akses konten negatif $window naik ${formatRatio(ratio)}× dibanding $baseline."
    }

    /** One decimal with an Indonesian comma, independent of the device locale: 2.25 → "2,3". */
    private fun formatRatio(ratio: Double): String {
        val tenths = Math.round(ratio * 10)
        return "${tenths / 10},${tenths % 10}"
    }

    private fun dayLabel(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "Sen"
        DayOfWeek.TUESDAY -> "Sel"
        DayOfWeek.WEDNESDAY -> "Rab"
        DayOfWeek.THURSDAY -> "Kam"
        DayOfWeek.FRIDAY -> "Jum"
        DayOfWeek.SATURDAY -> "Sab"
        DayOfWeek.SUNDAY -> "Min"
    }
}
