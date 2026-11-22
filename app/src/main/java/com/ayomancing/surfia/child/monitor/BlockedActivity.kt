package com.ayomancing.surfia.child.monitor

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ayomancing.surfia.ui.screens.child.BlockReason
import com.ayomancing.surfia.ui.screens.child.ContentBlockedScreen
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * The Konten Diblokir screen over another browser, opened by [SurfiaAccessibilityService] after
 * it sent that browser back. "Tutup" (or system back) closes it and shows the browser again.
 * It runs in its own task, so it doesn't bring Surfia's main screens forward with it.
 */
class BlockedActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SurfiaTheme {
                ContentBlockedScreen(onClose = ::finish, reason = reasonOf(intent))
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // singleTask: a second block while this is open shows the newer reason.
        setIntent(intent)
        setContent {
            SurfiaTheme {
                ContentBlockedScreen(onClose = ::finish, reason = reasonOf(intent))
            }
        }
    }

    companion object {
        private const val EXTRA_REASON = "reason"

        fun intent(context: Context, reason: BlockReason): Intent =
            Intent(context, BlockedActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_REASON, reason.name)

        private fun reasonOf(intent: Intent?): BlockReason =
            BlockReason.entries.firstOrNull { it.name == intent?.getStringExtra(EXTRA_REASON) } ?: BlockReason.DetectedPage
    }
}
