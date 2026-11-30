package com.ayomancing.surfia.child.monitor

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ayomancing.surfia.MainActivity
import com.ayomancing.surfia.R
import com.ayomancing.surfia.notifications.NotificationChannels
import com.ayomancing.surfia.permissions.areNotificationsAllowed

/**
 * The ongoing "Savior aktif" notification on a child device, so whoever holds the device can
 * see that pages are being checked. Shown while [SurfiaAccessibilityService] is working, removed
 * when it stops. Not shown when Surfia's notifications are off.
 */
internal object ProtectionNotification {
    private const val ID = 0x5AF1A

    fun update(context: Context, active: Boolean) {
        val app = context.applicationContext
        val manager = NotificationManagerCompat.from(app)
        if (!active || !areNotificationsAllowed(app)) {
            manager.cancel(ID)
            return
        }
        NotificationChannels.ensure(app)
        val open = PendingIntent.getActivity(
            app,
            0,
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val text = app.getString(R.string.monitor_notification_text)
        val notification = NotificationCompat.Builder(app, NotificationChannels.PROTECTION)
            .setSmallIcon(R.drawable.ic_logo_shield)
            .setContentTitle(app.getString(R.string.monitor_notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .build()
        try {
            manager.notify(ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call.
        }
    }
}
