package com.ayomancing.surfia.child.monitor

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.ayomancing.surfia.BuildConfig
import com.ayomancing.surfia.data.model.normalizeDomain
import com.ayomancing.surfia.di.appContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Surfia's accessibility service: content checking in other browsers on a child device (the
 * in-app browser has its own path, child/browser). The user turns it on in Settings →
 * Accessibility, after the explanation on the Perizinan screen.
 *
 * What it does, and no more:
 * - Listens to window events of the browsers in [BrowserApps] only.
 * - Reads the address bar URL and the visible page text ([ScreenReader]); never passwords or
 *   anything being typed.
 * - Hands them to [ScreenMonitor], which decides. A blocked page is left with the system Back
 *   action and covered by [BlockedActivity].
 * - Works only while this device is a child device with Savior on ([monitoredChild]), and shows
 *   an ongoing notification while it does ([ProtectionNotification]). It does not hide itself
 *   or stop anyone from turning it off.
 */
class SurfiaAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var child: StateFlow<MonitoredChild?>? = null
    private var monitor: ScreenMonitor? = null
    private var pendingRead: Job? = null
    private var lastBlockAt = 0L

    override fun onServiceConnected() {
        // Events from browsers only; everything else never reaches this process.
        serviceInfo = serviceInfo?.apply { packageNames = BrowserApps.packages.toTypedArray() }

        val container = appContainer
        val who = monitoredChild(container.session.role, container.family.children())
            .stateIn(scope, SharingStarted.Eagerly, null)
        child = who
        monitor = ScreenMonitor(
            classifier = container.classifier,
            family = container.family,
            scope = scope,
            child = { who.value },
            onBlock = ::block,
            log = ::trace,
        )
        scope.launch {
            who.collect {
                trace("protecting a child: ${it != null}")
                ProtectionNotification.update(this@SurfiaAccessibilityService, active = it != null)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val packageName = event?.packageName?.toString() ?: return
        if (!BrowserApps.isBrowser(packageName) || child?.value == null) return
        // One read per burst of events, once the page has had a moment to draw.
        if (pendingRead?.isActive == true) return
        pendingRead = scope.launch {
            delay(SETTLE_MILLIS)
            readScreen()
        }
    }

    private suspend fun readScreen() {
        val monitor = monitor ?: return
        val root = rootInActiveWindow ?: return
        val packageName = root.packageName?.toString() ?: return
        val url = ScreenReader.pageUrl(root, packageName)
        if (url == null) {
            trace("no page address in $packageName")
            return
        }
        if (!monitor.onUrl(packageName, url)) return
        // Walking a large page takes a while; keep it off the main thread.
        val page = withContext(Dispatchers.Default) { ScreenReader.pageText(root) }
        trace("read ${normalizeDomain(url)}: ${page.text.length} chars of text, title ${page.title.length} chars")
        monitor.onPageText(packageName, url, page.title, page.text)
    }

    /** Takes a blocked page off the screen: Back in the browser, then the Konten Diblokir screen over it. */
    private fun block(content: BlockedContent) {
        // The verdict can arrive after the child left the browser; the page is blocked on return.
        if (rootInActiveWindow?.packageName?.toString() != content.packageName) {
            trace("not blocking now: ${content.packageName} is no longer on screen")
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockAt < BLOCK_REPEAT_MILLIS) return
        lastBlockAt = now
        trace("blocking ${normalizeDomain(content.url)} (${content.category.id})")
        performGlobalAction(GLOBAL_ACTION_BACK)
        startActivity(BlockedActivity.intent(this))
    }

    /** Debug builds only: which step ran, with domains, categories and lengths. Never page text. */
    private fun trace(message: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, message)
    }

    override fun onInterrupt() {
        // No feedback to interrupt.
    }

    override fun onDestroy() {
        scope.cancel()
        ProtectionNotification.update(this, active = false)
        super.onDestroy()
    }

    private companion object {
        const val TAG = "SurfiaMonitor"
        const val SETTLE_MILLIS = 600L

        /** Events keep coming while the block screen opens; don't press Back or open it twice. */
        const val BLOCK_REPEAT_MILLIS = 1_500L
    }
}
