package com.ayomancing.surfia.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ayomancing.surfia.ui.screens.parent.AccessDecision
import com.ayomancing.surfia.ui.screens.parent.AccessRequest
import com.ayomancing.surfia.ui.screens.parent.ActivityItem
import com.ayomancing.surfia.ui.screens.parent.CategoryShare
import com.ayomancing.surfia.ui.screens.parent.CategorySeverity
import com.ayomancing.surfia.ui.screens.parent.ChildProfile
import com.ayomancing.surfia.ui.screens.parent.DailyCount
import com.ayomancing.surfia.ui.screens.parent.HomeSummary
import com.ayomancing.surfia.ui.screens.parent.NotificationMonth
import com.ayomancing.surfia.ui.screens.parent.ParentProfile
import com.ayomancing.surfia.ui.screens.parent.SiteRule

/** A visited site and the child who visited it. */
data class ChildActivity(val childId: String, val item: ActivityItem)

/** What [SurfiaRepository.reportFor] gives the Laporan Aktifitas screen. */
data class ActivityReport(
    val visited: Int,
    val blocked: Int,
    val daily: List<DailyCount>,
    val categories: List<CategoryShare>,
) {
    val total: Int get() = visited + blocked
}

/**
 * In-memory app data with sample content, until a backend and the child-device service exist.
 *
 * Everything is Compose snapshot state, so screens reading it update when it changes, and the
 * screens stay in sync: locking a site on Home, deciding a request in Notifikasi and toggling a
 * rule in Izin & Blokir all change the same [rules]. Lives as long as the app process
 * ([AppContainer]); nothing is saved to disk yet.
 */
class SurfiaRepository {

    var parent by mutableStateOf(
        ParentProfile(name = "Naruto Uzumaki", email = "naruto@gmail.com", phone = "0812 3456 7890", childCount = 2),
    )
        private set

    val children = mutableStateListOf(
        ChildProfile("budi", "Budi", "6 tahun", "Laki-laki", "12 Maret 2020", isProtected = true),
        ChildProfile("sari", "Sari", "7 tahun", "Perempuan", "3 Juli 2019", isProtected = true),
    )

    /** Savior (protection) on the child device, per child id. */
    private val saviorActive = mutableStateListOf<String>()

    val activities = mutableStateListOf(
        ChildActivity("budi", ActivityItem("a1", "www.wikipedia.org", "Senin, 12 Oktober 2026 10:27 WIB", isPositive = true, isBlocked = false)),
        ChildActivity("sari", ActivityItem("a2", "www.youtube.com", "Jumat, 9 Oktober 2026 20:30 WIB", isPositive = true, isBlocked = false)),
        ChildActivity("budi", ActivityItem("a3", "situs-judi.example", "Minggu, 27 September 2026 02:00 WIB", isPositive = false, isBlocked = false)),
        ChildActivity("sari", ActivityItem("a4", "konten-dewasa.example", "Rabu, 16 September 2026 22:22 WIB", isPositive = false, isBlocked = true)),
        ChildActivity("budi", ActivityItem("a5", "taruhan-bola.example", "Selasa, 25 Agustus 2026 16:45 WIB", isPositive = false, isBlocked = true)),
    )

    /** Latest access requests from the children (top of Notifikasi). */
    val requests = mutableStateListOf(
        AccessRequest("r1", "Budi", "10.24", "www.situs-judi.example", "Perjudian"),
    )

    /** Older, already decided requests, by month. */
    val history = listOf(
        NotificationMonth(
            "Oktober 2026",
            listOf(AccessRequest("r0", "Sari", "19.02", "www.game-online.example", "Game", AccessDecision.Allowed)),
        ),
    )

