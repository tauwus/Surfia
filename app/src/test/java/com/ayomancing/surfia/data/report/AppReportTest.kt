package com.ayomancing.surfia.data.report

import com.ayomancing.surfia.data.model.AppUsage
import com.ayomancing.surfia.data.model.BlockRule
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.RuleKind
import com.ayomancing.surfia.data.model.RuleSource
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class AppReportTest {

    private val zone = ZoneOffset.UTC
    private val now = Instant.parse("2026-11-20T12:00:00Z")
    private val today = LocalDate.of(2026, 11, 20)

    private fun use(pkg: String, name: String, day: LocalDate, minutes: Long, opens: Int = 1, child: String = "budi") =
        AppUsage(child, day, pkg, name, minutes * 60, opens, day.atTime(10, 0).toInstant(zone))

    private fun appIncident(pkg: String, at: Instant, child: String = "budi", name: String? = "TikTok") = Incident(
        id = "i$at", childId = child, childName = "Budi", url = "", domain = pkg,
        category = ContentCategory.Pornografi, confidence = 0.9f, kind = ContentKind.Image,
        screenshotPath = null, sourceApp = pkg, createdAt = at, decision = Decision.Pending, sourceAppName = name,
    )

    private fun appRule(pkg: String, name: String) =
        BlockRule(pkg, true, null, RuleSource.Parent, now, kind = RuleKind.App, appName = name)

    @Test
    fun `adds up a child's days and sorts by time`() {
        val usage = listOf(
            use("tiktok", "TikTok", today, 30, opens = 2),
            use("tiktok", "TikTok", today.minusDays(1), 20, opens = 1),
            use("yt", "YouTube", today, 40),
            use("yt", "YouTube", today, 99, child = "sari"),
        )

        val rows = AppReport.aggregate(usage, emptyList(), emptyList(), "budi", ReportPeriod.All, now, zone)

        assertEquals(listOf("tiktok" to 3000L, "yt" to 2400L), rows.map { it.packageName to it.seconds })
        assertEquals(3, rows.first().opens)
    }

    @Test
    fun `daily keeps today only`() {
        val usage = listOf(use("tiktok", "TikTok", today, 30), use("yt", "YouTube", today.minusDays(1), 40))

        val rows = AppReport.aggregate(usage, emptyList(), emptyList(), "budi", ReportPeriod.Daily, now, zone)

        assertEquals(listOf("tiktok"), rows.map { it.packageName })
    }

    @Test
    fun `counts app detections in the period and ignores web pages`() {
        val incidents = listOf(
            appIncident("tiktok", now.minusSeconds(60)),
            appIncident("tiktok", now.minusSeconds(3 * 86_400L)),
            appIncident("tiktok", now.minusSeconds(60), child = "sari"),
            appIncident("com.android.chrome", now.minusSeconds(60)).copy(url = "https://contoh.com/a"),
        )

        val rows = AppReport.aggregate(emptyList(), incidents, emptyList(), "budi", ReportPeriod.Daily, now, zone)

        assertEquals(listOf("tiktok" to 1), rows.map { it.packageName to it.detections })
        assertEquals("TikTok", rows.single().appName)
    }

    @Test
    fun `a blocked app is listed even without use, and site rules are not apps`() {
        val rules = listOf(
            appRule("roblox", "Roblox"),
            BlockRule("judi.com", true, ContentCategory.Judi, RuleSource.Parent, now),
        )
        val usage = listOf(use("tiktok", "TikTok", today, 5))

        val rows = AppReport.aggregate(usage, emptyList(), rules, "budi", ReportPeriod.Daily, now, zone)

        assertEquals(listOf("tiktok" to false, "roblox" to true), rows.map { it.packageName to it.blocked })
        assertEquals("Roblox", rows.last().appName)
    }

    @Test
    fun `old incidents without a name get a known one`() {
        val incidents = listOf(appIncident("com.ss.android.ugc.trill", now.minusSeconds(60), name = null))

        val rows = AppReport.aggregate(emptyList(), incidents, emptyList(), "budi", ReportPeriod.All, now, zone)

        assertEquals("TikTok", rows.single().appName)
    }

    @Test
    fun `since is the period's first day`() {
        assertEquals(today, AppReport.since(ReportPeriod.Daily, now, zone))
        assertEquals(today.minusDays(29), AppReport.since(ReportPeriod.Monthly, now, zone))
        assertEquals(LocalDate.ofEpochDay(0), AppReport.since(ReportPeriod.All, now, zone))
    }
}
