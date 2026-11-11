package com.ayomancing.surfia.data.demo

import com.ayomancing.surfia.data.AuthRepository
import com.ayomancing.surfia.data.firebase.AuthMessages
import com.ayomancing.surfia.data.model.ParentAccount
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Offline sign-in for demo mode: any well-formed email with a password of at least 6 characters
 * signs in as the sample parent (Naruto Uzumaki). Starts signed out.
 *
 * Email verification: a newly registered account starts unverified. No email is sent; asking
 * for the link marks the address verified, as if the user had tapped it. The sample account
 * that [login] returns is already verified.
 */
class DemoAuthRepository(
    initial: ParentAccount? = null,
) : AuthRepository {

    private val _account = MutableStateFlow(initial)
    private var emailVerified = initial != null
    override val account: StateFlow<ParentAccount?> = _account.asStateFlow()

    override suspend fun register(name: String, email: String, password: String): Result<ParentAccount> {
        if (name.isBlank()) return failure(AuthMessages.MISSING_NAME)
        validate(email, password, shortPassword = AuthMessages.WEAK_PASSWORD)?.let { return failure(it) }
        delay(LATENCY_MS)
        val account = ParentAccount(uid = DemoSampleData.PARENT_UID, name = name.trim(), email = email.trim(), phone = "")
        emailVerified = false
        _account.value = account
        return Result.success(account)
    }

    override suspend fun login(email: String, password: String): Result<ParentAccount> {
        validate(email, password, shortPassword = AuthMessages.WRONG_CREDENTIALS)?.let { return failure(it) }
        delay(LATENCY_MS)
        val account = DemoSampleData.parent
        emailVerified = true
        _account.value = account
        return Result.success(account)
    }

    override suspend fun sendPasswordReset(email: String): Result<Unit> {
        if (!isEmail(email)) return failure(AuthMessages.INVALID_EMAIL)
        delay(LATENCY_MS)
        return Result.success(Unit)
    }

    override suspend fun updateProfile(name: String, phone: String): Result<Unit> {
        val current = _account.value ?: return failure(AuthMessages.NOT_SIGNED_IN)
        if (name.isBlank()) return failure(AuthMessages.MISSING_NAME)
        _account.value = current.copy(name = name.trim(), phone = phone.trim())
        return Result.success(Unit)
    }

    override fun logout() {
        _account.value = null
    }

    override suspend fun isEmailVerified(): Boolean = _account.value != null && emailVerified

    override suspend fun sendEmailVerification(): Result<String> {
        val current = _account.value ?: return failure(AuthMessages.NOT_SIGNED_IN)
        delay(LATENCY_MS)
        emailVerified = true
        return Result.success(current.email)
    }

    private fun validate(email: String, password: String, shortPassword: String): String? = when {
        email.isBlank() || password.isEmpty() -> AuthMessages.MISSING_FIELDS
        !isEmail(email) -> AuthMessages.INVALID_EMAIL
        password.length < MIN_PASSWORD -> shortPassword
        else -> null
    }

    private fun isEmail(email: String): Boolean = EMAIL.matches(email.trim())

    private fun <T> failure(message: String): Result<T> = Result.failure(Exception(message))

    private companion object {
        const val MIN_PASSWORD = 6
        const val LATENCY_MS = 300L
        val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    }
}
