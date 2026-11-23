package com.ayomancing.surfia.data.firebase

import com.ayomancing.surfia.data.PasswordResetRequests
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.EmailAuthProvider
import android.util.Log
import com.ayomancing.surfia.data.AuthRepository
import com.ayomancing.surfia.data.model.ParentAccount
import com.ayomancing.surfia.data.remote.SurfiaApi
import com.ayomancing.surfia.data.remote.SurfiaApiException
import com.ayomancing.surfia.data.remote.string
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.tasks.await

/**
 * Email/password sign-in with Firebase Auth. The profile (name, phone) lives in `families/{uid}`;
 * [account] follows both the auth state and that document.
 */
class FirebaseAuthRepository(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    /** The Surfia Worker, which sends the verification email; null without `surfia.apiUrl`. */
    private val api: SurfiaApi? = null,
    /** Remembers that this phone asked for a reset, so its link opens here ([EmailLinkRouter]). */
    private val resetRequests: PasswordResetRequests? = null,
) : AuthRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val users: Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override val account: StateFlow<ParentAccount?> = users
        .distinctUntilChanged { a, b -> a?.uid == b?.uid }
        .flatMapLatest { user -> if (user == null) flowOf(null) else profileOf(user) }
        .stateIn(scope, SharingStarted.Eagerly, auth.currentUser?.let(::basicAccount))

    private fun familyDoc(uid: String) = firestore.collection(Fs.FAMILIES).document(uid)

    private fun basicAccount(user: FirebaseUser) =
        familyFromMap(user.uid, null, user.displayName, user.email)

    /** Emits the account from the auth user first, then every update of `families/{uid}`. */
    private fun profileOf(user: FirebaseUser): Flow<ParentAccount> = callbackFlow {
        trySend(basicAccount(user))
        val registration = familyDoc(user.uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.w(TAG, "Profile listener failed", error)
                return@addSnapshotListener
            }
            if (snapshot != null) trySend(accountFrom(user, snapshot))
        }
        awaitClose { registration.remove() }
    }

    private fun accountFrom(user: FirebaseUser, snapshot: DocumentSnapshot): ParentAccount =
        familyFromMap(
            uid = user.uid,
            data = snapshot.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            fallbackName = user.displayName,
            fallbackEmail = user.email,
        )

    override suspend fun register(name: String, email: String, password: String): Result<ParentAccount> {
        val cleanName = name.trim()
        val cleanEmail = email.trim()
        if (cleanName.isEmpty()) return failure(AuthMessages.MISSING_NAME)
        if (cleanEmail.isEmpty() || password.isEmpty()) return failure(AuthMessages.MISSING_FIELDS)
        return authCall {
            val user = auth.createUserWithEmailAndPassword(cleanEmail, password).await().user
                ?: error("No user after sign-up")
            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()).await()
            familyDoc(user.uid)
                .set(familyToMap(cleanName, cleanEmail, phone = "") + (Fs.CREATED_AT to FieldValue.serverTimestamp()))
                .await()
            ParentAccount(uid = user.uid, name = cleanName, email = cleanEmail, phone = "")
        }
    }

    override suspend fun login(email: String, password: String): Result<ParentAccount> {
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty() || password.isEmpty()) return failure(AuthMessages.MISSING_FIELDS)
        return authCall {
            val user = auth.signInWithEmailAndPassword(cleanEmail, password).await().user
                ?: error("No user after sign-in")
            // The profile document is a nicety here; signing in must not fail because of it.
            val snapshot = try {
                familyDoc(user.uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not read profile after sign-in", e)
                null
            }
            if (snapshot != null) accountFrom(user, snapshot) else basicAccount(user)
        }
    }

    /**
     * Surfia's own email through the Worker (Resend, link on surfia.my.id opening the app), like
     * [sendEmailVerification]. Firebase's own email (link on firebaseapp.com) is the fallback.
     */
    override suspend fun sendPasswordReset(email: String): Result<Unit> {
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty()) return failure(AuthMessages.INVALID_EMAIL)
        if (api != null) {
            try {
                api.post(
                    SEND_PASSWORD_RESET_PATH,
                    mapOf("email" to cleanEmail),
                    readTimeoutMs = SEND_VERIFICATION_TIMEOUT_MS,
                    signedIn = false,
                )
                resetRequests?.markRequested()
                return Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SurfiaApiException) {
                // "unauthenticated": a Worker from before this endpoint, which wants a token.
                if (!shouldFallBack(e) && e.code != "unauthenticated") {
                    return Result.failure(Exception(e.message ?: AuthMessages.GENERIC, e))
                }
                Log.i(TAG, "Surfia reset email unavailable (${e.code}); using Firebase's own email")
            }
        }
        // Firebase's own template, in Indonesian.
        auth.setLanguageCode("id")
        return authCall {
            auth.sendPasswordResetEmail(cleanEmail).await()
            resetRequests?.markRequested()
            Unit
        }
    }

    override suspend fun verifyPasswordResetCode(oobCode: String): Result<String> =
        resetCall { auth.verifyPasswordResetCode(oobCode).await() }

    override suspend fun confirmPasswordReset(oobCode: String, newPassword: String): Result<Unit> {
        if (newPassword.length < MIN_PASSWORD) return failure(AuthMessages.WEAK_PASSWORD)
        return resetCall {
            auth.confirmPasswordReset(oobCode, newPassword).await()
            resetRequests?.clear()
            Unit
        }
    }

    /** Like [authCall], but a used or expired code reads as a reset link, not a verification link. */
    private suspend fun <T> resetCall(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Password reset failed", e)
        Result.failure(Exception(authErrorMessage(e, invalidLink = AuthMessages.INVALID_RESET_LINK), e))
    }

    override suspend fun updateProfile(name: String, phone: String): Result<Unit> {
        val user = auth.currentUser ?: return failure(AuthMessages.NOT_SIGNED_IN)
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return failure(AuthMessages.MISSING_NAME)
        return authCall {
            familyDoc(user.uid)
                .set(mapOf(Fs.NAME to cleanName, Fs.PHONE to phone.trim(), Fs.EMAIL to user.email.orEmpty()), SetOptions.merge())
                .await()
            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()).await()
            Unit
        }
    }

    override suspend fun confirmPassword(password: String): Result<Unit> {
        val user = auth.currentUser ?: return failure(AuthMessages.NOT_SIGNED_IN)
        val email = user.email ?: return failure(AuthMessages.NOT_SIGNED_IN)
        if (password.isEmpty()) return failure(AuthMessages.MISSING_PASSWORD)
        return try {
            user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Result.failure(Exception(AuthMessages.WRONG_PASSWORD, e))
        } catch (e: Exception) {
            Result.failure(Exception(authErrorMessage(e), e))
        }
    }

    override fun logout() {
        auth.signOut()
    }

    override suspend fun isEmailVerified(): Boolean {
        val user = auth.currentUser ?: return false
        return try {
            user.reload().await()
            auth.currentUser?.isEmailVerified == true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not refresh the user", e)
            user.isEmailVerified
        }
    }

    override fun isEmailVerifiedCached(): Boolean = auth.currentUser?.isEmailVerified == true

    /**
     * Surfia's own email through the Worker (Resend, from surfia.my.id, link opening the app).
     * Falls back to Firebase's own email when there is no Worker URL or the Worker says so
     * (no Resend key, domain not verified, network trouble).
     */
    override suspend fun sendEmailVerification(): Result<String> {
        val user = auth.currentUser ?: return failure(AuthMessages.NOT_SIGNED_IN)
        if (api != null) {
            try {
                val answer = api.post(SEND_VERIFICATION_PATH, readTimeoutMs = SEND_VERIFICATION_TIMEOUT_MS)
                return Result.success(answer.string("email") ?: user.email.orEmpty())
            } catch (e: CancellationException) {
                throw e
            } catch (e: SurfiaApiException) {
                if (!shouldFallBack(e)) return Result.failure(Exception(e.message ?: AuthMessages.GENERIC, e))
                Log.i(TAG, "Surfia email unavailable (${e.code}); using Firebase's own email")
            }
        }
        // Firebase's own template, in Indonesian.
        auth.setLanguageCode("id")
        return authCall {
            user.sendEmailVerification().await()
            user.email.orEmpty()
        }
    }

    private fun shouldFallBack(e: SurfiaApiException): Boolean =
        e.details["fallback"] == true || e.code in FALLBACK_CODES

    private val _emailVerifiedByLink = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val emailVerifiedByLink: SharedFlow<Unit> = _emailVerifiedByLink.asSharedFlow()

    override suspend fun applyEmailVerification(oobCode: String): Result<Unit> {
        val result = try {
            auth.applyActionCode(oobCode).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A link tapped twice fails here although the address is verified; that is fine.
            if (isEmailVerified()) {
                Result.success(Unit)
            } else {
                Log.w(TAG, "Could not apply the verification code", e)
                Result.failure(Exception(authErrorMessage(e), e))
            }
        }
        if (result.isSuccess) {
            // Refresh the cached user so isEmailVerified is true right away.
            runCatching { auth.currentUser?.reload()?.await() }
            _emailVerifiedByLink.tryEmit(Unit)
        }
        return result
    }

    private suspend fun <T> authCall(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Auth call failed", e)
        Result.failure(Exception(authErrorMessage(e), e))
    }

    private fun <T> failure(message: String): Result<T> = Result.failure(Exception(message))

    private companion object {
        const val TAG = "FirebaseAuthRepo"

        /** Firebase Auth's own minimum; checked here so the message is ours. */
        const val MIN_PASSWORD = 6
        const val SEND_VERIFICATION_PATH = "/v1/auth/send-verification"
        const val SEND_PASSWORD_RESET_PATH = "/v1/auth/send-password-reset"

        /** Firebase's code plus Resend's send: slower than a classification. */
        const val SEND_VERIFICATION_TIMEOUT_MS = 15_000

        /** Worker trouble, not the user's: Firebase's own email still works then. */
        val FALLBACK_CODES = setOf("unavailable", "internal", "deadline-exceeded", "not-found")
    }
}
