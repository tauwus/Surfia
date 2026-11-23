package com.ayomancing.surfia.data.demo

import com.ayomancing.surfia.data.model.AppUsage
import com.ayomancing.surfia.data.model.BlockRule
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.ParentAccount
import com.ayomancing.surfia.data.model.RuleSource
import com.ayomancing.surfia.data.model.Visit
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/**
 * Sample family for demo mode. Visits come from a seeded [Random], so every run (and every test)
 * sees the same data relative to `now`: mostly safe browsing, more negative content in the
 * evening and late at night, and a clear rise in the last 7 days for anomaly detection.
 */
object DemoSampleData {

    const val PARENT_UID = "demo-parent"
    const val BUDI_ID = "budi"
    const val SARI_ID = "sari"

    const val VISIT_DAYS = 45
    const val SPIKE_DAYS = 7
    private const val SEED = 20_260_312

    val parent = ParentAccount(
        uid = PARENT_UID,
        name = "Naruto Uzumaki",
        email = "naruto@gmail.com",
        phone = "0812 3456 7890",
    )

    fun children(): List<Child> = listOf(
        Child(BUDI_ID, "Budi", LocalDate.of(2020, 3, 12), Gender.Male, saviorActive = true),
        Child(SARI_ID, "Sari", LocalDate.of(2019, 7, 3), Gender.Female, saviorActive = false),
    )

    fun rules(now: Instant): List<BlockRule> = listOf(
        BlockRule("wikipedia.org", blocked = false, ContentCategory.Aman, RuleSource.Parent, now.minus(Duration.ofDays(30))),
        BlockRule("ruangguru.com", blocked = false, ContentCategory.Aman, RuleSource.Parent, now.minus(Duration.ofDays(28))),
        BlockRule("youtube.com", blocked = false, null, RuleSource.Parent, now.minus(Duration.ofDays(20))),
        BlockRule("situs-judi.example", blocked = true, ContentCategory.Judi, RuleSource.Parent, now.minus(Duration.ofDays(14))),
        BlockRule("slot-gacor.example", blocked = true, ContentCategory.Judi, RuleSource.Auto, now.minus(Duration.ofDays(9))),
        BlockRule("game-perang.example", blocked = false, ContentCategory.Kekerasan, RuleSource.Parent, now.minus(Duration.ofDays(3))),
        BlockRule("konten-dewasa.example", blocked = true, ContentCategory.Pornografi, RuleSource.Parent, now.minus(Duration.ofHours(20))),
    ).sortedByDescending { it.updatedAt }

    /** One pending, one blocked and one allowed incident; the decided ones match [rules]. */
    fun incidents(now: Instant): List<Incident> = listOf(
        Incident(
            id = "demo-incident-1",
            childId = BUDI_ID,
            childName = "Budi",
            url = "https://taruhan-bola.example/prediksi-malam-ini",
            domain = "taruhan-bola.example",
            category = ContentCategory.Judi,
            confidence = 0.91f,
            kind = ContentKind.Text,
            screenshotPath = null,
            sourceApp = null,
            createdAt = now.minus(Duration.ofMinutes(25)),
            decision = Decision.Pending,
        ),
        Incident(
            id = "demo-incident-2",
            childId = SARI_ID,
            childName = "Sari",
            url = "https://konten-dewasa.example/galeri",
            domain = "konten-dewasa.example",
            category = ContentCategory.Pornografi,
            confidence = 0.88f,
            kind = ContentKind.Image,
            screenshotPath = null,
            sourceApp = "com.android.chrome",
            createdAt = now.minus(Duration.ofHours(22)),
            decision = Decision.Blocked,
        ),
        Incident(
            id = "demo-incident-3",
            childId = BUDI_ID,
            childName = "Budi",
            url = "https://game-perang.example/trailer",
            domain = "game-perang.example",
            category = ContentCategory.Kekerasan,
            confidence = 0.63f,
            kind = ContentKind.Video,
            screenshotPath = null,
            sourceApp = null,
            createdAt = now.minus(Duration.ofDays(3)).minus(Duration.ofHours(2)),
            decision = Decision.Allowed,
        ),
    )

    private class Site(val domain: String, val path: String, val title: String, val sourceApp: String? = null)

    private val safeSites = listOf(
        Site("wikipedia.org", "/wiki/Tata_Surya", "Tata Surya - Wikipedia"),
        Site("wikipedia.org", "/wiki/Dinosaurus", "Dinosaurus - Wikipedia"),
        Site("ruangguru.com", "/belajar/matematika", "Belajar Matematika - Ruangguru"),
        Site("ruangguru.com", "/belajar/ipa", "Belajar IPA - Ruangguru"),
        Site("youtube.com", "/watch?v=lagu-anak", "Lagu Anak Indonesia - YouTube", "com.google.android.youtube"),
        Site("youtube.com", "/watch?v=dongeng", "Dongeng Sebelum Tidur - YouTube", "com.google.android.youtube"),
        Site("kompas.com", "/edu", "Kompas Edukasi"),
        Site("khanacademy.org", "/math", "Khan Academy - Matematika"),
        Site("google.com", "/search?q=gambar+kucing", "gambar kucing - Penelusuran Google", "com.android.chrome"),
        Site("zenius.net", "/belajar", "Zenius - Belajar Online"),
    )

