package com.ayomancing.surfia.ui.screens.child

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * Why something was blocked. The screen says only what really happened: a parent's rule
 * is not reported anywhere, while a detection is saved as an incident the parent sees in
 * Notifikasi (a push only when the parent's device is registered for one).
 */
enum class BlockReason {
    /** A site the parent blocked (Izin & Blokir, or a decision on an earlier incident). */
    ParentRule,

    /** Surfia found negative content on this page; an incident went to the parent. */
    DetectedPage,

    /** The site's name alone marks it as negative (checked before its page is read). */
    DetectedSite,

    /** Surfia found negative content on screen in an app; an incident went to the parent. */
    DetectedApp,

    /** An app the parent blocked (Laporan → Aplikasi, or a decision on an app incident). */
    ParentApp,
}

/** Figma's page color behind the waves (#FFF3F4); the theme has no token for it. */
private val BlockedPageBackground = Color(0xFFFFF3F4)

/**
 * Content Blocked (Figma 280:1316): the full-screen page a child sees when Surfia blocks a
 * site. A light red page with two pink waves, the "Surfia" brand at the top, a red circle
 * with a white hand in a white ring, "KONTEN DIBLOKIR", the explanation and a "Tutup" pill.
 *
 * The design shows no URL or category. The explanation depends on [reason], so it never
 * claims the parent was told when nothing was sent.
 * Content scrolls if the screen is too short.
 */
@Composable
fun ContentBlockedScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    reason: BlockReason = BlockReason.DetectedPage,
) {
    val blocked = SurfiaTheme.colors.blocked
    // Figma puts the brand 38dp from the top of a frame without a status bar; on a device
    // keep it at least 8dp below the status bar.
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val brandTop = maxOf(38.dp, statusBarTop + 8.dp)

    Box(
        modifier
            .fillMaxSize()
            .background(BlockedPageBackground),
    ) {
        BlockedWaves(Modifier.matchParentSize())

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(brandTop))
                BrandRow()

                // Figma: 228dp from the brand to the ring, 181dp from the button to the bottom.
                Spacer(Modifier.weight(228f))
                BlockedBadge()

                Spacer(Modifier.height(5.dp))
                Text(
                    text = stringResource(R.string.blocked_title),
                    style = ArimoStyles.heading.copy(fontSize = 36.sp, lineHeight = 44.sp),
                    color = blocked.onContainer,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(
                        when (reason) {
                            BlockReason.ParentRule -> R.string.blocked_message_rule
                            BlockReason.DetectedPage -> R.string.blocked_message_detected
                            BlockReason.DetectedSite -> R.string.blocked_message_site
                            BlockReason.DetectedApp -> R.string.blocked_message_app
                            BlockReason.ParentApp -> R.string.blocked_message_parent_app
                        },
                    ),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 22.1.sp,
                    ),
                    color = blocked.onContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 290.dp),
                )

                Spacer(Modifier.height(23.dp))
                ClosePill(onClick = onClose)

                Spacer(Modifier.weight(181f))
            }
        }
    }
}

/** Shield logo (20dp) and "Surfia" in Inter bold 14, 12dp apart. */
@Composable
private fun BrandRow() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_logo_shield),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(R.string.blocked_brand),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 14.sp, lineHeight = 17.sp),
            color = Color.Black,
        )
    }
}

/**
 * The red 176dp circle with a 9dp white ring outside it (194dp overall) and the white hand,
 * placed at Figma's insets (34dp from the left, 40dp from the top, 94×95dp).
 */
@Composable
private fun BlockedBadge() {
    Box(
        Modifier
            .size(194.dp)
            .background(Color.White, CircleShape)
            .padding(9.dp)
            .background(SurfiaTheme.colors.blocked.main, CircleShape),
    ) {
        Image(
            painter = painterResource(R.drawable.blocked_hand),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            colorFilter = ColorFilter.tint(Color.White),
            modifier = Modifier
                .padding(start = 34.dp, top = 40.dp)
                .size(width = 94.dp, height = 95.dp),
        )
    }
}

/** "Tutup": a 93×35dp white pill with an 18dp radius, a soft drop shadow and red text. */
@Composable
private fun ClosePill(onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .size(width = 93.dp, height = 35.dp)
            .dropShadow(
                shape = shape,
                shadow = Shadow(
                    radius = 9.6.dp,
                    color = Color.Black,
                    spread = 1.dp,
                    offset = DpOffset(0.dp, 4.dp),
                    alpha = 0.25f,
                ),
            )
            .clip(shape)
            .background(Color.White)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.blocked_close),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 16.9.sp,
            ),
            color = SurfiaTheme.colors.blocked.main,
        )
    }
}

/**
 * The two pink waves behind the content. In Figma they are 825dp-wide shapes (filled with a
 * wavy bottom edge), rotated 31.64° inside a group that is flipped vertically and clipped
 * below y = 66. Positions are Figma dp on the 412dp frame, scaled to the screen width.
 */
@Composable
private fun BlockedWaves(modifier: Modifier = Modifier) {
    val back = painterResource(R.drawable.blocked_wave_back)
    val front = painterResource(R.drawable.blocked_wave_front)
    Canvas(modifier) {
        val unit = size.width / FigmaFrameWidth // px per Figma dp
        clipRect(top = 66f * unit) {
            drawWave(back, centerX = 244.81f, centerY = 583.53f, width = 825.425f, height = 585f, unit = unit)
            drawWave(front, centerX = 285.39f, centerY = 642.49f, width = 825.425f, height = 627.914f, unit = unit)
        }
    }
}

private const val FigmaFrameWidth = 412f

/** Draws [painter] centered on (centerX, centerY), flipped vertically and turned -31.64°. */
private fun DrawScope.drawWave(
    painter: Painter,
    centerX: Float,
    centerY: Float,
    width: Float,
    height: Float,
    unit: Float,
) {
    val w = width * unit
    val h = height * unit
    withTransform({
        translate(left = centerX * unit, top = centerY * unit)
        rotate(degrees = -31.64f, pivot = Offset.Zero)
        scale(scaleX = 1f, scaleY = -1f, pivot = Offset.Zero)
        translate(left = -w / 2f, top = -h / 2f)
    }) {
        with(painter) { draw(Size(w, h)) }
    }
}

@Preview(name = "Content Blocked", widthDp = 412, heightDp = 917)
@Composable
private fun ContentBlockedScreenPreview() {
    SurfiaTheme {
        ContentBlockedScreen(onClose = {})
    }
}
