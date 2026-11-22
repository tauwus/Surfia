package com.ayomancing.surfia.ui.viewmodel

import android.util.Patterns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.ayomancing.surfia.data.AuthRepository
import com.ayomancing.surfia.ui.screens.onboarding.ResetPasswordStep
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Lupa Kata Sandi: the user types the account's email and gets a link for a new password.
 * After sending, the screen says where it went and offers a resend after a cooldown. The email
 * and whether it was sent survive process death ([SavedStateHandle]).
 */
class ForgotPasswordViewModel(
    private val auth: AuthRepository,
    private val saved: SavedStateHandle = SavedStateHandle(),
    initialEmail: String = "",
    private val isValidEmail: (String) -> Boolean = { Patterns.EMAIL_ADDRESS.matcher(it).matches() },
) : MessageViewModel() {

    data class State(
        val email: String = "",
        val sending: Boolean = false,
        /** The address the last link went to, or null before the first send. */
        val sentTo: String? = null,
        val resendInSeconds: Int = 0,
    )

    private val _state = MutableStateFlow(
        State(email = saved[KEY_EMAIL] ?: initialEmail, sentTo = saved[KEY_SENT_TO]),
    )
    val state: StateFlow<State> = _state.asStateFlow()

    private var countdown: Job? = null

    init {
        // Keep the email prefilled from Login too, not only what is typed here.
        if (saved.get<String>(KEY_EMAIL) == null) saved[KEY_EMAIL] = _state.value.email
    }

    fun onEmailChange(email: String) {
        _state.update { it.copy(email = email) }
        saved[KEY_EMAIL] = email
    }

    fun send() {
        val current = _state.value
        if (current.sending || current.resendInSeconds > 0) return
        val email = current.email.trim()
        if (!isValidEmail(email)) return say("Masukkan alamat email yang valid.")
        viewModelScope.launch {
            _state.update { it.copy(sending = true) }
            auth.sendPasswordReset(email)
                .onSuccess {
                    _state.update { it.copy(sending = false, sentTo = email) }
                    saved[KEY_SENT_TO] = email
                    startCountdown()
                }
                .onFailure { error ->
                    _state.update { it.copy(sending = false) }
                    say(error.message ?: "Gagal mengirim email.")
                }
        }
    }

    /** "Ganti email": back to the form, e.g. after a typo. */
    fun editEmail() {
        countdown?.cancel()
        _state.update { it.copy(sentTo = null, resendInSeconds = 0) }
        saved[KEY_SENT_TO] = null
    }

    private fun startCountdown() {
        countdown?.cancel()
        countdown = viewModelScope.launch {
            for (left in RESEND_SECONDS downTo 0) {
                _state.update { it.copy(resendInSeconds = left) }
                if (left > 0) delay(1_000)
            }
        }
    }

    private companion object {
        const val KEY_EMAIL = "forgot.email"
        const val KEY_SENT_TO = "forgot.sentTo"
        const val RESEND_SECONDS = 60
    }
}

/**
 * Atur Ulang Kata Sandi, opened by the link in the reset email. Checks the link first (it may
 * be used or expired), then lets the user set a new password. Passwords are never saved.
 */
class ResetPasswordViewModel(
    private val auth: AuthRepository,
    private val oobCode: String,
) : MessageViewModel() {

    data class State(
        val step: ResetPasswordStep = ResetPasswordStep.Checking,
        val password: String = "",
        val confirmPassword: String = "",
        val saving: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            auth.verifyPasswordResetCode(oobCode)
                .onSuccess { email -> _state.update { it.copy(step = ResetPasswordStep.Form(email)) } }
                .onFailure { error ->
                    _state.update { it.copy(step = ResetPasswordStep.Invalid(error.message ?: "Link tidak valid.")) }
                }
        }
    }

    fun onPasswordChange(password: String) = _state.update { it.copy(password = password) }
    fun onConfirmChange(password: String) = _state.update { it.copy(confirmPassword = password) }

    fun save() {
        val current = _state.value
        val form = current.step as? ResetPasswordStep.Form ?: return
        if (current.saving) return
        val problem = when {
            current.password.length < MIN_PASSWORD -> "Kata sandi minimal $MIN_PASSWORD karakter."
            current.password != current.confirmPassword -> "Konfirmasi kata sandi tidak sama."
            else -> null
        }
        if (problem != null) return say(problem)
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            auth.confirmPasswordReset(oobCode, current.password)
                .onSuccess {
                    _state.update { State(step = ResetPasswordStep.Done(form.email)) }
                }
                .onFailure { error ->
                    _state.update { it.copy(saving = false) }
                    say(error.message ?: "Gagal menyimpan kata sandi.")
                }
        }
    }

    private companion object {
        const val MIN_PASSWORD = 6
    }
}
