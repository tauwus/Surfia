package com.ayomancing.surfia.ui.viewmodel

import androidx.lifecycle.viewModelScope
import com.ayomancing.surfia.data.AuthRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Verifikasi Email with Firebase's own verification link (free on the Spark plan): sends the
 * link when the screen opens, lets the user resend it after a cooldown, and checks whether it
 * was tapped. [State.verified] turns true once it was; the navigation host then moves on.
 */
class EmailVerificationViewModel(private val auth: AuthRepository) : MessageViewModel() {

    data class State(
        val email: String = "",
        val busy: Boolean = false,
        val resendInSeconds: Int = 0,
        val verified: Boolean = false,
    )

    private val _state = MutableStateFlow(State(email = auth.account.value?.email.orEmpty()))
    val state: StateFlow<State> = _state.asStateFlow()

    private var countdown: Job? = null

    init {
        viewModelScope.launch {
            if (auth.isEmailVerified()) _state.update { it.copy(verified = true) } else send(announce = false)
        }
    }

    /** "Saya sudah verifikasi": checks and says so when the link wasn't tapped yet. */
    fun check() = check(quiet = false)

    /** On return to the app: checks without a message. */
    fun checkQuietly() = check(quiet = true)

    fun resend() {
        if (_state.value.resendInSeconds == 0 && !_state.value.busy) viewModelScope.launch { send(announce = true) }
    }

    private fun check(quiet: Boolean) {
        if (_state.value.busy || _state.value.verified) return
        viewModelScope.launch {
            _state.update { it.copy(busy = !quiet) }
            val verified = auth.isEmailVerified()
            _state.update { it.copy(busy = false, verified = verified) }
            if (!verified && !quiet) {
                say("Email belum terverifikasi. Buka email dari Firebase lalu ketuk link-nya.")
            }
        }
    }

    private suspend fun send(announce: Boolean) {
        _state.update { it.copy(busy = true) }
        auth.sendEmailVerification()
            .onSuccess { email ->
                _state.update { it.copy(busy = false, email = email.ifBlank { it.email }) }
                startCountdown(RESEND_SECONDS)
                if (announce) say("Link verifikasi dikirim ulang ke $email.")
            }
            .onFailure { error ->
                _state.update { it.copy(busy = false) }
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
    }
}
