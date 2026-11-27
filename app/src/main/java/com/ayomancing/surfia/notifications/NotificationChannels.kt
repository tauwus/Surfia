package com.ayomancing.surfia.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.net.Uri
import com.ayomancing.surfia.R

/** Surfia's notification channels. Safe to call [ensure] any number of times. */
object NotificationChannels {
    /** Parent side: a child tried to open negative content (high importance, heads-up). */
    const val INCIDENTS = "incidents_v2"

    /** Child side: the ongoing "protection is on" status of a foreground service (low importance). */
    const val PROTECTION = "protection"

    fun ensure(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val incidents = NotificationChannel(
            INCIDENTS,
            context.getString(R.string.notif_channel_incidents_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notif_channel_incidents_desc)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            setSound(
                Uri.parse("android.resource://${context.packageName}/${R.raw.surfia_incident_alert}"),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
        }
        val protection = NotificationChannel(
            PROTECTION,
            context.getString(R.string.notif_channel_protection_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notif_channel_protection_desc)
            setShowBadge(false)
        }
        // Re-creating an existing channel only updates its name and description.
        manager.createNotificationChannels(listOf(incidents, protection))
    }
}
