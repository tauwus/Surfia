package com.ayomancing.surfia.ui.viewmodel

import com.ayomancing.surfia.data.model.decisionTarget
import com.ayomancing.surfia.data.model.isAlwaysAllowedApp
import com.ayomancing.surfia.data.model.sourceLabel
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.SavedStateHandle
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

    private var latestIncidents: List<Incident> = emptyList()

    val state: StateFlow<State> = family.incidents().map { incidents ->
        latestIncidents = incidents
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
            val incident = latestIncidents.firstOrNull { it.id == incidentId }
            val appPkg = incident?.sourceApp?.takeIf {
                decision == Decision.Blocked && incident.decisionTarget() == null && !isAlwaysAllowedApp(it)
            }
            if (appPkg != null) {
                family.setAppBlocked(appPkg, incident.sourceLabel, blocked = true).onFailure {
                    say(it.message ?: "Gagal memblokir aplikasi.")
                    return@launch
                }
            }
            family.decide(incidentId, decision)
                .onSuccess { if (appPkg != null) say("${incident.sourceLabel} diblokir di HP anak.") }
                .onFailure { say(it.message ?: "Gagal menyimpan keputusan.") }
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

    /** Whether the app the incident came from is blocked already (no "Blokir aplikasi" then). */
    val appBlocked: StateFlow<Boolean> = combine(incidentFlow, family.rules()) { found, rules ->
        val pkg = found?.sourceApp
        pkg != null && rules.any { it.isApp && it.blocked && it.domain == pkg }
    }.stateIn(viewModelScope, WhileSubscribed, false)

    /** Blocks the incident's app on the children's phones and records the decision as Blocked. */
    fun blockApp(onDone: () -> Unit) {
        val found = incident.value ?: return
        val pkg = found.sourceApp?.takeIf { found.decisionTarget() == null } ?: return
        viewModelScope.launch {
            family.setAppBlocked(pkg, found.sourceLabel, blocked = true)
                .onSuccess {
                    family.decide(found.id, Decision.Blocked)
                        .onSuccess { onDone() }
                        .onFailure { say(it.message ?: "Gagal menyimpan keputusan.") }
                }
                .onFailure { say(it.message ?: "Gagal memblokir aplikasi.") }
        }
    }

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

/**
 * Izin & Blokir: whitelist + blacklist of the whole family. The search text and the chosen
 * filter tab are kept in [SavedStateHandle] (rotation, process death).
 */
class IzinBlokirViewModel(
    private val family: FamilyRepository,
    private val saved: SavedStateHandle = SavedStateHandle(),
) : MessageViewModel() {
    val query: StateFlow<String> = saved.getStateFlow(KEY_QUERY, "")
    val tabIndex: StateFlow<Int> = saved.getStateFlow(KEY_TAB, 0)

    fun onQueryChange(value: String) {
        saved[KEY_QUERY] = value
    }

    fun selectTab(index: Int) {
        saved[KEY_TAB] = index
    }

    val rules: StateFlow<List<SiteRule>> = family.rules()
        .map { rules -> rules.map { it.toSiteRule() } }
        .stateIn(viewModelScope, WhileSubscribed, emptyList())

    val children: StateFlow<List<Child>> = family.children().stateIn(viewModelScope, WhileSubscribed, emptyList())

    fun toggle(rule: SiteRule) {
        viewModelScope.launch {
            if (rule.isApp) {
                // App rules only block; "allowing" one removes it.
                family.setAppBlocked(rule.domain, rule.label, blocked = !rule.isBlocked)
                    .onSuccess { if (rule.isBlocked) say("${rule.label} tidak diblokir lagi.") }
                    .onFailure { say(it.message ?: "Gagal mengubah aturan.") }
                return@launch
            }
            val category = ContentCategory.entries.firstOrNull { it.label == rule.category }
            family.setRule(rule.domain, !rule.isBlocked, category, RuleSource.Parent, path = rule.path)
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

    private companion object {
        const val KEY_QUERY = "izinBlokir.query"
        const val KEY_TAB = "izinBlokir.tab"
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

    /** "Ubah kata sandi": emails the reset link to the account's own address. */
    fun sendPasswordReset() {
        val email = state.value.account?.email?.takeIf { it.isNotBlank() } ?: return say("Email akun tidak ditemukan.")
        viewModelScope.launch {
            auth.sendPasswordReset(email)
                .onSuccess { say("Tautan ubah kata sandi dikirim ke $email.") }
                .onFailure { say(it.message ?: "Gagal mengirim email.") }
        }
    }
}

/** Savior screen of one child's device. */
class SaviorViewModel(
    private val family: FamilyRepository,
    private val childId: String,
    private val auth: AuthRepository? = null,
) : MessageViewModel() {
    private val _busy = MutableStateFlow(false)

    /** Checking the parent's password before switching Savior off. */
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /**
     * Switching off needs the parent's password: the child uses this device, which is signed
     * in with the parent's account. Switching on needs nothing.
     */
    fun turnOff(password: String, onDone: () -> Unit) {
        val auth = auth ?: return setActive(false)
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            auth.confirmPassword(password)
                .onSuccess {
                    family.setSaviorActive(childId, false)
                        .onSuccess { onDone() }
                        .onFailure { say(it.message ?: "Gagal mengubah Savior.") }
                }
                .onFailure { say(it.message ?: "Kata sandi orang tua salah.") }
            _busy.value = false
        }
    }

    private val childFlow = family.children().map { list -> list.firstOrNull { it.id == childId } }

    val child: StateFlow<Child?> = childFlow.stateIn(viewModelScope, WhileSubscribed, null)

    fun setActive(active: Boolean) {
        viewModelScope.launch {
            family.setSaviorActive(childId, active).onFailure { say(it.message ?: "Gagal mengubah Savior.") }
        }
    }
}