    private val negativeSites = mapOf(
        ContentCategory.Judi to listOf(
            Site("situs-judi.example", "/daftar", "Daftar Sekarang - Bonus 100%"),
            Site("slot-gacor.example", "/main", "Slot Gacor Hari Ini"),
            Site("taruhan-bola.example", "/prediksi", "Prediksi Taruhan Bola", "com.android.chrome"),
        ),
        ContentCategory.Pornografi to listOf(
            Site("konten-dewasa.example", "/galeri", "Konten Dewasa"),
            Site("video-dewasa.example", "/terbaru", "Video Dewasa Terbaru", "com.android.chrome"),
        ),
        ContentCategory.Kekerasan to listOf(
            Site("video-sadis.example", "/klip", "Video Perkelahian Brutal"),
            Site("game-perang.example", "/trailer", "Trailer Game Perang", "com.google.android.youtube"),
        ),
    )

    /**
     * About 250 visits over the last [VISIT_DAYS] days, newest first. Deterministic for a given
     * [now] and [zone].
     */
    /** A week of app use for both children: a few minutes to an hour a day per app. */
    fun appUsage(now: Instant, zone: ZoneId = ZoneId.systemDefault()): List<AppUsage> {
        val today = now.atZone(zone).toLocalDate()
        val apps = listOf(
            "com.ss.android.ugc.trill" to "TikTok",
            "com.google.android.youtube" to "YouTube",
            "com.roblox.client" to "Roblox",
            "com.whatsapp" to "WhatsApp",
        )
        val random = Random(SEED)
        return buildList {
            for (child in listOf(BUDI_ID, SARI_ID)) {
                for (back in 0 until 7) {
                    val day = today.minusDays(back.toLong())
                    for ((pkg, name) in apps) {
                        val minutes = random.nextInt(0, 65)
                        if (minutes < 3) continue
                        add(
                            AppUsage(
                                childId = child,
                                day = day,
                                packageName = pkg,
                                appName = name,
                                seconds = minutes * 60L,
                                opens = 1 + minutes / 12,
                                lastUsedAt = day.atTime(19, minutes % 60).atZone(zone).toInstant().coerceAtMost(now),
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun Instant.coerceAtMost(max: Instant): Instant = if (isAfter(max)) max else this

    fun visits(now: Instant, zone: ZoneId = ZoneId.systemDefault()): List<Visit> {
        val random = Random(SEED)
        val today = now.atZone(zone).toLocalDate()
        val visits = mutableListOf<Visit>()
        for (daysAgo in 0 until VISIT_DAYS) {
            val inSpike = daysAgo < SPIKE_DAYS
            val count = if (inSpike) random.nextInt(7, 10) else random.nextInt(4, 7)
            val date = today.minusDays(daysAgo.toLong())
            repeat(count) {
                val hour = pickHour(random)
                var at = date.atTime(hour, random.nextInt(0, 60), random.nextInt(0, 60)).atZone(zone).toInstant()
                if (at.isAfter(now)) at = now.minus(Duration.ofMinutes(random.nextLong(2, 240)))
                val category = pickCategory(random, hour, inSpike)
                val site = if (category == ContentCategory.Aman) {
                    safeSites[random.nextInt(safeSites.size)]
                } else {
                    negativeSites.getValue(category).let { it[random.nextInt(it.size)] }
                }
                visits += Visit(
                    id = "",
                    childId = if (random.nextFloat() < 0.55f) BUDI_ID else SARI_ID,
                    url = "https://${site.domain}${site.path}",
                    domain = site.domain,
                    title = site.title,
                    category = category,
                    blocked = category.isNegative,
                    sourceApp = site.sourceApp,
                    createdAt = at,
                )
            }
        }
        return visits
            .sortedByDescending { it.createdAt }
            .mapIndexed { index, visit -> visit.copy(id = "demo-visit-${index + 1}") }
    }

    /** Daytime most of the time, then evening, then late night. */
    private fun pickHour(random: Random): Int {
        val roll = random.nextFloat()
        return when {
            roll < 0.60f -> random.nextInt(7, 18)
            roll < 0.85f -> random.nextInt(18, 22)
            else -> listOf(22, 23, 0, 1)[random.nextInt(4)]
        }
    }

    private fun pickCategory(random: Random, hour: Int, inSpike: Boolean): ContentCategory {
        val base = when (hour) {
            in 7..17 -> 0.05f
            in 18..21 -> 0.16f
            else -> 0.32f
        }
        val chance = if (inSpike) (base * 2.4f).coerceAtMost(0.8f) else base
        if (random.nextFloat() >= chance) return ContentCategory.Aman
        val roll = random.nextFloat()
        return when {
            roll < 0.40f -> ContentCategory.Judi
            roll < 0.75f -> ContentCategory.Pornografi
            else -> ContentCategory.Kekerasan
        }
    }
}
