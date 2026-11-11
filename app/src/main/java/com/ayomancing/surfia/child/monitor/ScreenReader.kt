package com.ayomancing.surfia.child.monitor

import android.view.accessibility.AccessibilityNodeInfo
import com.ayomancing.surfia.child.browser.addressBarUrl
import com.ayomancing.surfia.classifier.SurfiaContentClassifier

/** A page's title ("" when the browser doesn't expose one) and the text visible on screen. */
internal class PageText(val title: String, val text: String)

/**
 * Reads what [SurfiaAccessibilityService] needs from a browser window: the URL in the address
 * bar and the visible page text. Nothing else is read: password and editable fields (anything
 * the child types) are skipped, and so is everything outside the web page when the browser
 * exposes it as a WebView.
 */
internal object ScreenReader {

    private const val WEB_VIEW_CLASS = "android.webkit.WebView"

    /** Enough for a full page of text; stops a huge page from being walked to the end. */
    private const val MAX_NODES = 1_500
    private const val MAX_TITLE_CHARS = 200

    /**
     * The URL of the page [root]'s browser shows, or null when there is none to read: not a
     * known browser, no address bar on screen, the bar is being typed in (its text is then what
     * the child is writing, not the page), or it holds something that isn't a web address.
     */
    fun pageUrl(root: AccessibilityNodeInfo, packageName: String): String? {
        for (viewId in BrowserApps.urlBarViewIds(packageName)) {
            val bar = root.findAccessibilityNodeInfosByViewId(viewId)?.firstOrNull() ?: continue
            if (bar.isFocused) return null
            return bar.text?.toString()?.let(::addressBarUrl)
        }
        return null
    }

    /** The visible text of the page in [root], at most [maxChars] characters. */
    fun pageText(root: AccessibilityNodeInfo, maxChars: Int = SurfiaContentClassifier.MAX_TEXT_CHARS): PageText {
        val webViews = mutableListOf<AccessibilityNodeInfo>()
        walk(root) { node ->
            val isWebView = node.className?.toString() == WEB_VIEW_CLASS
            if (isWebView) webViews += node
            !isWebView // The page is read below; don't look for WebViews inside a WebView.
        }
        val title = webViews.firstNotNullOfOrNull { labelOf(it) }.orEmpty().take(MAX_TITLE_CHARS)

        val text = StringBuilder()
        // A browser that doesn't expose its page as a WebView: read the whole window instead.
        for (start in webViews.ifEmpty { listOf(root) }) {
            walk(start) { node ->
                if (text.length >= maxChars) return@walk false
                val typedByChild = node.isPassword || node.isEditable
                if (node !== start && !typedByChild) labelOf(node)?.let { text.append(it).append('\n') }
                !typedByChild
            }
        }
        return PageText(title, text.toString().take(maxChars))
    }

    private fun labelOf(node: AccessibilityNodeInfo): String? =
        (node.text ?: node.contentDescription)?.toString()?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * Visits [start] and the visible nodes below it, parents before children, up to [MAX_NODES].
     * [visit] returns false to skip a node's children.
     */
    private fun walk(start: AccessibilityNodeInfo, visit: (AccessibilityNodeInfo) -> Boolean) {
        val pending = ArrayDeque<AccessibilityNodeInfo>()
        pending += start
        var seen = 0
        while (pending.isNotEmpty() && seen < MAX_NODES) {
            val node = pending.removeLast()
            seen++
            if (!node.isVisibleToUser && node !== start) continue
            if (!visit(node)) continue
            // Pushed in reverse so children are visited in reading order.
            for (i in node.childCount - 1 downTo 0) {
                node.getChild(i)?.let(pending::addLast)
            }
        }
    }
}
