package com.ayomancing.surfia.ui.viewmodel

import androidx.lifecycle.viewModelScope
import com.ayomancing.surfia.data.AuthRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Verifikasi Email: sends the link when the screen opens, lets the user resend it after a
 * cooldown, and finds out by itself when it was tapped. There is no "I've verified" button:
 * - the link opens the app (App Links, see MainActivity), which applies it and tells this
 *   ViewModel through [AuthRepository.emailVerifiedByLink];
 * - while the screen is shown ([startWatching] … [stopWatching]) it checks every few seconds,
 *   for a link opened on another device or in a browser.
 * [State.verified] turns true once it was; the navigation host then moves on.
 */
class EmailVerificationViewModel(
    private val auth: AuthRepository,
    private val pollIntervalMs: Long = POLL_INTERVAL_MS,
) : MessageViewModel() {

    data class State(
        val email: String = "",
        /** A verification email is being sent. */
        val sending: Boolean = false,
        val resendInSeconds: Int = 0,
        val verified: Boolean = false,
    )

    private val _state = MutableStateFlow(State(email = auth.account.value?.email.orEmpty()))
    val state: StateFlow<State> = _state.asStateFlow()

    private var countdown: Job? = null
    private var watching: Job? = null
    private var checking = false

    init {
        viewModelScope.launch {
            if (auth.isEmailVerified()) _state.update { it.copy(verified = true) } else send(announce = false)
        }
        // The link was opened in the app (MainActivity) while this screen is open.
        viewModelScope.launch {
            auth.emailVerifiedByLink.collect { check() }
        }
    }

    /** While the screen is visible: check now, then every few seconds. */
    fun startWatching() {
        if (watching?.isActive == true) return
        watching = viewModelScope.launch {
            while (isActive && !_state.value.verified) {
                check()
                delay(pollIntervalMs)
            }
        }
    }

    /** The screen went to the background: no need to keep asking the server. */
    fun stopWatching() {
        watching?.cancel()
        watching = null
    }

    fun resend() {
        if (_state.value.resendInSeconds == 0 && !_state.value.sending) viewModelScope.launch { send(announce = true) }
    }

    private suspend fun check() {
        if (checking || _state.value.verified) return
        checking = true
        try {
            if (auth.isEmailVerified()) _state.update { it.copy(verified = true) }
        } finally {
            checking = false
        }
    }

    private suspend fun send(announce: Boolean) {
        _state.update { it.copy(sending = true) }
        auth.sendEmailVerification()
            .onSuccess { email ->
                _state.update { it.copy(sending = false, email = email.ifBlank { it.email }) }
                startCountdown(RESEND_SECONDS)
                if (announce) say("Link verifikasi dikirim ulang ke $email.")
            }
            .onFailure { error ->
                _state.update { it.copy(sending = false) }
                say(error.message ?: "Link verifikasi tidak terkirim.")
                startCountdown(RETRY_AFTER_ERROR_SECONDS)
            }
    }

    private fun startCountdown(seconds: Int) {
        countdown?.cancel()
        countdown = viewModelScope.launch {
            for (left in seconds downTo 0) {
                _state.update { it.copy(resendInSeconds = left) }
                if (left > 0) delay(1_000)
            }
        }
    }

    private companion object {
        /** Firebase throttles verification emails; one per minute stays well inside it. */
        const val RESEND_SECONDS = 60
        const val RETRY_AFTER_ERROR_SECONDS = 30

        /** A user reload is a light call; every 4 s feels immediate without hammering it. */
        const val POLL_INTERVAL_MS = 4_000L
    }
}
