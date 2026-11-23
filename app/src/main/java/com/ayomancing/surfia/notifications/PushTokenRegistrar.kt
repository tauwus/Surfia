package com.ayomancing.surfia.notifications

import android.content.Context
import android.util.Log
import com.ayomancing.surfia.data.model.sourceLabel
import com.ayomancing.surfia.di.AppContainer
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.Instant

/** Keeps this device's FCM token in `families/{uid}/devices`, and local alerts for demo mode. */
object PushTokenRegistrar {
    private const val TAG = "PushTokenRegistrar"

    /**
     * Registers the current FCM token for the chosen role. Call on app start and after a role
     * is chosen. Does nothing in demo mode or without a role; errors are logged and swallowed.
     */
    suspend fun register(container: AppContainer) {
        if (container.isDemo) return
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

    /**
     * Demo mode only (there is no Cloud Function to push): shows [IncidentNotifier] for every
     * pending incident created after this call, e.g. one the "child" side on the same device just
     * reported. Returns the collecting job, or null when not in demo mode. Runs until [scope] ends.
     */
    fun localIncidentAlerts(scope: CoroutineScope, container: AppContainer, context: Context): Job? {
        if (!container.isDemo) return null
        val app = context.applicationContext
        val filter = NewIncidentFilter(start = Instant.now())
        return scope.launch {
            container.family.incidents().collect { incidents ->
                filter.take(incidents).forEach {
                    IncidentNotifier.show(app, it.id, it.childName, it.sourceLabel, it.category.id)
                }
            }
        }
    }
}
