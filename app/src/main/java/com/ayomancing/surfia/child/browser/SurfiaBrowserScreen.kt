package com.ayomancing.surfia.child.browser

import android.view.View
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.screens.child.BlockReason
import com.ayomancing.surfia.ui.screens.child.ContentBlockedScreen
import com.ayomancing.surfia.ui.theme.StatusColors
import com.ayomancing.surfia.ui.theme.SurfiaTheme
import java.util.Locale

/**
 * Surfia's child browser: a small white top bar (address field, back/forward, Savior status
 * pill, progress line) over a WebView. Pages and images are checked by [viewModel]; a blocked
 * page shows [ContentBlockedScreen] over everything. System back goes back in the page history,
 * closes the block page, or calls [onExit] when there is nothing to go back to.
 */
@Composable
fun SurfiaBrowserScreen(
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier,
    onExit: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Values baked into the page script: the "Gambar diblokir" tile mimics BlockedImageCover.
    val imageBlockedLabel = stringResource(R.string.browser_image_blocked)
    val tileColor = SurfiaTheme.colors.blocked.main.toCssHex()
    val tileTextColor = MaterialTheme.colorScheme.onError.toCssHex()
    val bootstrap = remember(imageBlockedLabel, tileColor, tileTextColor) {
        BrowserScripts.bootstrap(imageBlockedLabel, tileColor, tileTextColor)
    }

    val savedWebState = rememberSaveable(saver = WebViewStateHolder.StateSaver) { WebViewStateHolder() }
    // Bumped when WebView's renderer dies; the dead WebView is replaced by a new one.
    var webViewGeneration by remember { mutableIntStateOf(0) }
    val webView = remember(webViewGeneration) {
        createSurfiaWebView(context, viewModel, bootstrap, onRendererGone = { webViewGeneration++ })
    }

    DisposableEffect(webView) {
        // Back after rotation or returning to this screen: restore the history, else reopen the page.
        val restored = savedWebState.takeSaved()?.let { webView.restoreState(it) }
        val url = viewModel.state.value.url
        if (restored == null && url.isNotBlank()) webView.loadUrl(url)
        savedWebState.webView = webView
        viewModel.setScreenshotSource { webView.captureJpeg() }
        onDispose { viewModel.setScreenshotSource(null) }
    }

    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(webView) {
        viewModel.commands.collect { command ->
            when (command) {
                is BrowserCommand.Load -> {
                    keyboard?.hide()
                    focusManager.clearFocus(force = true)
                    webView.loadUrl(command.url)
                }
                BrowserCommand.GoBack -> webView.goBackOrBlank()
                BrowserCommand.MarkPageSafe -> webView.evaluateJavascript(BrowserScripts.markSafe, null)
                is BrowserCommand.RevealImages -> webView.evaluateJavascript(BrowserScripts.reveal(command.ids), null)
                is BrowserCommand.CoverImages -> webView.evaluateJavascript(BrowserScripts.cover(command.ids), null)
            }
        }
    }

    val isBlocked = state.blocked != null
    var webViewInUse by rememberSaveable { mutableStateOf(false) }
    if (state.url.isNotBlank()) webViewInUse = true
    LaunchedEffect(webView, isBlocked) {
        if (isBlocked) {
            // Nothing to type on the block page.
            keyboard?.hide()
            focusManager.clearFocus(force = true)
            webView.stopLoading()
            webView.evaluateJavascript(BrowserScripts.blockPage, null)
        }
        // The page under the block page is hidden from TalkBack too.
        webView.importantForAccessibility = if (isBlocked) {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
    }

    BackHandler {
        when {
            isBlocked -> viewModel.onCloseBlockPage()
            state.url.isBlank() -> onExit() // start page
            webView.canGoBack() -> webView.goBack()
            else -> onExit()
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.fillMaxSize()) {
            BrowserTopBar(
                state = state,
                onSubmit = viewModel::onUrlSubmitted,
                onBack = { webView.goBack() },
                onForward = { webView.goForward() },
                onReload = { webView.reload() },
                onStop = { webView.stopLoading() },
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
            ) {
                // On the A52s an attached WebView that hadn't loaded a page yet left the top bar
                // undrawn, so the WebView only joins the screen once there is a page to show.
                if (state.url.isNotBlank() || webViewInUse) key(webView) {
                    AndroidView(
                        factory = { webView },
                        modifier = Modifier.fillMaxSize(),
                        // Called once the view is out of the hierarchy, as WebView.destroy() requires.
                        onRelease = { view ->
                            runCatching { savedWebState.snapshot(view) }
                            if (savedWebState.webView === view) savedWebState.webView = null
                            view.stopLoading()
                            view.destroy()
                        },
                    )
                }
                if (state.url.isBlank() && !state.loading) {
                    BrowserStartPage(Modifier.fillMaxSize())
                }
            }
        }

        if (isBlocked) {
            ContentBlockedScreen(
                onClose = viewModel::onCloseBlockPage,
                reason = state.blocked?.reason ?: BlockReason.DetectedPage,
                modifier = Modifier
                    .fillMaxSize()
                    .blockTouchesBelow(),
            )
        }
    }
}

/** Keeps taps on the block page from reaching the WebView and top bar underneath. */
private fun Modifier.blockTouchesBelow(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        do {
            val event = awaitPointerEvent()
        } while (event.changes.any { it.pressed })
    }
}

