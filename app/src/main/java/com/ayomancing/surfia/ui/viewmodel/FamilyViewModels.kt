package com.ayomancing.surfia.ui.viewmodel

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.viewModelScope
import com.ayomancing.surfia.data.AuthRepository
import com.ayomancing.surfia.data.FamilyRepository
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.ParentAccount
import com.ayomancing.surfia.data.model.RuleSource
import com.ayomancing.surfia.data.model.normalizeDomain
import com.ayomancing.surfia.ui.screens.parent.AccessRequest
import com.ayomancing.surfia.ui.screens.parent.NotificationMonth
import com.ayomancing.surfia.ui.screens.parent.SiteRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Duration
import java.time.LocalDate

private val WhileSubscribed = SharingStarted.WhileSubscribed(5_000)

/** Children of the family: Pilih Anak, Data Anak, and the add/edit child dialog. */
class ChildrenViewModel(
    private val family: FamilyRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
) : MessageViewModel() {
    val children: StateFlow<List<Child>> = family.children().stateIn(viewModelScope, WhileSubscribed, emptyList())

    fun today(): LocalDate = LocalDate.now(clock)

    fun save(existing: Child?, name: String, birthDate: LocalDate?, gender: Gender, onDone: () -> Unit) {
        if (name.isBlank()) return say("Isi nama anak.")
        if (birthDate != null && birthDate.isAfter(today())) return say("Tanggal lahir tidak boleh di masa depan.")
        viewModelScope.launch {
            val result = if (existing == null) {
                family.addChild(name.trim(), birthDate, gender).map { }
            } else {
                family.updateChild(existing.copy(name = name.trim(), birthDate = birthDate, gender = gender))
            }
            result.onSuccess { onDone() }.onFailure { say(it.message ?: "Gagal menyimpan data anak.") }
        }
    }
}

/** Notifikasi: the last 7 days on top, older incidents by month below. */
class NotifikasiViewModel(
    private val family: FamilyRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
) : MessageViewModel() {

    data class State(val requests: List<AccessRequest> = emptyList(), val history: List<NotificationMonth> = emptyList())

    val state: StateFlow<State> = family.incidents().map { incidents ->
        val zone = clock.zone
        val now = clock.instant()
        val today = LocalDate.now(clock)
        val (recent, older) = incidents.partition { Duration.between(it.createdAt, now) <= Duration.ofDays(7) }
        State(
            requests = recent.map { it.toAccessRequest(zone, today) },
            history = older.groupBy { formatMonth(it.createdAt, zone) }
                .map { (month, items) -> NotificationMonth(month, items.map { it.toAccessRequest(zone, today) }) },
        )
    }.stateIn(viewModelScope, WhileSubscribed, State())

    fun decide(incidentId: String, decision: Decision) {
        viewModelScope.launch {
            family.decide(incidentId, decision).onFailure { say(it.message ?: "Gagal menyimpan keputusan.") }
        }
    }
}

/** Lakukan Tindakan for one incident, with its evidence screenshot when there is one. */
@OptIn(ExperimentalCoroutinesApi::class)
class LakukanTindakanViewModel(
    private val family: FamilyRepository,
    incidentId: String,
) : MessageViewModel() {
    private val incidentFlow = family.incident(incidentId)

    val incident: StateFlow<Incident?> = incidentFlow.stateIn(viewModelScope, WhileSubscribed, null)

    /** The screenshot, downloaded once; null while loading or when there is none. */
    val evidence: StateFlow<ImageBitmap?> = incidentFlow
        .filterNotNull()
        .map { if (it.screenshotPath != null) it.id else null }
        .mapLatest { id -> id?.let { loadImage(it) } }
        .stateIn(viewModelScope, WhileSubscribed, null)

    fun decide(decision: Decision, onDone: () -> Unit) {
        val id = incident.value?.id ?: return
        viewModelScope.launch {
            family.decide(id, decision)
                .onSuccess { onDone() }
                .onFailure { say(it.message ?: "Gagal menyimpan keputusan.") }
        }
    }

    private suspend fun loadImage(incidentId: String): ImageBitmap? {
        val bytes = family.screenshot(incidentId) ?: return null
        return withContext(Dispatchers.Default) {
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }
}

/** Izin & Blokir: whitelist + blacklist of the whole family. */
class IzinBlokirViewModel(private val family: FamilyRepository) : MessageViewModel() {
    val rules: StateFlow<List<SiteRule>> = family.rules()
        .map { rules -> rules.map { it.toSiteRule() } }
        .stateIn(viewModelScope, WhileSubscribed, emptyList())

    val children: StateFlow<List<Child>> = family.children().stateIn(viewModelScope, WhileSubscribed, emptyList())

    fun toggle(rule: SiteRule) {
        viewModelScope.launch {
            val category = ContentCategory.entries.firstOrNull { it.label == rule.category }
            family.setRule(rule.domain, !rule.isBlocked, category, RuleSource.Parent)
                .onFailure { say(it.message ?: "Gagal mengubah aturan.") }
        }
    }

    fun add(input: String, blocked: Boolean, onDone: () -> Unit) {
        val domain = normalizeDomain(input)
        if (domain.isEmpty() || '.' !in domain) return say("Masukkan alamat website, misalnya contoh.com.")
        viewModelScope.launch {
            family.setRule(domain, blocked, null, RuleSource.Parent)
                .onSuccess { onDone() }
                .onFailure { say(it.message ?: "Gagal menambah website.") }
        }
    }
}

/** Profil: the parent account and the number of children. */
class ProfilViewModel(
    private val auth: AuthRepository,
    family: FamilyRepository,
) : MessageViewModel() {
    data class State(val account: ParentAccount? = null, val childCount: Int = 0)

    val state: StateFlow<State> = combine(auth.account, family.children()) { account, children ->
        State(account, children.size)
    }.stateIn(viewModelScope, WhileSubscribed, State())

    fun save(name: String, phone: String, onDone: () -> Unit) {
        if (name.isBlank()) return say("Isi nama Anda.")
        viewModelScope.launch {
            auth.updateProfile(name.trim(), phone.trim())
                .onSuccess { onDone() }
                .onFailure { say(it.message ?: "Gagal menyimpan profil.") }
        }
    }

    fun logout() = auth.logout()
}

/** Savior screen of one child's device. */
class SaviorViewModel(
    private val family: FamilyRepository,
    private val childId: String,
) : MessageViewModel() {
    private val childFlow = family.children().map { list -> list.firstOrNull { it.id == childId } }

    val child: StateFlow<Child?> = childFlow.stateIn(viewModelScope, WhileSubscribed, null)

    fun setActive(active: Boolean) {
        viewModelScope.launch {
            family.setSaviorActive(childId, active).onFailure { say(it.message ?: "Gagal mengubah Savior.") }
        }
    }
}
