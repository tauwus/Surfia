package com.ayomancing.surfia.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ayomancing.surfia.R
import com.ayomancing.surfia.data.model.ContentCategory

/**
 * The parent's "Oh tidak! <anak> mencoba membuka <situs>" notification. Tapping it opens
 * *Lakukan Tindakan*; the Blokir / Izinkan buttons decide right from the notification
 * ([DecisionReceiver]). One notification per incident ([notificationId]).
 */
object IncidentNotifier {
    private const val TAG = "IncidentNotifier"

    fun notificationId(incidentId: String): Int = incidentId.hashCode()

    /**
     * Shows (or replaces) the notification of [incidentId]. Does nothing when the user has not
     * granted POST_NOTIFICATIONS (Android 13+) or turned Surfia's notifications off.
     * [categoryId] is a [ContentCategory.id] as sent in the push.
     */
    fun show(context: Context, incidentId: String, childName: String, domain: String, categoryId: String?) {
        val app = context.applicationContext
        if (!canPost(app)) return
        NotificationChannels.ensure(app)

        val id = notificationId(incidentId)
        val title = app.getString(
            R.string.notif_incident_title,
            childName.ifBlank { app.getString(R.string.notif_child_fallback) },
            domain.ifBlank { app.getString(R.string.notif_domain_fallback) },
        )
        val text = app.getString(R.string.notif_incident_text, ContentCategory.fromId(categoryId).label)

        val open = PendingIntent.getActivity(
            app,
            id,
            SurfiaIntents.openIncident(app, incidentId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Shown on a secure lock screen instead of the child's name and the site.
        val publicVersion = NotificationCompat.Builder(app, NotificationChannels.INCIDENTS)
            .setSmallIcon(R.drawable.ic_logo_shield)
            .setContentTitle(app.getString(R.string.notif_incident_public_title))
            .setContentText(app.getString(R.string.notif_incident_public_text))
            .build()

        val notification = NotificationCompat.Builder(app, NotificationChannels.INCIDENTS)
            .setSmallIcon(R.drawable.ic_logo_shield)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .addAction(0, app.getString(R.string.notif_action_block), decisionIntent(app, incidentId, DecisionReceiver.ACTION_BLOCK))
            .addAction(0, app.getString(R.string.notif_action_allow), decisionIntent(app, incidentId, DecisionReceiver.ACTION_ALLOW))
            .build()

        try {
            NotificationManagerCompat.from(app).notify(id, notification)
        } catch (e: SecurityException) {
            // Permission revoked between the check and the call.
            Log.w(TAG, "Cannot post incident notification", e)
        }
    }

    /** Removes the notification of [incidentId], e.g. once the parent decided in the app. */
    fun cancel(context: Context, incidentId: String) {
        NotificationManagerCompat.from(context).cancel(notificationId(incidentId))
    }

    private fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun decisionIntent(context: Context, incidentId: String, action: String): PendingIntent {
        val intent = Intent(context, DecisionReceiver::class.java)
            .setAction(action)
            .setIdentifier(incidentId)
            .putExtra(SurfiaIntents.EXTRA_INCIDENT_ID, incidentId)
        return PendingIntent.getBroadcast(
            context,
            notificationId(incidentId),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
