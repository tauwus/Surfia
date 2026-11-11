package com.ayomancing.surfia.notifications

import android.content.Context
import android.content.Intent
import com.ayomancing.surfia.MainActivity

/** Intents that open Surfia at a specific screen. */
object SurfiaIntents {
    const val EXTRA_INCIDENT_ID = "com.ayomancing.surfia.extra.INCIDENT_ID"
    const val ACTION_OPEN_INCIDENT = "com.ayomancing.surfia.action.OPEN_INCIDENT"

    /**
     * Opens *Lakukan Tindakan* for [incidentId] in [MainActivity]. A running activity gets it in
     * `onNewIntent` (single top); a fresh one in `onCreate`.
     */
    fun openIncident(context: Context, incidentId: String): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN_INCIDENT)
            // Part of Intent.filterEquals, so each incident gets its own PendingIntent.
            .setIdentifier(incidentId)
            .putExtra(EXTRA_INCIDENT_ID, incidentId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** The incident id of an [openIncident] intent, or null for any other intent. */
    fun incidentIdOf(intent: Intent?): String? =
        if (intent?.action == ACTION_OPEN_INCIDENT) intent.getStringExtra(EXTRA_INCIDENT_ID) else null
}
