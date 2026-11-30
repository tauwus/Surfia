package com.ayomancing.surfia.ui.screens.child

import com.ayomancing.surfia.ui.components.PrimaryButton
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * Aktifkan "Savior" (Figma 280:1292): the child's phone with protection off. Tapping the
 * power button turns Savior on.
 */
@Composable
fun AktifkanSaviorScreen(onActivate: () -> Unit, modifier: Modifier = Modifier) =
    SaviorScreen(isActive = false, onToggle = onActivate, modifier = modifier)

/**
 * The Savior on/off screen shared by [AktifkanSaviorScreen] (Figma 280:1292, amber, dark power
 * button) and [NonaktifkanSaviorScreen] (Figma 280:1304, green, glowing green power button).
 *
 * The status tint fills the top of the screen; a cream wave (Figma "Vector 2") covers the rest,
 * its wavy edge running from y = 85 (right) to y = 237 (left) on the 412×917 frame. Below it sits
 * a centered column: the status pill, the title, a two-line hint and the 258dp power button.
 * Colors animate when [isActive] changes.
 */
@Composable
fun SaviorScreen(
    isActive: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    /** Whether Surfia's accessibility service really runs on this device; false shows a warning. */
    serviceRunning: Boolean = true,
    onOpenAccessibility: () -> Unit = {},
    /** Opens Surfia's browser; null hides the button (e.g. in previews of the bare switch). */
    onOpenBrowser: (() -> Unit)? = null,
    /**
     * Opens Pengaturan from the gear at the top right (Figma 439:133). The gear only shows while
     * Savior is off; null hides it.
     */
    onOpenSettings: (() -> Unit)? = null,
) {
    // Switched on but nothing is checked: say so instead of a green "Aktif".
    val notRunning = isActive && !serviceRunning
    val status = if (isActive) SurfiaTheme.colors.saviorOn else SurfiaTheme.colors.saviorOff
    val containerColor by animateColorAsState(status.container, label = "saviorContainer")
    val dotColor by animateColorAsState(
        if (notRunning) SurfiaTheme.colors.blocked.main else status.main,
        label = "saviorDot",
    )
    val buttonColor by animateColorAsState(
        if (isActive) SaviorButtonOn else SaviorButtonOff,
        label = "saviorButton",
    )
    val glow by animateFloatAsState(if (isActive) 1f else 0f, label = "saviorGlow")
    val glowColor = SurfiaTheme.colors.saviorOn.main
    val wave = painterResource(R.drawable.savior_bg_wave)

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .drawBehind {
                drawRect(containerColor)
                val waveSize = wave.intrinsicSize
                val left = size.width / 2 + WaveShiftX.toPx() - waveSize.width / 2
                val top = WaveTop.toPx()
                translate(left = left, top = top) {
                    with(wave) { draw(waveSize) }
                }
                // Taller screens than the 917dp frame: keep the cream going to the bottom.
                val waveBottom = top + waveSize.height
                if (waveBottom < size.height) {
                    drawRect(
                        color = SaviorCream,
                        topLeft = Offset(0f, waveBottom),
                        size = Size(size.width, size.height - waveBottom),
                    )
                }
            },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .systemBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StatusPill(
                label = stringResource(
                    when {
                        notRunning -> R.string.savior_status_not_running
                        isActive -> R.string.savior_status_on
                        else -> R.string.savior_status_off
                    },
                ),
                containerColor = containerColor,
                dotColor = dotColor,
            )
            Spacer(Modifier.height(13.dp))
            Text(
                text = stringResource(
                    if (isActive) R.string.savior_title_deactivate else R.string.savior_title_activate,
                ),
                style = TitleStyle,
                color = Color.Black,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(if (isActive) R.string.savior_subtitle_on else R.string.savior_subtitle_off),
                style = ArimoStyles.field,
                color = Color.Black,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(23.dp))
            PowerButton(
                color = buttonColor,
                glowColor = glowColor,
                glow = { glow },
                contentDescription = stringResource(
                    if (isActive) R.string.savior_power_deactivate else R.string.savior_power_activate,
                ),
                onClick = onToggle,
            )
            if (notRunning) {
                Spacer(Modifier.height(20.dp))
                NotRunningCard(onOpenAccessibility)
            }
            if (onOpenBrowser != null) {
                Spacer(Modifier.height(24.dp))
                PrimaryButton(
                    text = stringResource(R.string.savior_open_browser),
                    onClick = onOpenBrowser,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.savior_open_browser_hint),
                    style = ArimoStyles.label,
                    color = SurfiaTheme.colors.textMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (onOpenSettings != null && !isActive) {
            SettingsGear(
                onClick = onOpenSettings,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 16.dp, end = 17.dp),
            )
        }
    }
}

