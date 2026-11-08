package com.ayomancing.surfia.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** One status color set: light tint, strong main color, and the text color used on the tint. */
@Immutable
data class StatusColors(val container: Color, val main: Color, val onContainer: Color)

/** Surfia colors that have no Material 3 role. Read them with `SurfiaTheme.colors`. */
@Immutable
data class SurfiaColors(
    val bgStart: Color,
    val decoration: Color,
    val cardInCard: Color,
    val strokeCic: Color,
    val screenBackground: Color,
    val textStrong: Color,
    val textMuted: Color,
    val textHint: Color,
    val textWarm: Color,
    val dividerSoft: Color,
    val accentAmber: Color,
    val infoContainer: Color,
    val positiveTint: Color,
    val negativeTint: Color,
    val segmentBorder: Color,
    val saviorOn: StatusColors,
    val saviorOff: StatusColors,
    val blocked: StatusColors,
)

private val LightSurfiaColors = SurfiaColors(
    bgStart = SurfiaBgStart,
    decoration = SurfiaDecoration,
    cardInCard = SurfiaCardInCard,
    strokeCic = SurfiaStrokeCic,
    screenBackground = SurfiaBackground,
    textStrong = SurfiaTextStrong,
    textMuted = SurfiaTextMuted,
    textHint = SurfiaTextHint,
    textWarm = SurfiaTextWarm,
    dividerSoft = SurfiaDividerSoft,
    accentAmber = SurfiaAccentAmber,
    infoContainer = SurfiaInfoContainer,
    positiveTint = SurfiaPositiveTint,
    negativeTint = SurfiaNegativeTint,
    segmentBorder = SurfiaSegmentBorder,
    saviorOn = StatusColors(container = SurfiaDcOn, main = SurfiaPmOn, onContainer = SurfiaPmOn),
    saviorOff = StatusColors(container = SurfiaDcOff, main = SurfiaPmOff, onContainer = SurfiaPmOffText),
    blocked = StatusColors(container = SurfiaBlockedDc, main = SurfiaBlockedPm, onContainer = SurfiaBlockedText),
)

private val LightColorScheme = lightColorScheme(
    primary = SurfiaPrimary,
    onPrimary = SurfiaWhite,
    primaryContainer = SurfiaBgStart,
    onPrimaryContainer = SurfiaPrimary,

    // Green = Savior on / positive content
    tertiary = SurfiaPmOn,
    onTertiary = SurfiaWhite,
    tertiaryContainer = SurfiaDcOn,
    onTertiaryContainer = SurfiaPmOn,

    // Red = blocked / negative content
    error = SurfiaBlockedPm,
    onError = SurfiaWhite,
    errorContainer = SurfiaBlockedDc,
    onErrorContainer = SurfiaBlockedText,

    background = SurfiaWhite,
    onBackground = SurfiaTextPrimary,
    surface = SurfiaWhite,
    onSurface = SurfiaTextPrimary,
    surfaceVariant = SurfiaCardInCard,
    onSurfaceVariant = SurfiaTextSecondary,
    surfaceContainerLowest = SurfiaWhite,
    surfaceContainerLow = SurfiaCardInCard,
    surfaceContainer = SurfiaSurfaceMuted,
    surfaceContainerHigh = SurfiaBackground,
    surfaceContainerHighest = SurfiaBackground,

    outline = SurfiaStrokeCic,
    outlineVariant = SurfiaBorder,
)

private val LocalSurfiaColors = staticCompositionLocalOf { LightSurfiaColors }

/**
 * The Figma design is light-only and uses fixed brand colors, so this theme turns off
 * dynamic color (wallpaper colors) and dark mode. Add a dark scheme here once one is designed.
 */
@Composable
fun SurfiaTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSurfiaColors provides LightSurfiaColors) {
        MaterialTheme(
            colorScheme = LightColorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content,
        )
    }
}

object SurfiaTheme {
    val colors: SurfiaColors
        @Composable @ReadOnlyComposable get() = LocalSurfiaColors.current
}
