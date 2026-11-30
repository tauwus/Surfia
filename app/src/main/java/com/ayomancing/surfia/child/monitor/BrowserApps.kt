package com.ayomancing.surfia.child.monitor

/**
 * The apps Surfia's accessibility service listens to: web browsers, and nothing else. For each
 * one, the resource names of its address bar view (without the "package:id/" prefix), which is
 * where the page URL is read from.
 *
 * None of these ids was checked on a device yet: they are the ids these browsers are known to
 * use. If one is wrong (or a browser update renames it), no URL is found and that browser's
 * pages are simply not checked, so verify each on a real install before relying on it.
 */
internal object BrowserApps {

    private const val CHROMIUM_URL_BAR = "url_bar"

    private val urlBarIds: Map<String, List<String>> = mapOf(
        "com.android.chrome" to listOf(CHROMIUM_URL_BAR),
        "com.chrome.beta" to listOf(CHROMIUM_URL_BAR),
        "com.chrome.dev" to listOf(CHROMIUM_URL_BAR),
        "com.chrome.canary" to listOf(CHROMIUM_URL_BAR),
        "com.brave.browser" to listOf(CHROMIUM_URL_BAR),
        "com.microsoft.emmx" to listOf(CHROMIUM_URL_BAR),
        "com.vivaldi.browser" to listOf(CHROMIUM_URL_BAR),
        "com.kiwibrowser.browser" to listOf(CHROMIUM_URL_BAR),
        "org.mozilla.firefox" to listOf("mozac_browser_toolbar_url_view"),
        "org.mozilla.firefox_beta" to listOf("mozac_browser_toolbar_url_view"),
        "com.sec.android.app.sbrowser" to listOf("location_bar_edit_text"),
        "com.opera.browser" to listOf("url_field"),
        "com.duckduckgo.mobile.android" to listOf("omnibarTextInput"),
    )

    /** Package names the service asks Android to send events for. */
    val packages: Set<String> get() = urlBarIds.keys

    fun isBrowser(packageName: String): Boolean = packageName in urlBarIds

    /** Full view ids ("package:id/name") of [packageName]'s address bar; empty when it isn't a known browser. */
    fun urlBarViewIds(packageName: String): List<String> =
        urlBarIds[packageName].orEmpty().map { "$packageName:id/$it" }
}
