package com.ayomancing.surfia.child.monitor

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Whether [SurfiaAccessibilityService] is actually running on this device, not only switched
 * on in Settings: Android can leave an enabled service unbound (for example while a UiAutomation
 * test tool is connected), and then nothing is checked.
 */
fun isMonitorRunning(context: Context): Boolean {
    val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
    return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any { info ->
        val service = info.resolveInfo?.serviceInfo ?: return@any false
        service.packageName == context.packageName && service.name == SurfiaAccessibilityService::class.java.name
    }
}

/**
 * [isMonitorRunning] as Compose state, re-checked on resume and every 2 s while the screen is
 * visible (coming back from Settings, or the service binding a moment later).
 */
@Composable
fun rememberMonitorRunning(): Boolean {
    val context = LocalContext.current
    var running by remember { mutableStateOf(isMonitorRunning(context)) }
    LifecycleResumeEffect(context) {
        val job: Job = MainScope().launch {
            while (isActive) {
                running = isMonitorRunning(context)
                delay(POLL_MILLIS)
            }
        }
        onPauseOrDispose { job.cancel() }
    }
    return running
}

private const val POLL_MILLIS = 2_000L
