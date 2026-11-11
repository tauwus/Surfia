package com.ayomancing.surfia.data.report

import com.ayomancing.surfia.data.model.ContentCategory
import java.time.LocalDate

/*
 * Results of Fungsi 3 (activity history analysis). Pure data; the ViewModels map these to the
 * screens' display models (DailyCount, CategoryShare, HomeSummary).
 */

/** Everything the Laporan Aktifitas screen shows for one period. */
data class ActivityReportData(
    /** Visits in the period that were allowed (not blocked). */
    val visited: Int,
    /** Visits in the period that were blocked. */
    val blocked: Int,
    /** All visits in the period. */
    val total: Int,
    /** The 7 days ending today (oldest first), whatever the period. */
    val daily: List<DayCount>,
    /** Negative categories in the period, largest first; percents sum to 100. Empty when none. */
    val categories: List<CategoryShareData>,
    /** Up to 3 hours of the day with the most negative visits in the period, busiest first. */
    val riskyHours: List<RiskyHour>,
    /** Set when negative attempts jumped compared with the preceding weeks; null otherwise. */
    val anomaly: Anomaly?,
)

/** Negative visits on one day; [label] is the short Indonesian day name ("Sen".."Min"). */
data class DayCount(val date: LocalDate, val label: String, val negativeCount: Int)

/** A negative category's share (0..100) of the period's negative visits. */
data class CategoryShareData(val category: ContentCategory, val percent: Int)

/** An hour of the day (0..23, in the report's zone) and the negative visits in it. */
data class RiskyHour(val hour: Int, val negativeCount: Int)

/**
 * Negative attempts in the current window ([currentCount]) against the average of the same-sized
 * windows before it ([previousAverage]). [ratio] is `currentCount / previousAverage`, or
 * [Double.POSITIVE_INFINITY] when there were visits before but none of them negative.
 * [message] is a ready Indonesian sentence for the screen.
 */
data class Anomaly(
    val currentCount: Int,
    val previousAverage: Double,
    val ratio: Double,
    val message: String,
)

/** Numbers of the Home "Ringkasan" card; positive = Aman visits, negative = the rest. */
data class HomeSummaryData(
    val positivePercent: Int,
    val positiveCount: Int,
    val negativeCount: Int,
)
