package com.ayomancing.surfia.ui.screens.child

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

// Figma 280:1336: the tile is 200dp wide with 18dp corners; its content (eye-off icon over
// "GAMBAR / DIBLOKIR") is a 185×91dp block centered in it.
private val CoverShape = RoundedCornerShape(18.dp)
private val IconSize = 31.dp
private val DesignTileWidth = 200.dp
private val DesignContentHeight = 107.dp // 91dp block + 8dp breathing room above and below

/**
 * The red "GAMBAR DIBLOKIR" tile that Surfia draws over a harmful image in another app
 * (Figma "Content Blocked (Browser)", 280:1332). It fills whatever size [modifier] gives it,
 * so the overlay service can size and place it on the blocked image's bounds.
 *
 * At the design size (about 200dp wide) the icon and text match Figma; on smaller images
 * they scale down together so the label still fits, and they never grow past the design size.
 */
@Composable
fun BlockedImageCover(modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier
            .clip(CoverShape)
            .background(SurfiaTheme.colors.blocked.main),
        contentAlignment = Alignment.Center,
    ) {
        val scale = minOf(1f, maxWidth / DesignTileWidth, maxHeight / DesignContentHeight)
            .coerceAtLeast(0.3f)
        val contentColor = MaterialTheme.colorScheme.onError
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter = painterResource(R.drawable.browser_blocked_ic_image_blocked),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(IconSize * scale),
            )
            // Figma: Arimo Bold 26 / 30, white, centered, two lines.
            Text(
                text = stringResource(R.string.browser_blocked_title),
                style = ArimoStyles.heading.copy(
                    fontSize = 26.sp * scale,
                    lineHeight = 30.sp * scale,
                ),
                color = contentColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Preview only: a rough mock of the dark Google Images page from the Figma frame, so the covers
// can be seen in context. None of this is Surfia UI; the browser belongs to another app.

private val MockBackground = Color(0xFF20232A)  // Figma 280:1334, the browser's dark top bar
private val MockSurface = Color(0xFF303134)     // search bar, bottom bar
private val MockPlaceholder = Color(0xFF4A4D55) // text lines, chips, images

/** A placeholder rectangle at Figma frame coordinates (dp). */
@Composable
private fun MockBox(x: Int, y: Int, width: Int, height: Int, color: Color = MockPlaceholder, radius: Dp = 4.dp) {
    Box(
        Modifier
            .offset(x.dp, y.dp)
            .size(width.dp, height.dp)
            .clip(RoundedCornerShape(radius))
            .background(color),
    )
}

@Composable
private fun MockBrowserWithCovers() {
    Box(
        Modifier
            .fillMaxSize()
            .background(MockBackground),
    ) {
        // Logo, search bar, result tabs and the SafeSearch row.
        MockBox(190, 110, 32, 32, radius = 16.dp)
        MockBox(18, 165, 376, 50, color = MockSurface, radius = 25.dp)
        listOf(18 to 56, 101 to 20, 145 to 50, 221 to 48, 294 to 52, 372 to 40).forEach { (x, w) ->
            MockBox(x, 239, w, 14)
        }
        MockBox(145, 259, 50, 2, radius = 1.dp)
        MockBox(0, 272, 412, 1, color = MockSurface, radius = 0.dp)
        MockBox(17, 296, 90, 14)
        MockBox(120, 285, 76, 36, radius = 18.dp)
        MockBox(203, 285, 60, 36, color = MockSurface, radius = 18.dp)
        MockBox(270, 285, 68, 36, color = MockSurface, radius = 18.dp)

        // Image grid: one allowed image with its caption, captions under the blocked ones.
        MockBox(4, 338, 201, 115, radius = 12.dp)
        MockBox(9, 462, 140, 10)
        MockBox(9, 483, 60, 10)
        MockBox(213, 629, 170, 10)
        MockBox(213, 650, 60, 10)
        MockBox(9, 819, 180, 10)

        // Surfia covers, placed on the blocked images as in Figma.
        BlockedImageCover(Modifier.offset(209.dp, 338.dp).size(200.dp, 286.dp))
        BlockedImageCover(Modifier.offset(4.dp, 505.dp).size(201.dp, 306.dp))
        BlockedImageCover(Modifier.offset(209.dp, 671.dp).size(202.dp, 183.dp))

        // The browser's bottom bar sits on top of the last cover, cutting it off.
        Row(
            Modifier
                .offset(y = 840.dp)
                .size(412.dp, 77.dp)
                .background(MockSurface)
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            repeat(4) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.size(24.dp).clip(RoundedCornerShape(12.dp)).background(MockPlaceholder))
                    Box(Modifier.size(48.dp, 10.dp).clip(RoundedCornerShape(4.dp)).background(MockPlaceholder))
                }
            }
        }
    }
}

@Preview(name = "Content Blocked (Browser)", widthDp = 412, heightDp = 917)
@Composable
private fun BrowserBlockedOverlayPreview() {
    SurfiaTheme {
        MockBrowserWithCovers()
    }
}

@Preview(name = "Blocked image cover - sizes", widthDp = 412, heightDp = 320)
@Composable
private fun BlockedImageCoverSizesPreview() {
    SurfiaTheme {
        Row(
            Modifier
                .background(MockBackground)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            BlockedImageCover(Modifier.size(200.dp, 286.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BlockedImageCover(Modifier.size(150.dp, 110.dp))
                BlockedImageCover(Modifier.size(90.dp, 60.dp))
            }
        }
    }
}
