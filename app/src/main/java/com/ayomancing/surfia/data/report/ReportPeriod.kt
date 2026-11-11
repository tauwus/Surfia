package com.ayomancing.surfia.data.report

import java.time.Instant
import java.time.ZoneId

/**
 * The report tabs, in tab order: Semua (0), Harian (1), Bulanan (2).
 *
 * - [All]: every visit given.
 * - [Daily]: today, in the report's zone.
 * - [Monthly]: the last 30 calendar days, today included.
 */
enum class ReportPeriod {
    All,
    Daily,
    Monthly;

    /**
     * Start of this period's window (inclusive), or null for [All]. Totals, categories and risky
     * hours only count visits from here on.
     */
    fun periodStart(now: Instant, zone: ZoneId): Instant? {
        val today = now.atZone(zone).toLocalDate()
        return when (this) {
            All -> null
            Daily -> today.atStartOfDay(zone).toInstant()
            Monthly -> today.minusDays(MONTHLY_DAYS - 1L).atStartOfDay(zone).toInstant()
        }
    }

    /**
     * Earliest instant whose visits affect [ReportAggregator.aggregate] for this period: the
     * period itself plus the history the 7-day chart and the anomaly check look back on.
     * Query `FamilyRepository.visits(childId, since)` with this.
     */
    fun since(now: Instant, zone: ZoneId): Instant {
        val today = now.atZone(zone).toLocalDate()
        val lookbackDays = when (this) {
            All -> return Instant.EPOCH
            // Today plus the 7 days before it (anomaly baseline); covers the 7-day chart too.
            Daily -> DAILY_BASELINE_DAYS.toLong()
            // 30 days; covers the 4 weeks the weekly anomaly check needs.
            Monthly -> MONTHLY_DAYS - 1L
        }
        return today.minusDays(lookbackDays).atStartOfDay(zone).toInstant()
    }

    companion object {
        internal const val MONTHLY_DAYS = 30
        internal const val DAILY_BASELINE_DAYS = 7

        /** The period of a tab index (0 Semua, 1 Harian, 2 Bulanan); out of range → [All]. */
        fun fromIndex(index: Int): ReportPeriod = entries.getOrElse(index) { All }
    }
}
