package com.ayomancing.surfia.child.monitor

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.OnBackPressedCallback
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import android.graphics.Color
import com.ayomancing.surfia.ui.screens.child.BlockReason
import com.ayomancing.surfia.ui.screens.child.ContentBlockedScreen
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * The Konten Diblokir screen over another browser, opened by [SurfiaAccessibilityService] after
 * it sent that browser back. "Tutup" (or system back) closes it and shows the browser again.
 * It runs in its own task, so it doesn't bring Surfia's main screens forward with it.
 *
 * Back is ignored for [IGNORE_BACK_MILLIS] after the screen shows: the service's own Back (sent to
 * the blocked app just before) can arrive after this screen is already in front, and used to
 * close it at once, so the blocked content showed again (seen on a Galaxy A56 with X).
 */
class BlockedActivity : ComponentActivity() {

    private var shownAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shownAt = SystemClock.elapsedRealtime()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (SystemClock.elapsedRealtime() - shownAt >= IGNORE_BACK_MILLIS) finish()
            }
        })
        // Surfia's theme is light only: dark bar icons, also when the phone is in dark mode.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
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
        shownAt = SystemClock.elapsedRealtime()
        setContent {
            SurfiaTheme {
                ContentBlockedScreen(onClose = ::finish, reason = reasonOf(intent))
            }
        }
    }

    companion object {
        private const val EXTRA_REASON = "reason"

        /** How long after showing a Back press is taken as the service's own, not the child's. */
        const val IGNORE_BACK_MILLIS = 1_000L

        fun intent(context: Context, reason: BlockReason): Intent =
            Intent(context, BlockedActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_REASON, reason.name)

        private fun reasonOf(intent: Intent?): BlockReason =
            BlockReason.entries.firstOrNull { it.name == intent?.getStringExtra(EXTRA_REASON) } ?: BlockReason.DetectedPage
    }
}
