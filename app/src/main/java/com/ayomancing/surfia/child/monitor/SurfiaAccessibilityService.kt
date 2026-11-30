package com.ayomancing.surfia.child.monitor

import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.collectLatest
import com.ayomancing.surfia.data.model.PROTECTION_REPORT_INTERVAL
import com.ayomancing.surfia.data.model.DeviceRole
import android.content.Intent
import android.accessibilityservice.AccessibilityService
import android.os.PowerManager
import android.os.SystemClock
import com.ayomancing.surfia.MainActivity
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import com.ayomancing.surfia.ui.screens.child.BlockReason
import java.time.Instant

/**
 * Surfia's accessibility service: content checking on a child device (the in-app browser has its
 * own path, child/browser). The user turns it on in Settings → Accessibility, after the
 * explanation on the Perizinan screen.
 *
 * Two ways in, both only while this device is a child device with Savior on ([monitoredChild]):
 * - **Browsers** ([BrowserApps]): reads the address bar URL and visible page text ([ScreenReader])
 *   and classifies the text ([ScreenMonitor]); never passwords or anything being typed.
 * - **Other apps** (media, social, galleries): takes a screenshot every few seconds while the app
 *   is in front ([ScreenCapture]) and classifies the image ([ScreenshotMonitor]). Android 11+ only.
 *
 * For the parent's app report it also logs how long each app stays in front ([AppUsageTracker]),
 * and an app the parent blocked is left with Home and covered by [BlockedActivity] as soon as it
 * comes to the front ([blockApp]).
 *
 * A blocked page or app is left with the system Back action and covered by [BlockedActivity]. An
 * ongoing notification ([ProtectionNotification]) shows while the service works; it does not hide
 * itself or stop anyone from turning it off.
 */
class SurfiaAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var child: StateFlow<MonitoredChild?>? = null
    private var monitor: ScreenMonitor? = null
    private var screenshotMonitor: ScreenshotMonitor? = null
    private var screenCapture: ScreenCapture? = null
    private var monitoredApps: MonitoredApps? = null
    private var power: PowerManager? = null
    private var labels: AppLabels? = null
    private var usage: AppUsageTracker? = null

    /** Whose time [usage] is counting; the chunk of a session that ends goes to this child. */
    private var usageChild: MonitoredChild? = null

    /** Package names of the apps the parent blocked. */
    private var blockedApps: StateFlow<Set<String>>? = null

    /** Usage writes outlive [scope], so the last session is still saved when the service stops. */
    private val writes = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var pendingRead: Job? = null
    private var pendingReread: Job? = null
    private var captureLoop: Job? = null
    private var lastBlockAt = 0L

    /** The child this device last reported protection for; see [reportStopped]. */
    private var reportedChildId: String? = null

    /** The app currently in front and when it came there, for the screenshot cadence. */
    private var foregroundPackage: String? = null
    private var foregroundSince = 0L

    /** Class of the window last brought to front (tells a browser's Custom Tab from the browser). */
    private var foregroundClass: String? = null
    private val redirect = BrowserRedirect()
    private var lastCaptureAt = 0L

    override fun onServiceConnected() {
        // Events from every app: browsers for text, the rest for screenshots. Filtering is in code.
        serviceInfo = serviceInfo?.apply { packageNames = null }
        power = getSystemService(PowerManager::class.java)
        monitoredApps = MonitoredApps.of(this)
        screenCapture = ScreenCapture(this)
        val labels = AppLabels(this).also { labels = it }
        usage = AppUsageTracker(onUsage = ::saveUsage)

        val container = appContainer
        val who = monitoredChild(container.session.role, container.family.children())
            .stateIn(scope, SharingStarted.Eagerly, null)
        child = who
        blockedApps = combine(container.family.rules(), who) { rules, activeChild ->
            val activeId = activeChild?.id ?: return@combine emptySet()
            rules.filter { it.isApp && it.blocked && (it.childId == null || it.childId == activeId) }
                .mapTo(HashSet()) { it.domain }
        }.stateIn(scope, SharingStarted.Eagerly, emptySet())
        monitor = ScreenMonitor(
            classifier = container.classifier,
            family = container.family,
            scope = scope,
            child = { who.value },
            onBlock = ::block,
            log = ::trace,
        )
        screenshotMonitor = ScreenshotMonitor(
            classifier = container.classifier,
            family = container.family,
            child = { who.value },
            onBlock = ::block,
            log = ::trace,
            appName = labels::of,
        )
        // Tell the parent that checking really runs on this child's device: now, then every
        // PROTECTION_REPORT_INTERVAL. Data Anak shows "Belum terhubung" when reports stop.
        scope.launch {
            container.session.role.collectLatest { role ->
                val childId = (role as? DeviceRole.ChildDevice)?.childId ?: return@collectLatest
                reportedChildId = childId
                while (isActive) {
                    container.family.reportProtection(childId, running = true)
                        .onFailure { trace("protection report failed: ${it.javaClass.simpleName}") }
                    delay(PROTECTION_REPORT_INTERVAL.toMillis())
                }
            }
        }
        scope.launch {
            who.collect { active ->
                trace("protecting a child: ${active != null}")
                if (active?.id != usageChild?.id) {
                    usage?.stop(Instant.now())
                    usageChild = active
                }
                ProtectionNotification.update(this@SurfiaAccessibilityService, active = active != null)
                if (active != null) startCaptureLoop() else stopCaptureLoop()
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val packageName = event?.packageName?.toString() ?: return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (packageName != foregroundPackage) {
                foregroundPackage = packageName
                foregroundSince = SystemClock.elapsedRealtime()
            }
            foregroundClass = event.className?.toString()
            // A blocked app goes as soon as it opens, before it has shown anything. Only when it
            // really is in front: overlays and bubbles send window events from the background.
            if (child?.value != null && rootInActiveWindow?.packageName?.toString() == packageName && blockApp(packageName)) return
        }
        if (child?.value == null || !BrowserApps.isBrowser(packageName)) return
        // One read per burst of events, once the page has had a moment to draw.
        if (pendingRead?.isActive == true) return
        pendingRead = scope.launch {
            delay(SETTLE_MILLIS)
            readScreen()
        }
    }

    // Browsers: read the page and classify its text ---------------------------------------------

    private suspend fun readScreen() {
        val monitor = monitor ?: return
        val root = rootInActiveWindow ?: return
        val packageName = root.packageName?.toString() ?: return
        val url = ScreenReader.pageUrl(root, packageName)
        if (url == null) {
            trace("no page address in $packageName")
            return
        }
        // Shown in Surfia's browser instead, which checks it there (so it is logged once).
        if (child?.value != null && redirect.shouldRedirect(url, foregroundClass, SystemClock.elapsedRealtime())) {
            trace("opening ${normalizeDomain(url)} in Surfia's browser")
            startActivity(MainActivity.openInBrowser(this, url))
            return
        }
        if (!monitor.onUrl(packageName, url)) return
        // Walking a large page takes a while; keep it off the main thread.
        val page = withContext(Dispatchers.Default) { ScreenReader.pageText(root) }
        trace("read ${normalizeDomain(url)}: ${page.text.length} chars of text, title ${page.title.length} chars")
        // The page may still be loading: read it again shortly even if Chrome sends no event.
        if (monitor.onPageText(packageName, url, page.title, page.text)) scheduleReread()
    }

    private fun scheduleReread() {
        if (pendingReread?.isActive == true) return
        pendingReread = scope.launch {
            delay(REREAD_MILLIS)
            readScreen()
        }
    }

    // Other apps: screenshot the screen and classify the image ----------------------------------

    private fun startCaptureLoop() {
        if (screenCapture == null || captureLoop?.isActive == true) return
        captureLoop = scope.launch {
            while (isActive) {
                delay(TICK_MILLIS)
                tick()
            }
        }
    }

    private fun stopCaptureLoop() {
        captureLoop?.cancel()
        captureLoop = null
    }

    /** Once a second while a child is protected: app time, blocked apps, then screenshots. */
    private suspend fun tick() {
        val apps = monitoredApps ?: return
        val now = SystemClock.elapsedRealtime()
        // Screen off counts as no app: the session in progress ends there.
        val inFront = if (child?.value != null && power?.isInteractive == true) appInFront(now) else null
        usage?.update(inFront?.takeIf(apps::shouldTrack), Instant.now())
        if (inFront == null || blockApp(inFront)) return
        if (apps.shouldMonitor(inFront)) maybeCapture(inFront, now)
    }

    private suspend fun maybeCapture(packageName: String, now: Long) {
        val capture = screenCapture ?: return
        val screenshotMonitor = screenshotMonitor ?: return

        if (now - foregroundSince < FIRST_SHOT_MILLIS || now - lastCaptureAt < INTERVAL_MILLIS) return
        lastCaptureAt = now
        if (!screenshotMonitor.shouldCapture(packageName)) return

        val started = SystemClock.elapsedRealtime()
        val jpeg = capture.capture() ?: return
        val captured = SystemClock.elapsedRealtime()
        // The app may have changed while the screenshot was taken; attribute it to what is in front now.
        if (appInFront(captured) == packageName) {
            screenshotMonitor.onScreenshot(packageName, jpeg)
            trace("screenshot timing: capture ${captured - started} ms, ${jpeg.size / 1024} KB, check ${SystemClock.elapsedRealtime() - captured} ms")
        }
    }

    /**
     * The app the child is using, from the active window (the one with focus). Window-change
     * events alone are not enough: a keyboard or a system popup sends one when it shows but
     * the app often sends none when it goes away, which left the app unchecked; and after the
     * service (re)starts no event has come yet. Falls back to the last window-change event.
     */
    private fun appInFront(now: Long): String? {
        val active = rootInActiveWindow?.packageName?.toString()
        if (active != null && active != foregroundPackage) {
            trace("app in front: $active (was ${foregroundPackage ?: "unknown"})")
            foregroundPackage = active
            foregroundSince = now
        }
        return active ?: foregroundPackage
    }

    // App usage ---------------------------------------------------------------------------------

    private fun saveUsage(chunk: AppUsageChunk) {
        val who = usageChild ?: return
        val name = labels?.of(chunk.packageName) ?: chunk.packageName
        trace("app time: ${chunk.packageName} +${chunk.seconds}s${if (chunk.opened) " (opened)" else ""}")
        val family = appContainer.family
        writes.launch {
            family.addAppUsage(who.id, chunk.packageName, name, chunk.day, chunk.seconds, chunk.opened, chunk.at)
                .onFailure { trace("app time not saved: ${it.javaClass.simpleName}") }
        }
    }

    // Blocking ----------------------------------------------------------------------------------

    /**
     * Takes [packageName] off the screen if the parent blocked it: Home, then the Konten
     * Diblokir screen ("diblokir oleh orang tua"). True when the app is blocked (also while the
     * repeat guard holds), so nothing else is done with it. No screenshot, no incident: the
     * parent made this rule.
     */
    private fun blockApp(packageName: String): Boolean {
        val blocked = blockedApps?.value ?: return false
        if (packageName !in blocked || monitoredApps?.canBlock(packageName) != true) return false
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockAt < BLOCK_REPEAT_MILLIS) return true
        lastBlockAt = now
        trace("blocking app $packageName (parent's rule)")
        performGlobalAction(GLOBAL_ACTION_HOME)
        // After Home has settled: opened at once (e.g. from Recents) the launcher came over it.
        scope.launch {
            delay(BLOCK_SCREEN_DELAY_MILLIS)
            startActivity(BlockedActivity.intent(this@SurfiaAccessibilityService, BlockReason.ParentApp))
        }
        return true
    }


    /** Takes blocked content off the screen: Back in the app, then the Konten Diblokir screen over it. */
    private fun block(content: BlockedContent) {
        // The verdict can arrive after the child left the app; it is blocked on return instead.
        val onScreen = rootInActiveWindow?.packageName?.toString()
        if (onScreen != content.packageName) {
            trace("not blocking now: ${content.packageName} is no longer on screen")
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockAt < BLOCK_REPEAT_MILLIS) return
        lastBlockAt = now
        trace("blocking ${content.packageName} (${content.category.id})")
        performGlobalAction(GLOBAL_ACTION_BACK)
        // Let the app handle that Back first, so it closes the content and not the block screen.
        // BlockedActivity also ignores a Back that arrives just after it shows.
        scope.launch {
            delay(BACK_SETTLE_MILLIS)
            startActivity(BlockedActivity.intent(this@SurfiaAccessibilityService, content.reason))
        }
    }

    /** Debug builds only: which step ran, with packages, categories and lengths. Never page text or images. */
    private fun trace(message: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, message)
    }

    override fun onInterrupt() {
        // No feedback to interrupt.
    }

    /** The user switched the service off (or the system unbinds it): tell the parent right away. */
    override fun onUnbind(intent: Intent?): Boolean {
        usage?.stop(Instant.now())
        reportStopped()
        return super.onUnbind(intent)
    }

    private fun reportStopped() {
        val childId = reportedChildId ?: return
        reportedChildId = null
        val family = appContainer.family
        // Not in [scope], which is cancelled with the service. Firestore queues the write and
        // sends it while the process lives; if it doesn't, the report simply goes stale.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            withTimeoutOrNull(10_000) { family.reportProtection(childId, running = false) }
        }
    }

    override fun onDestroy() {
        usage?.stop(Instant.now())
        reportStopped()
        scope.cancel()
        ProtectionNotification.update(this, active = false)
        super.onDestroy()
    }

    private companion object {
        const val TAG = "SurfiaMonitor"
        const val SETTLE_MILLIS = 600L

        /** While a page's text is still being checked, it is read again this often. */
        const val REREAD_MILLIS = 2_500L

        /** Events keep coming while the block screen opens; don't press Back or open it twice. */
        const val BLOCK_REPEAT_MILLIS = 1_500L

        /** Time for the blocked app to handle the service's Back before the block screen opens. */
        const val BACK_SETTLE_MILLIS = 300L

        /** Wait for Home's transition before showing the block screen of a blocked app. */
        const val BLOCK_SCREEN_DELAY_MILLIS = 500L

        /** How often the capture loop wakes to check whether a screenshot is due. */
        const val TICK_MILLIS = 1_000L

        /** Let a newly opened app draw before its first screenshot. */
        const val FIRST_SHOT_MILLIS = 1_500L

        /** Then one screenshot at most this often, per app in front: catches short videos without flooding. */
        const val INTERVAL_MILLIS = 4_000L
    }
}
