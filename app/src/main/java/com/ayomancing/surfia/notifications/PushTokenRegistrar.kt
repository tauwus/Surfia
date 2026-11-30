package com.ayomancing.surfia.notifications

import android.util.Log
import com.ayomancing.surfia.di.AppContainer
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** Keeps this device's FCM token in `families/{uid}/devices`. */
object PushTokenRegistrar {
    private const val TAG = "PushTokenRegistrar"

    /**
     * Registers the current FCM token for the chosen role. Call on app start and after a role
     * is chosen. Does nothing without a role; errors are logged and swallowed.
     */
    suspend fun register(container: AppContainer) {
        val role = container.session.role.value ?: return
        try {
            val token = FirebaseMessaging.getInstance().token.await()
            container.family.registerDevice(token, role)
                .onFailure { Log.w(TAG, "registerDevice failed", it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not get the FCM token", e)
        }
    }
}
