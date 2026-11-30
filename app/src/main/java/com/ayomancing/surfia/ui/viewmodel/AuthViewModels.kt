package com.ayomancing.surfia.ui.viewmodel

import android.util.Patterns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ayomancing.surfia.data.AuthRepository
import com.ayomancing.surfia.ui.screens.onboarding.LoginForm
import com.ayomancing.surfia.ui.screens.onboarding.RegisterForm
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** One-off messages for the user (shown as a toast by the navigation host). */
abstract class MessageViewModel : ViewModel() {
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    protected fun say(message: String) {
        _messages.trySend(message)
    }
}

/**
 * Login form. The email and "ingat saya" survive rotation and process death through
 * [SavedStateHandle]; the password is deliberately kept in memory only.
 */
class LoginViewModel(
    private val auth: AuthRepository,
    private val saved: SavedStateHandle = SavedStateHandle(),
) : MessageViewModel() {
    private val _form = MutableStateFlow(
        LoginForm(email = saved[KEY_EMAIL] ?: "", rememberMe = saved[KEY_REMEMBER] ?: false),
    )
    val form: StateFlow<LoginForm> = _form.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun onFormChange(form: LoginForm) {
        _form.value = form
        saved[KEY_EMAIL] = form.email
        saved[KEY_REMEMBER] = form.rememberMe
    }

    /** Signs in; [onSuccess] gets whether the email is verified yet (if not, show Verifikasi Email). */
    fun login(onSuccess: (emailVerified: Boolean) -> Unit) {
        val f = _form.value
        val problem = when {
            !Patterns.EMAIL_ADDRESS.matcher(f.email.trim()).matches() -> "Masukkan alamat email yang valid."
            f.password.isEmpty() -> "Masukkan kata sandi."
            else -> null
        }
        if (problem != null) return say(problem)
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            auth.login(f.email.trim(), f.password)
                .onSuccess { onSuccess(auth.isEmailVerified()) }
                .onFailure { say(it.message ?: "Gagal masuk.") }
            _busy.value = false
        }
    }

    private companion object {
        const val KEY_EMAIL = "login.email"
        const val KEY_REMEMBER = "login.rememberMe"
    }
}

/** Register form. Name, email and the terms tick are saved like in [LoginViewModel]; passwords are not. */
class RegisterViewModel(
    private val auth: AuthRepository,
    private val saved: SavedStateHandle = SavedStateHandle(),
) : MessageViewModel() {
    private val _form = MutableStateFlow(
        RegisterForm(
            fullName = saved[KEY_NAME] ?: "",
            email = saved[KEY_EMAIL] ?: "",
            acceptedTerms = saved[KEY_TERMS] ?: false,
        ),
    )
    val form: StateFlow<RegisterForm> = _form.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun onFormChange(form: RegisterForm) {
        _form.value = form
        saved[KEY_NAME] = form.fullName
        saved[KEY_EMAIL] = form.email
        saved[KEY_TERMS] = form.acceptedTerms
    }

    fun register(onSuccess: () -> Unit) {
        val f = _form.value
        val problem = validate(f)
        if (problem != null) return say(problem)
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            auth.register(f.fullName.trim(), f.email.trim(), f.password)
                .onSuccess { onSuccess() }
                .onFailure { say(it.message ?: "Gagal mendaftar.") }
            _busy.value = false
        }
    }

    companion object {
        private const val KEY_NAME = "register.name"
        private const val KEY_EMAIL = "register.email"
        private const val KEY_TERMS = "register.terms"

        /** The first problem with [f], or null when it can be submitted. */
        fun validate(f: RegisterForm): String? = when {
            f.fullName.isBlank() -> "Isi nama lengkap."
            !Patterns.EMAIL_ADDRESS.matcher(f.email.trim()).matches() -> "Masukkan alamat email yang valid."
            f.password.length < 6 -> "Kata sandi minimal 6 karakter."
            f.password != f.confirmPassword -> "Konfirmasi kata sandi tidak sama."
            !f.acceptedTerms -> "Setujui Ketentuan Layanan & Kebijakan Privasi dulu."
            else -> null
        }
    }
}
