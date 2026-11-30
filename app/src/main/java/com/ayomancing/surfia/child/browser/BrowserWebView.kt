package com.ayomancing.surfia.child.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.saveable.Saver
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

private const val SCREENSHOT_MAX_WIDTH = 1080
private const val SCREENSHOT_QUALITY = 70
private const val MAX_REPORTED_IMAGES = 300
internal const val BLANK_PAGE = "about:blank"

/**
 * Creates the WebView for Surfia's browser: JavaScript on (for text extraction and the image
 * script), no file or content access, no mixed content, media waits for a tap, and the
 * [SurfiaWebViewClient] that enforces the family's rules.
 */
@SuppressLint("SetJavaScriptEnabled")
internal fun createSurfiaWebView(
    context: Context,
    viewModel: BrowserViewModel,
    bootstrapScript: String,
    onRendererGone: () -> Unit,
): WebView {
    // Debug builds only: lets DevTools inspect the page (e.g. which picture each tile covers).
    if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
        WebView.setWebContentsDebuggingEnabled(true)
    }
    val webView = WebView(context)
    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        mediaPlaybackRequiresUserGesture = true
        javaScriptCanOpenWindowsAutomatically = false
        setSupportMultipleWindows(false)
        setGeolocationEnabled(false)
        safeBrowsingEnabled = true
        builtInZoomControls = true
        displayZoomControls = false
    }

    val documentStart = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    if (documentStart) {
        WebViewCompat.addDocumentStartJavaScript(webView, bootstrapScript, setOf("*"))
    }
    webView.addJavascriptInterface(
        SurfiaJsBridge(
            onContent = { url, title, text -> viewModel.onPageTextExtracted(url, title, text) },
            onImages = { images -> viewModel.onImagesFound(webView.url.orEmpty(), images) },
        ),
        BrowserScripts.BRIDGE_NAME,
    )
    webView.webViewClient = SurfiaWebViewClient(
        viewModel = viewModel,
        bootstrapScript = bootstrapScript.takeUnless { documentStart },
        onRendererGone = onRendererGone,
    )
    webView.webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            viewModel.onProgressChanged(newProgress)
        }
    }
    return webView
}

/**
 * Applies the family's rules to every request and reports page events to the ViewModel.
 * [bootstrapScript] is non-null when WebView has no document-start scripts; it is then
 * injected when a page starts and again when it finishes.
 */
private class SurfiaWebViewClient(
    private val viewModel: BrowserViewModel,
    private val bootstrapScript: String?,
    private val onRendererGone: () -> Unit,
) : WebViewClient() {

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        if (!request.isForMainFrame) return false
        val url = request.url.toString()
        // No other apps (intent:, market:, tel:, …) and no file or data pages from the child browser.
        if (!isWebUrl(url)) return url != BLANK_PAGE
        if (viewModel.shouldBlockNavigation(url)) {
            viewModel.onNavigationBlocked(url, committed = false)
            return true
        }
        viewModel.onNavigationStarting(url)
        enforceSafeSearch(url)?.let { safeUrl ->
            view.loadUrl(safeUrl)
            return true
        }
        return false
    }

    // Runs on a WebView background thread. Main-frame blocks are shown by onPageStarted.
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val url = request.url.toString()
        // Blocked sites (also ad frames and images from them) and images judged harmful before
        // are not loaded at all; everything else loads and is checked by the page script.
        if (!viewModel.shouldBlockNavigation(url) && !viewModel.isBlockedImage(url)) return null
        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
    }

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        bootstrapScript?.let { view.evaluateJavascript(it, null) }
        if (viewModel.onPageStarted(url)) view.stopLoading()
    }

    override fun onPageFinished(view: WebView, url: String) {
        // The blank start page (after closing a block page with no history) has nothing behind it.
        if (url == BLANK_PAGE) view.clearHistory()
        viewModel.onPageFinished(url)
        bootstrapScript?.let { view.evaluateJavascript(it, null) }
        view.evaluateJavascript(BrowserScripts.extract(force = false), null)
        viewModel.onHistoryChanged(view.url, view.canGoBack(), view.canGoForward())
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
        val state = viewModel.state.value
        val inPageChange = url != null && url != state.url && !state.loading
        viewModel.onHistoryChanged(url, view.canGoBack(), view.canGoForward())
        // Single-page sites change the URL without a new page load: check the new content.
        if (inPageChange) view.evaluateJavascript(BrowserScripts.extract(force = true), null)
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        // The WebView can't be used again; the screen replaces it instead of crashing the app.
        onRendererGone()
        return true
    }
}

/** Receives the page script's messages (on the JavaBridge thread) and hands them to the main thread. */
private class SurfiaJsBridge(
    private val onContent: (url: String, title: String, text: String) -> Unit,
    private val onImages: (List<PageImage>) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val json = Json { ignoreUnknownKeys = true }

    @JavascriptInterface
    fun pageContent(url: String?, title: String?, text: String?) {
        val pageUrl = url.orEmpty()
        val pageTitle = title.orEmpty().take(300)
        val pageText = text.orEmpty().take(15_000)
        main.post { onContent(pageUrl, pageTitle, pageText) }
    }

    @JavascriptInterface
    fun images(payload: String?) {
        val images = payload
            ?.let { runCatching { json.decodeFromString(ListSerializer(PageImage.serializer()), it) }.getOrNull() }
            ?.take(MAX_REPORTED_IMAGES)
            ?: return
        main.post { onImages(images) }
    }
}

/** Goes back, or to a blank start page when there's no history (used after closing the block page). */
internal fun WebView.goBackOrBlank() {
    if (canGoBack()) goBack() else loadUrl(BLANK_PAGE)
}

/**
 * The visible part of the page as a JPEG at most 1080 px wide (quality 70). The WebView is
 * drawn into a Bitmap on the main thread (views can only be drawn there) and compressed on a
 * background thread. Null when the view has no size.
 */
internal suspend fun WebView.captureJpeg(): ByteArray? {
    if (width <= 0 || height <= 0) return null
    val factor = min(1f, SCREENSHOT_MAX_WIDTH.toFloat() / width)
    val bitmap = Bitmap.createBitmap(
        (width * factor).roundToInt().coerceAtLeast(1),
        (height * factor).roundToInt().coerceAtLeast(1),
        Bitmap.Config.ARGB_8888,
    )
    val canvas = Canvas(bitmap)
    canvas.scale(factor, factor)
    // draw() paints content at scroll coordinates; shift so the visible part lands at (0, 0).
    canvas.translate(-scrollX.toFloat(), -scrollY.toFloat())
    draw(canvas)
    return withContext(Dispatchers.Default) {
        try {
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, SCREENSHOT_QUALITY, out)
                out.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }
}

/**
 * Keeps the WebView's history across configuration changes. Compose saves it with
 * [StateSaver]; [snapshot] keeps a copy when the WebView is destroyed before the state is saved.
 */
internal class WebViewStateHolder(private var saved: Bundle? = null) {
    var webView: WebView? = null

    /** The saved state to restore once, or null. */
    fun takeSaved(): Bundle? = saved.also { saved = null }

    fun snapshot(view: WebView) {
        saved = view.stateBundle() ?: saved
    }

    private fun save(): Bundle? = webView?.stateBundle() ?: saved

    companion object {
        val StateSaver = Saver<WebViewStateHolder, Bundle>(
            save = { it.save() },
            restore = { WebViewStateHolder(it) },
        )
    }
}

private fun WebView.stateBundle(): Bundle? = Bundle().takeIf { saveState(it) != null && !it.isEmpty }