    val rules = mutableStateListOf(
        SiteRule("wikipedia.org", "wikipedia.org", "Edukasi", isBlocked = false),
        SiteRule("ruangguru.com", "ruangguru.com", "Edukasi", isBlocked = false),
        SiteRule("youtube.com", "youtube.com", "Video", isBlocked = false),
        SiteRule("konten-dewasa.example", "konten-dewasa.example", "Pornografi", isBlocked = true),
        SiteRule("taruhan-bola.example", "taruhan-bola.example", "Perjudian", isBlocked = true),
    )

    fun child(id: String): ChildProfile? = children.firstOrNull { it.id == id }

    fun request(id: String): AccessRequest? = requests.firstOrNull { it.id == id }

    fun isSaviorActive(childId: String): Boolean = childId in saviorActive

    fun toggleSavior(childId: String) {
        if (!saviorActive.remove(childId)) saviorActive.add(childId)
    }

    /** Activities of one child, or of all children when [childId] is null. */
    fun activitiesOf(childId: String?): List<ActivityItem> =
        activities.filter { childId == null || it.childId == childId }.map { it.item }

    fun summaryOf(items: List<ActivityItem>): HomeSummary {
        val positive = items.count { it.isPositive }
        val percent = if (items.isEmpty()) 0 else positive * 100 / items.size
        return HomeSummary(positivePercent = percent, positiveCount = positive, negativeCount = items.size - positive)
    }

    /** Locks or unlocks a site from Home; the rule list follows. */
    fun toggleActivityLock(activityId: String) {
        val index = activities.indexOfFirst { it.item.id == activityId }
        if (index < 0) return
        val entry = activities[index]
        val blocked = !entry.item.isBlocked
        setSiteBlocked(entry.item.domain, blocked, category = if (entry.item.isPositive) "Umum" else "Negatif")
    }

    /** The parent blocks or allows a child's request; the decision becomes a rule. */
    fun decide(requestId: String, decision: AccessDecision) {
        val index = requests.indexOfFirst { it.id == requestId }
        if (index < 0) return
        val request = requests[index]
        requests[index] = request.copy(decision = decision)
        setSiteBlocked(request.site, decision == AccessDecision.Blocked, request.category)
    }

    fun toggleRule(ruleId: String) {
        val rule = rules.firstOrNull { it.id == ruleId } ?: return
        setSiteBlocked(rule.domain, !rule.isBlocked, rule.category)
    }

    /** Sample report numbers; each child and period gets its own fixed set. */
    fun reportFor(childId: String, periodIndex: Int): ActivityReport {
        val seed = (childId.hashCode() and 0x7fff) + periodIndex * 7
        val days = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
        val daily = days.mapIndexed { i, d -> DailyCount(d, (seed + i * 5) % 9) }
        val blocked = daily.sumOf { it.count }
        return ActivityReport(
            visited = 60 + seed % 40,
            blocked = blocked,
            daily = daily,
            categories = listOf(
                CategoryShare("Pornografi", 70, CategorySeverity.High),
                CategoryShare("Kekerasan", 28, CategorySeverity.Medium),
                CategoryShare("Pendidikan", 2, CategorySeverity.Low),
            ),
        )
    }

    /** One place that changes whether a site is blocked: rules, Home rows. */
    private fun setSiteBlocked(rawDomain: String, blocked: Boolean, category: String) {
        val domain = normalize(rawDomain)
        val ruleIndex = rules.indexOfFirst { normalize(it.domain) == domain }
        if (ruleIndex >= 0) {
            rules[ruleIndex] = rules[ruleIndex].copy(isBlocked = blocked)
        } else {
            rules.add(SiteRule(domain, domain, category, isBlocked = blocked))
        }
        activities.indices.forEach { i ->
            val item = activities[i].item
            if (normalize(item.domain) == domain && item.isBlocked != blocked) {
                activities[i] = activities[i].copy(item = item.copy(isBlocked = blocked))
            }
        }
    }

    private fun normalize(domain: String) = domain.trim().lowercase().removePrefix("www.")
}

/** Holds the single [SurfiaRepository] for the app process. */
object AppContainer {
    val repository: SurfiaRepository by lazy { SurfiaRepository() }
}