@Composable
private fun BrowserTopBar(
    state: BrowserUiState,
    onSubmit: (String) -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding(),
    ) {
        AddressField(
            url = state.url,
            loading = state.loading,
            onSubmit = onSubmit,
            onReload = onReload,
            onStop = onStop,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChromeIconButton(R.drawable.browser_ic_back, R.string.browser_back, enabled = state.canGoBack, onClick = onBack)
            ChromeIconButton(R.drawable.browser_ic_forward, R.string.browser_forward, enabled = state.canGoForward, onClick = onForward)
            Spacer(Modifier.weight(1f))
            SaviorStatusPill(state.status)
        }
        ProgressLine(loading = state.loading, progress = state.progress)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Rounded address field on the grey screen background: lock/globe, URL or search text, reload/stop. */
@Composable
private fun AddressField(
    url: String,
    loading: Boolean,
    onSubmit: (String) -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(TextFieldValue(displayUrl(url))) }
    LaunchedEffect(url, focused) {
        if (!focused) text = TextFieldValue(displayUrl(url))
    }

    val secure = url.startsWith("https://", ignoreCase = true)
    val muted = SurfiaTheme.colors.textMuted
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(SurfiaTheme.colors.screenBackground)
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(if (secure) R.drawable.browser_ic_lock else R.drawable.browser_ic_globe),
            contentDescription = if (url.isBlank()) {
                null
            } else {
                stringResource(if (secure) R.string.browser_secure else R.string.browser_not_secure)
            },
            tint = if (secure) SurfiaTheme.colors.saviorOn.main else muted,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.size(10.dp))
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
                autoCorrectEnabled = false,
            ),
            keyboardActions = KeyboardActions(
                onGo = {
                    val typed = text.text
                    onSubmit(typed)
                    keyboard?.hide()
                    focusManager.clearFocus(force = true)
                    // Shown until the page's own address arrives.
                    text = TextFieldValue(displayUrl(typed.trim()))
                },
            ),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focusState ->
                    if (focusState.isFocused && !focused) {
                        // Edit the full URL, all selected so typing replaces it.
                        text = TextFieldValue(url, TextRange(0, url.length))
                    }
                    focused = focusState.isFocused
                },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (text.text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.browser_url_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        if (url.isNotBlank() && !focused) {
            ChromeIconButton(
                icon = if (loading) R.drawable.browser_ic_stop else R.drawable.browser_ic_reload,
                label = if (loading) R.string.browser_stop else R.string.browser_reload,
                onClick = if (loading) onStop else onReload,
                iconSize = 20,
            )
        } else {
            Spacer(Modifier.size(14.dp))
        }
    }
}

@Composable
private fun ChromeIconButton(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    onClick: () -> Unit,
    enabled: Boolean = true,
    iconSize: Int = 22,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            painter = painterResource(icon),
            contentDescription = stringResource(label),
            modifier = Modifier.size(iconSize.dp),
        )
    }
}

/** Savior's verdict on the page, in the theme's status colors (amber checking, green safe, red blocked). */
@Composable
private fun SaviorStatusPill(status: PageStatus) {
    val colors: StatusColors
    @StringRes val label: Int
    when (status) {
        PageStatus.Idle -> { colors = SurfiaTheme.colors.saviorOn; label = R.string.browser_status_idle }
        PageStatus.Checking -> { colors = SurfiaTheme.colors.saviorOff; label = R.string.browser_status_checking }
        PageStatus.Safe -> { colors = SurfiaTheme.colors.saviorOn; label = R.string.browser_status_safe }
        PageStatus.Blocked -> { colors = SurfiaTheme.colors.blocked; label = R.string.browser_status_blocked }
    }
    val text = stringResource(label)
    val description = stringResource(R.string.browser_status_description, text)
    Row(
        Modifier
            .clip(CircleShape)
            .background(colors.container)
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.browser_ic_shield),
            contentDescription = null,
            tint = colors.main,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onContainer,
            maxLines = 1,
        )
    }
}

/** A 2dp primary-blue line that grows with the load progress; empty space when idle. */
@Composable
private fun ProgressLine(loading: Boolean, progress: Int) {
    val fraction by animateFloatAsState(
        targetValue = if (loading) (progress / 100f).coerceIn(0.05f, 1f) else 0f,
        label = "browserProgress",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(2.dp),
    ) {
        if (loading) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/** Shown while nothing is loaded. */
@Composable
private fun BrowserStartPage(modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_logo_shield),
            contentDescription = null,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.browser_start_title),
            style = MaterialTheme.typography.titleMedium,
            color = SurfiaTheme.colors.textStrong,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.browser_start_message),
            style = MaterialTheme.typography.bodyMedium,
            color = SurfiaTheme.colors.textMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp),
        )
    }
}

private fun Color.toCssHex(): String = String.format(Locale.ROOT, "#%06X", toArgb() and 0xFFFFFF)

@Preview(name = "Browser top bar", widthDp = 412)
@Composable
private fun BrowserTopBarPreview() {
    SurfiaTheme {
        Column {
            listOf(
                BrowserUiState(),
                BrowserUiState(url = "https://www.kompas.com/", loading = true, progress = 40, canGoBack = true, status = PageStatus.Checking),
                BrowserUiState(url = "https://id.wikipedia.org/wiki/Indonesia", canGoBack = true, status = PageStatus.Safe),
                BrowserUiState(url = "http://contoh.net/", canGoBack = true, canGoForward = true, status = PageStatus.Blocked),
            ).forEach { state ->
                BrowserTopBar(state, onSubmit = {}, onBack = {}, onForward = {}, onReload = {}, onStop = {})
            }
        }
    }
}

@Preview(name = "Browser start page", widthDp = 412, heightDp = 600)
@Composable
private fun BrowserStartPagePreview() {
    SurfiaTheme {
        BrowserStartPage(Modifier.fillMaxSize())
    }
}
