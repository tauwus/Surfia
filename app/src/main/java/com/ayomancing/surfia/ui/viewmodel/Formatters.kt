package com.ayomancing.surfia.ui.viewmodel

import com.ayomancing.surfia.ui.screens.parent.AppItem
import com.ayomancing.surfia.data.report.AppReportRow
import com.ayomancing.surfia.data.model.sourceLabel
import com.ayomancing.surfia.data.model.protectionStatus
import com.ayomancing.surfia.data.model.BlockRule
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.Visit
import com.ayomancing.surfia.ui.screens.parent.AccessDecision
import com.ayomancing.surfia.ui.screens.parent.AccessRequest
import com.ayomancing.surfia.ui.screens.parent.ActivityItem
import com.ayomancing.surfia.ui.screens.parent.ChildProfile
import com.ayomancing.surfia.ui.screens.parent.SiteRule
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/* Converts domain models into the screens' display models, in Indonesian. */

private val Indonesian: Locale = Locale.forLanguageTag("id-ID")
private val LongDate = DateTimeFormatter.ofPattern("d MMMM yyyy", Indonesian)
private val DayDate = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Indonesian)
private val DayDateTime = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy HH:mm", Indonesian)
private val TimeOnly = DateTimeFormatter.ofPattern("HH.mm", Indonesian)
private val ShortDateTime = DateTimeFormatter.ofPattern("d MMM, HH.mm", Indonesian)
private val MonthYear = DateTimeFormatter.ofPattern("MMMM yyyy", Indonesian)

/** "Minggu, 8 November 2026". */
fun formatDay(date: LocalDate): String = DayDate.format(date)

/** "12 Maret 2020". */
fun formatLongDate(date: LocalDate): String = LongDate.format(date)

/** "Oktober 2026", for month headings. */
fun formatMonth(instant: Instant, zone: ZoneId): String = MonthYear.format(instant.atZone(zone))

/** "Senin, 12 Oktober 2026 10:27 WIB" (zone abbreviation for Indonesian zones, else none). */
fun formatVisitTime(instant: Instant, zone: ZoneId): String {
    val suffix = when (zone.id) {
        "Asia/Jakarta", "Asia/Pontianak" -> " WIB"
        "Asia/Makassar" -> " WITA"
        "Asia/Jayapura" -> " WIT"
        else -> ""
    }
    return DayDateTime.format(instant.atZone(zone)) + suffix
}

/** "10.24" today, "7 Nov, 10.24" otherwise. */
fun formatRequestTime(instant: Instant, zone: ZoneId, today: LocalDate): String {
    val time = instant.atZone(zone)
    return if (time.toLocalDate() == today) TimeOnly.format(time) else ShortDateTime.format(time)
}

/** "6 tahun", or "8 bulan" under one year, or "-" without a birth date. */
fun ageText(birthDate: LocalDate?, today: LocalDate): String {
    if (birthDate == null) return "-"
    val age = Period.between(birthDate, today)
    return if (age.years >= 1) "${age.years} tahun" else "${age.months.coerceAtLeast(0)} bulan"
}

fun Child.toProfile(today: LocalDate, now: Instant = Instant.now()): ChildProfile = ChildProfile(
    id = id,
    name = name,
    ageText = ageText(birthDate, today),
    gender = gender.label,
    birthDate = birthDate?.let(::formatLongDate) ?: "-",
    isProtected = saviorActive,
    protection = protectionStatus(now),
)

fun Decision.toAccessDecision(): AccessDecision = when (this) {
    Decision.Pending -> AccessDecision.Pending
    Decision.Blocked -> AccessDecision.Blocked
    Decision.Allowed -> AccessDecision.Allowed
}

fun Incident.toAccessRequest(zone: ZoneId, today: LocalDate): AccessRequest = AccessRequest(
    id = id,
    childName = childName,
    time = formatRequestTime(createdAt, zone, today),
    site = sourceLabel,
    category = category.label,
    decision = decision.toAccessDecision(),
)

fun BlockRule.toSiteRule(childName: String? = null): SiteRule = SiteRule(
    id = key,
    domain = domain,
    category = category?.label ?: "Lainnya",
    isBlocked = blocked,
    path = path,
    appName = if (isApp) label else null,
    childId = childId,
    childName = childName,
)

/** A visit row on Home; [blockedNow] reflects the current rules, so the lock icon follows them. */
fun Visit.toActivityItem(zone: ZoneId, blockedNow: Boolean, childName: String? = null): ActivityItem = ActivityItem(
    id = id,
    domain = domain.ifBlank { url },
    time = formatVisitTime(createdAt, zone),
    isPositive = !category.isNegative,
    isBlocked = blockedNow,
    childName = childName,
)

/** "< 1 menit", "45 menit", "1 jam 5 menit", "2 jam". */
fun formatUsageTime(seconds: Long): String {
    val minutes = seconds / 60
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        minutes < 1 -> "< 1 menit"
        hours == 0L -> "$minutes menit"
        rest == 0L -> "$hours jam"
        else -> "$hours jam $rest menit"
    }
}

/** An app row of Laporan: "1 jam 5 menit · dibuka 3x". */
fun AppReportRow.toAppItem(): AppItem = AppItem(
    packageName = packageName,
    name = appName,
    usage = when {
        // Listed for its detections or its rule only: no time logged yet in this period.
        seconds == 0L && opens == 0 -> "Belum ada waktu pakai tercatat"
        opens > 0 -> "${formatUsageTime(seconds)} · dibuka ${opens}x"
        else -> formatUsageTime(seconds)
    },
    detections = detections,
    blocked = blocked,
    blockable = blockable,
)