/**
 * The gear button (Figma 439:133): a 46dp cream square with 4dp corners and the 58dp gear
 * picture centered on it, spilling over its edges as in Figma.
 */
@Composable
private fun SettingsGear(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(46.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(SaviorCream)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.savior_ic_gear),
            contentDescription = stringResource(R.string.pengaturan_open_cd),
            modifier = Modifier.requiredSize(58.dp),
        )
    }
}

/** "Perlindungan belum berjalan" with a button to the accessibility settings. */
@Composable
private fun NotRunningCard(onOpenAccessibility: () -> Unit) {
    val colors = SurfiaTheme.colors.blocked
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.container)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.savior_not_running_title),
            style = ArimoStyles.button,
            color = colors.onContainer,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.savior_not_running_message),
            style = ArimoStyles.label,
            color = colors.onContainer,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = stringResource(R.string.savior_open_accessibility),
            onClick = onOpenAccessibility,
            containerColor = colors.main,
        )
    }
}

/** "Tidak Aktif" / "Aktif": 38dp pill in the status tint with a 21dp status dot. */
@Composable
private fun StatusPill(label: String, containerColor: Color, dotColor: Color) {
    Row(
        Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor)
            .padding(start = 7.dp, end = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(21.dp)
                .background(dotColor, CircleShape),
        )
        Text(text = label, style = ArimoStyles.field, color = SurfiaTheme.colors.textStrong)
    }
}

/**
 * The 258dp round power button. When on, it glows green (Figma drop shadow: #10B981 at 25%,
 * blur 18.2, spread 8, y 4); [glow] fades that in and out. The power glyph sits 5dp left and
 * 5dp below the circle's center, as in Figma.
 */
@Composable
private fun PowerButton(
    color: Color,
    glowColor: Color,
    glow: () -> Float,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(258.dp)
            .dropShadow(CircleShape) {
                radius = 18.2.dp.toPx()
                spread = 8.dp.toPx()
                offset = Offset(0f, 4.dp.toPx())
                this.color = glowColor
                alpha = 0.25f * glow()
            }
            .clip(CircleShape)
            .background(color)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.savior_ic_power),
            contentDescription = contentDescription,
            modifier = Modifier
                .offset(x = (-5).dp, y = 5.dp)
                .size(198.dp),
        )
    }
}

// Colors only this screen uses (not in the theme): the power button fills and the cream wave.
private val SaviorButtonOff = Color(0xFF363D47)
private val SaviorButtonOn = Color(0xFF0D9165)
private val SaviorCream = Color(0xFFFCF9F5) // same as the fill in savior_bg_wave.xml

/** Figma: the wave image (719×833) is centered 22.5dp right of the screen center, top at 84dp. */
private val WaveShiftX = 22.5.dp
private val WaveTop = 84.dp

/** Arimo bold 34 with a 44 line height ("heading-4" in Figma). */
private val TitleStyle = ArimoStyles.heading.copy(fontSize = 34.sp, lineHeight = 44.sp)

@Preview(name = "Aktifkan Savior", widthDp = 412, heightDp = 917)
@Composable
private fun AktifkanSaviorScreenPreview() {
    SurfiaTheme {
        SaviorScreen(isActive = false, onToggle = {}, onOpenSettings = {})
    }
}
