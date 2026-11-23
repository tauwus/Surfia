package com.ayomancing.surfia.child.monitor

import com.ayomancing.surfia.child.browser.isWebUrl
import com.ayomancing.surfia.child.browser.throttleKey

/**
 * Decides when a page open in another browser (Chrome, Samsung Internet, …) is moved to Surfia's
 * browser, where images are checked before they show. Pure Kotlin, unit-tested.
 *
 * - Only web pages, and only while a child is protected (the caller checks that).
 * - Not inside a Custom Tab (a browser page shown by another app, e.g. a sign-in screen):
 *   moving it would break that app's flow. Those pages stay checked by [ScreenMonitor].
 * - The same page is not moved again within [repeatMillis], so a burst of window events opens
 *   Surfia's browser once.
 */
class BrowserRedirect(private val repeatMillis: Long = REPEAT_MILLIS) {
    private var lastKey: String? = null
    private var lastAt = Long.MIN_VALUE / 2

    /** [windowClass] is the class of the browser's window in front (from TYPE_WINDOW_STATE_CHANGED). */
    fun shouldRedirect(url: String, windowClass: String?, nowMillis: Long): Boolean {
        if (!isWebUrl(url) || isCustomTab(windowClass)) return false
        val key = throttleKey(url)
        if (key == lastKey && nowMillis - lastAt < repeatMillis) return false
        lastKey = key
        lastAt = nowMillis
        return true
    }

    companion object {
        const val REPEAT_MILLIS = 5_000L

        /** Chrome's `…customtabs.CustomTabActivity`, Samsung Internet's `…CustomTabActivity`, and the like. */
        fun isCustomTab(windowClass: String?): Boolean =
            windowClass?.contains("customtab", ignoreCase = true) == true
    }
}
