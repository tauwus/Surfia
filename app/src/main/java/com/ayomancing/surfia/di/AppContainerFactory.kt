package com.ayomancing.surfia.di

import com.ayomancing.surfia.data.PasswordResetRequests
import android.content.Context
import com.ayomancing.surfia.classifier.ContentClassifier
import com.ayomancing.surfia.BuildConfig
import com.ayomancing.surfia.classifier.WorkerRemoteClassifier
import com.ayomancing.surfia.data.remote.SurfiaApi
import com.ayomancing.surfia.classifier.RemoteClassifier
import com.ayomancing.surfia.classifier.SurfiaContentClassifier
import com.ayomancing.surfia.data.AuthRepository
import com.ayomancing.surfia.data.DeviceSession
import com.ayomancing.surfia.data.FamilyRepository
import com.ayomancing.surfia.data.SharedPrefsDeviceSession
import com.ayomancing.surfia.data.demo.DemoAuthRepository
import com.ayomancing.surfia.data.demo.DemoFamilyRepository
import com.ayomancing.surfia.data.firebase.FirebaseAuthRepository
import com.ayomancing.surfia.data.firebase.FirestoreFamilyRepository
import com.ayomancing.surfia.data.local.CachedFamilyRepository
import com.ayomancing.surfia.data.local.SurfiaDatabase
import com.ayomancing.surfia.data.model.DeviceRole
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.tasks.await

/**
 * Picks the implementations: Firebase when the google-services plugin has configured a
 * FirebaseApp (app/google-services.json present), otherwise the in-memory demo ones.
 */
fun createAppContainer(context: Context): AppContainer {
    val app = context.applicationContext
    val firebaseConfigured = FirebaseApp.getApps(app).isNotEmpty()
    return if (firebaseConfigured) firebaseContainer(app) else demoContainer(app)
}

private class DefaultAppContainer(
    override val auth: AuthRepository,
    override val family: FamilyRepository,
    override val session: DeviceSession,
    remote: RemoteClassifier?,
    override val isDemo: Boolean,
) : AppContainer {
    /** Lives as long as the process; keeps the rules snapshot the classifier reads. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val classifier: ContentClassifier = SurfiaContentClassifier(
        remote = remote,
        rules = family.rules().stateIn(scope, SharingStarted.Eagerly, emptyList()),
        onRemoteFailure = { if (BuildConfig.DEBUG) android.util.Log.d("SurfiaClassifier", "LLM call failed: $it") },
        activeChildId = { (session.role.value as? DeviceRole.ChildDevice)?.childId },
    )
}

/** Lives as long as the process: the sync between the server and the local database. */
private fun appScope() = CoroutineScope(SupervisorJob() + Dispatchers.Default)

private fun firebaseContainer(context: Context): AppContainer {
    val firestore = FirebaseFirestore.getInstance()
    val firebaseAuth = FirebaseAuth.getInstance()
    // The Cloudflare Worker (free plan) is the backend. Without its URL the app still
    // works: keyword filter instead of the LLM, no push to the parent, and Firebase's own verification email instead of Surfia's.
    val api = BuildConfig.SURFIA_API_URL.takeIf { it.isNotBlank() }?.let { url ->
        SurfiaApi(url) { firebaseAuth.currentUser?.getIdToken(false)?.await()?.token }
    }
    val auth = FirebaseAuthRepository(firebaseAuth, firestore, api, PasswordResetRequests(context))
    // Screens and the child-side protection read Room; Firestore syncs into it.
    val family = CachedFamilyRepository(
        remote = FirestoreFamilyRepository(auth, firestore, api),
        dao = SurfiaDatabase.onDisk(context).familyDao(),
        auth = auth,
        scope = appScope(),
    )
    return DefaultAppContainer(
        auth = auth,
        family = family,
        session = SharedPrefsDeviceSession(context),
        remote = api?.let(::WorkerRemoteClassifier),
        isDemo = false,
    )
}

private fun demoContainer(context: Context): AppContainer {
    val auth = DemoAuthRepository()
    // Same path as the real app (reads through Room), but in memory: sample data isn't kept.
    val family = CachedFamilyRepository(
        remote = DemoFamilyRepository(auth),
        dao = SurfiaDatabase.inMemory(context).familyDao(),
        auth = auth,
        scope = appScope(),
    )
    return DefaultAppContainer(
        auth = auth,
        family = family,
        session = SharedPrefsDeviceSession(context),
        remote = null,
        isDemo = true,
    )
}
