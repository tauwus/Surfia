package com.ayomancing.surfia.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.di.appContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Handles the Blokir / Izinkan buttons of the incident notification: writes the decision (and
 * with it the domain rule) and removes the notification. On failure the notification stays, so
 * the parent can retry or open the app.
 */
class DecisionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val incidentId = intent.getStringExtra(SurfiaIntents.EXTRA_INCIDENT_ID) ?: return
        val decision = when (intent.action) {
            ACTION_BLOCK -> Decision.Blocked
            ACTION_ALLOW -> Decision.Allowed
            else -> return
        }
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // A receiver gets about 10 s with goAsync(); stay well inside it.
                val result = withTimeoutOrNull(DECIDE_TIMEOUT_MS) {
                    app.appContainer.family.decide(incidentId, decision)
                }
                if (result?.isSuccess == true) {
                    IncidentNotifier.cancel(app, incidentId)
                } else {
                    Log.w(TAG, "decide($incidentId, $decision) failed or timed out", result?.exceptionOrNull())
                }
            } catch (e: Exception) {
                // The contract returns Result, but never let a stray exception crash the process.
                Log.w(TAG, "decide($incidentId, $decision) threw", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_BLOCK = "com.ayomancing.surfia.action.BLOCK_INCIDENT"
        const val ACTION_ALLOW = "com.ayomancing.surfia.action.ALLOW_INCIDENT"
        private const val DECIDE_TIMEOUT_MS = 8_000L
        private const val TAG = "DecisionReceiver"
    }
}
