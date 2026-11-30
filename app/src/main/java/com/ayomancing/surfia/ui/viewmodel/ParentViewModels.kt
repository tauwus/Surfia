package com.ayomancing.surfia.ui.viewmodel

import com.ayomancing.surfia.ui.screens.parent.AppItem
import com.ayomancing.surfia.data.report.AppReport
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.ayomancing.surfia.data.AuthRepository
import com.ayomancing.surfia.data.FamilyRepository
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.RuleSource
import com.ayomancing.surfia.data.model.Visit
import com.ayomancing.surfia.data.model.normalizeDomain
import com.ayomancing.surfia.data.report.ReportAggregator
import com.ayomancing.surfia.data.report.ReportPeriod
import com.ayomancing.surfia.ui.screens.parent.ActivityItem
import com.ayomancing.surfia.ui.screens.parent.CategorySeverity
import com.ayomancing.surfia.ui.screens.parent.CategoryShare
import com.ayomancing.surfia.ui.screens.parent.DailyCount
import com.ayomancing.surfia.ui.screens.parent.HomeSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

private val WhileSubscribed = SharingStarted.WhileSubscribed(5_000)

/**
 * Home: greeting, the child filter, the summary card and the list of visited sites.
 *
 * What the parent chose (child, period, the site whose lock is being confirmed) is kept in
 * [SavedStateHandle], so it survives rotation and the app being killed in the background.
 * Everything else is derived from the family data and follows it live.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val saved: SavedStateHandle,
    auth: AuthRepository,
    private val family: FamilyRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
) : MessageViewModel() {

    data class State(
        val parentName: String = "",
        val dateText: String = "",
        val children: List<String> = emptyList(),
        /** Name of the child the screen is filtered to; null = all children. */
        val selectedChild: String? = null,
        val periodIndex: Int = 0,
        val summary: HomeSummary = HomeSummary(positivePercent = 0, positiveCount = 0, negativeCount = 0),
        val activities: List<ActivityItem> = emptyList(),
        /** The row whose lock change waits for the parent's confirmation; null = no dialog. */
        val lockConfirmation: ActivityItem? = null,
    )

    private val selectedChildId = saved.getStateFlow<String?>(KEY_CHILD, null)
    private val periodIndex = saved.getStateFlow(KEY_PERIOD, 0)
    private val confirmingId = saved.getStateFlow<String?>(KEY_CONFIRMING, null)

    private val children: StateFlow<List<Child>> = family.children().stateIn(viewModelScope, WhileSubscribed, emptyList())

    /** What the parent picked, as one value. */
    private data class Choice(val childId: String?, val periodIndex: Int, val confirmingId: String?)

    private val choice = combine(selectedChildId, periodIndex, confirmingId, ::Choice)

    private val visits = combine(selectedChildId, periodIndex) { childId, index -> childId to ReportPeriod.fromIndex(index) }
        .flatMapLatest { (childId, period) -> family.visits(childId, period.since(clock.instant(), clock.zone)) }

    /** The visit behind each row, so a lock tap knows the site's category. */
    private var rowVisits: Map<String, Visit> = emptyMap()

    val state: StateFlow<State> = combine(auth.account, children, visits, family.rules(), choice) { account, kids, visitList, rules, picked ->
        val zone = clock.zone
        val period = ReportPeriod.fromIndex(picked.periodIndex)
        val summary = ReportAggregator.summarize(visitList, period, clock.instant(), zone)
        // Only whole-site rules lock a row: a row stands for a site, not one of its pages.
        val wholeSiteRules = rules.filter { !it.isApp && it.blocked && it.path.isEmpty() }
        val childNames = kids.associate { it.id to it.name }

        // One row per site (or per child + site when "Semua anak" is selected): its latest visit.
        val latest = visitList.distinctBy { visit ->
            val domain = normalizeDomain(visit.domain.ifBlank { visit.url })
            if (picked.childId == null) visit.childId to domain else domain
        }.take(MAX_ROWS)
        rowVisits = latest.associateBy { it.id }
        val rows = latest.map { visit ->
            val domain = normalizeDomain(visit.domain.ifBlank { visit.url })
            val isBlocked = wholeSiteRules.any { rule ->
                rule.domain == domain && (rule.childId == null || rule.childId == visit.childId)
            }
            val badgeName = if (picked.childId == null) childNames[visit.childId] else null
            visit.toActivityItem(zone, blockedNow = isBlocked, childName = badgeName)
        }
        State(
            parentName = account?.name.orEmpty().trim().substringBefore(' '),
            dateText = formatDay(LocalDate.now(clock)),
            children = kids.map { it.name },
            selectedChild = kids.firstOrNull { it.id == picked.childId }?.name,
            periodIndex = picked.periodIndex,
            summary = HomeSummary(summary.positivePercent, summary.positiveCount, summary.negativeCount),
            activities = rows,
            lockConfirmation = rows.firstOrNull { it.id == picked.confirmingId },
        )
    }.stateIn(viewModelScope, WhileSubscribed, State(dateText = formatDay(LocalDate.now(clock))))

    /** [name] null = all children. */
    fun selectChild(name: String?) {
        saved[KEY_CHILD] = children.value.firstOrNull { it.name == name }?.id
    }

    fun selectPeriod(index: Int) {
        saved[KEY_PERIOD] = index
    }

    fun askLock(item: ActivityItem) {
        saved[KEY_CONFIRMING] = item.id
    }

    fun dismissLock() {
        saved[KEY_CONFIRMING] = null
    }

    /** Blocks the site of [item], or allows it again; applies only to that child. */
    fun confirmLock(item: ActivityItem) {
        dismissLock()
        val visit = rowVisits[item.id]
        val category = visit?.category?.takeIf { it.isNegative }
        val childId = visit?.childId?.takeIf { it.isNotBlank() } ?: selectedChildId.value
        viewModelScope.launch {
            family.setRule(item.domain, blocked = !item.isBlocked, category = category, source = RuleSource.Parent, childId = childId)
                .onFailure { say(it.message ?: "Gagal mengubah aturan.") }
        }
    }

    private companion object {
        const val KEY_CHILD = "home.childId"
        const val KEY_PERIOD = "home.period"
        const val KEY_CONFIRMING = "home.confirming"
        const val MAX_ROWS = 50
    }
}

