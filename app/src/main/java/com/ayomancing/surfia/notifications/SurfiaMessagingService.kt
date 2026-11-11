package com.ayomancing.surfia.notifications

import com.ayomancing.surfia.di.appContainer
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Receives the `onIncidentCreated` data push (`type`, `incidentId`, `childName`, `domain`,
 * `category`; see docs/ARCHITECTURE.md) and keeps this device's FCM token registered.
 */
class SurfiaMessagingService : FirebaseMessagingService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        val data = remoteMessage.data
        if (data[KEY_TYPE] != TYPE_INCIDENT) return
        val incidentId = data[KEY_INCIDENT_ID]?.takeIf { it.isNotBlank() } ?: return
        IncidentNotifier.show(
            context = this,
            incidentId = incidentId,
            childName = data[KEY_CHILD_NAME].orEmpty(),
            domain = data[KEY_DOMAIN].orEmpty(),
            categoryId = data[KEY_CATEGORY],
        )
    }

    override fun onNewToken(token: String) {
        val container = appContainer
        if (container.isDemo) return
        // No role yet: PushTokenRegistrar registers the token once one is chosen.
        val role = container.session.role.value ?: return
        scope.launch { container.family.registerDevice(token, role) }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val KEY_TYPE = "type"
        const val TYPE_INCIDENT = "incident"
        const val KEY_INCIDENT_ID = "incidentId"
        const val KEY_CHILD_NAME = "childName"
        const val KEY_DOMAIN = "domain"
        const val KEY_CATEGORY = "category"
    }
}
