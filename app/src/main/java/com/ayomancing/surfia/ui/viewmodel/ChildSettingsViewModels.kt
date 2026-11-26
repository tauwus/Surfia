package com.ayomancing.surfia.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.ayomancing.surfia.data.AuthRepository
import com.ayomancing.surfia.data.FamilyRepository
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.Visit
import com.ayomancing.surfia.ui.screens.child.RiwayatDay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/*
 * The child device's Pengaturan and Riwayat, opened from the gear on the Savior screen.
 */

private val WhileSubscribedChild = SharingStarted.WhileSubscribed(5_000)

/**
 * Pengaturan: the child's card, and "Keluar", which signs the parent's account out of this
 * phone. That ends the protection, so it needs the parent's password, like switching Savior off.
 */
class PengaturanViewModel(
    family: FamilyRepository,
    private val childId: String,
    private val auth: AuthRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
) : MessageViewModel() {

    data class State(val name: String = "", val age: String = "-")

    val state: StateFlow<State> = family.children()
        .map { list -> list.firstOrNull { it.id == childId }.toState() }
        .stateIn(viewModelScope, WhileSubscribedChild, State())

    private val _busy = MutableStateFlow(false)

    /** Checking the parent's password before signing out. */
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** Checks [password]; on success [onConfirmed] signs out (the navigation owns that). */
    fun confirmLogout(password: String, onConfirmed: () -> Unit) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            auth.confirmPassword(password)
                .onSuccess { onConfirmed() }
                .onFailure { say(it.message ?: "Kata sandi orang tua salah.") }
            _busy.value = false
        }
    }

    private fun Child?.toState(): State =
        if (this == null) State() else State(name = name, age = ageText(birthDate, LocalDate.now(clock)))
}

/**
 * Riwayat: every website visit of one child over the last [HISTORY_DAYS] days, newest first,
 * grouped per day and filtered by the search text. The search text is kept in
 * [SavedStateHandle] so it survives rotation and process death.
 */
class RiwayatViewModel(
    private val saved: SavedStateHandle,
    family: FamilyRepository,
    childId: String,
    private val clock: Clock = Clock.systemDefaultZone(),
) : MessageViewModel() {

    data class State(
        val query: String = "",
        val days: List<RiwayatDay> = emptyList(),
        /** Whether any visit is recorded at all (empty [days] then means "no match"). */
        val hasHistory: Boolean = false,
    )

    private val query = saved.getStateFlow(KEY_QUERY, "")

    private val visits = family.visits(
        childId,
        LocalDate.now(clock).minusDays(HISTORY_DAYS - 1L).atStartOfDay(clock.zone).toInstant(),
    )

    val state: StateFlow<State> = combine(visits, query) { list, text ->
        State(
            query = text,
            days = groupVisitsByDay(list.take(MAX_ROWS), text, clock.zone, LocalDate.now(clock)),
            hasHistory = list.isNotEmpty(),
        )
    }.stateIn(viewModelScope, WhileSubscribedChild, State(query = query.value))

    fun setQuery(text: String) {
        saved[KEY_QUERY] = text
    }

    private companion object {
        const val KEY_QUERY = "riwayat.query"
        const val HISTORY_DAYS = 30
        const val MAX_ROWS = 500
    }
}

/**
 * [visits] (newest first) matching [query] in their domain or address, one [RiwayatDay] per
 * calendar day in [zone]: "Hari ini · …", "Kemarin · …", then the plain long date.
 */
internal fun groupVisitsByDay(visits: List<Visit>, query: String, zone: ZoneId, today: LocalDate): List<RiwayatDay> {
    val needle = query.trim()
    return visits
        .filter { needle.isEmpty() || it.domain.contains(needle, ignoreCase = true) || it.url.contains(needle, ignoreCase = true) }
        .sortedByDescending { it.createdAt }
        .groupBy { it.createdAt.atZone(zone).toLocalDate() }
        .map { (date, dayVisits) ->
            val name = formatDay(date)
            RiwayatDay(
                key = date.toString(),
                title = when (date) {
                    today -> "Hari ini · $name"
                    today.minusDays(1) -> "Kemarin · $name"
                    else -> name
                },
                items = dayVisits.map { it.toActivityItem(zone, blockedNow = it.blocked) },
            )
        }
}
