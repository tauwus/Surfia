package com.ayomancing.surfia.data.report

import com.ayomancing.surfia.data.model.knownAppName
import com.ayomancing.surfia.data.model.isAlwaysAllowedApp
import com.ayomancing.surfia.data.model.AppUsage
import com.ayomancing.surfia.data.model.BlockRule
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.decisionTarget
import com.ayomancing.surfia.data.model.sourceLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One app in the "Aplikasi" part of Laporan Aktifitas. */
data class AppReportRow(
    val packageName: String,
    val appName: String,
    /** Time in front during the period. */
    val seconds: Long,
    val opens: Int,
    /** Incidents from this app during the period (screenshots judged negative). */
    val detections: Int,
    /** The parent blocked this app (a family-wide rule). */
    val blocked: Boolean,
    /** False for Settings, the phone and emergency apps ([isAlwaysAllowedApp]): no Blokir. */
    val blockable: Boolean = true,
)

/**
 * The apps a child used in a [ReportPeriod]: time and opens from [AppUsage], detections from the
 * child's app incidents, and whether the parent blocked each app. Pure and deterministic.
 *
 * Apps come in order of time used, then detections, then name. A blocked app is listed even
 * without use in the period, so the parent can unblock it from here.
 */
object AppReport {

    /** First day [AppUsage] is needed from for [period]; null for all of it. */
    fun since(period: ReportPeriod, now: Instant, zone: ZoneId): LocalDate =
        period.periodStart(now, zone)?.atZone(zone)?.toLocalDate() ?: LocalDate.ofEpochDay(0)

    fun aggregate(
        usage: List<AppUsage>,
        incidents: List<Incident>,
        rules: List<BlockRule>,
        childId: String,
        period: ReportPeriod,
        now: Instant,
        zone: ZoneId,
    ): List<AppReportRow> {
        val start = period.periodStart(now, zone)
        val firstDay = start?.atZone(zone)?.toLocalDate()
        val used = usage.filter { it.childId == childId && (firstDay == null || !it.day.isBefore(firstDay)) }
        val appIncidents = incidents.filter {
            it.childId == childId && it.sourceApp != null && it.decisionTarget() == null &&
                (start == null || !it.createdAt.isBefore(start))
        }
        val blockedApps = rules.filter { it.isApp && it.blocked && (it.childId == null || it.childId == childId) }

        val names = HashMap<String, String>()
        // Later sources win: the rule's stored name, then incidents, then the newest usage.
        blockedApps.forEach { names[it.domain] = it.label }
        appIncidents.filter { !it.sourceAppName.isNullOrBlank() }.forEach { names[it.sourceApp!!] = it.sourceLabel }
        used.sortedBy { it.lastUsedAt }.forEach { names[it.packageName] = it.appName }

        val time = used.groupBy { it.packageName }
        val detections = appIncidents.groupingBy { it.sourceApp!! }.eachCount()
        val blocked = blockedApps.mapTo(HashSet()) { it.domain }
        val packages = time.keys + detections.keys + blocked

        return packages.map { pkg ->
            val rows = time[pkg].orEmpty()
            AppReportRow(
                packageName = pkg,
                appName = names[pkg] ?: knownAppName(pkg) ?: pkg,
                seconds = rows.sumOf { it.seconds },
                opens = rows.sumOf { it.opens },
                detections = detections[pkg] ?: 0,
                blocked = pkg in blocked,
                blockable = !isAlwaysAllowedApp(pkg),
            )
        }.sortedWith(
            compareByDescending<AppReportRow> { it.seconds }
                .thenByDescending { it.detections }
                .thenBy { it.appName.lowercase() },
        )
    }
}