/** Laporan Aktifitas of one child: the numbers of the chosen period (Fungsi 3). */
@OptIn(ExperimentalCoroutinesApi::class)
class LaporanViewModel(
    private val saved: SavedStateHandle,
    private val family: FamilyRepository,
    private val childId: String,
    private val clock: Clock = Clock.systemDefaultZone(),
) : MessageViewModel() {

    data class State(
        val periodIndex: Int = 0,
        val visited: Int = 0,
        val blocked: Int = 0,
        val total: Int = 0,
        val daily: List<DailyCount> = emptyList(),
        val categories: List<CategoryShare> = emptyList(),
        val apps: List<AppItem> = emptyList(),
    )

    private val periodIndex = saved.getStateFlow(KEY_PERIOD, 0)

    val state: StateFlow<State> = periodIndex.flatMapLatest { index ->
        val period = ReportPeriod.fromIndex(index)
        combine(
            family.visits(childId, period.since(clock.instant(), clock.zone)),
            family.appUsage(childId, AppReport.since(period, clock.instant(), clock.zone)),
            family.incidents(),
            family.rules(),
        ) { visits, usage, incidents, rules ->
            val report = ReportAggregator.aggregate(visits, period, clock.instant(), clock.zone)
            val apps = AppReport.aggregate(usage, incidents, rules, childId, period, clock.instant(), clock.zone)
            State(
                apps = apps.map { it.toAppItem() },
                periodIndex = index,
                visited = report.visited,
                blocked = report.blocked,
                total = report.total,
                daily = report.daily.map { DailyCount(it.label, it.negativeCount) },
                // Largest share first: the top one is shown as the most serious.
                categories = report.categories.mapIndexed { rank, share ->
                    val severity = when (rank) {
                        0 -> CategorySeverity.High
                        1 -> CategorySeverity.Medium
                        else -> CategorySeverity.Low
                    }
                    CategoryShare(share.category.label, share.percent, severity)
                },
            )
        }
    }.stateIn(viewModelScope, WhileSubscribed, State(periodIndex = periodIndex.value))

    fun selectPeriod(index: Int) {
        saved[KEY_PERIOD] = index
    }

    /** Blocks or unblocks [app] on this child's phone only. */
    fun setAppBlocked(app: AppItem, blocked: Boolean) {
        viewModelScope.launch {
            family.setAppBlocked(app.packageName, app.name, blocked, childId = childId)
                .onSuccess { say(if (blocked) "${app.name} diblokir di HP anak." else "${app.name} tidak diblokir lagi.") }
                .onFailure { say(it.message ?: "Gagal mengubah blokir aplikasi.") }
        }
    }

    private companion object {
        const val KEY_PERIOD = "laporan.period"
    }
}
