package com.ayomancing.surfia.data.firebase

import android.util.Log
import com.ayomancing.surfia.data.AuthRepository
import com.ayomancing.surfia.data.model.ParentAccount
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
import kotlinx.coroutines.flow.SharingStarted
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

    override suspend fun sendPasswordReset(email: String): Result<Unit> {
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty()) return failure(AuthMessages.INVALID_EMAIL)
        return authCall { auth.sendPasswordResetEmail(cleanEmail).await(); Unit }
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

    override suspend fun sendEmailVerification(): Result<String> {
        val user = auth.currentUser ?: return failure(AuthMessages.NOT_SIGNED_IN)
        // Emails in Indonesian (Firebase's own template, in the language set here).
        auth.setLanguageCode("id")
        return authCall {
            user.sendEmailVerification().await()
            user.email.orEmpty()
        }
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
    }
}
