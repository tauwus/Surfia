package com.ayomancing.surfia.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * Light-blue background of the onboarding and auth screens (Login, Register, Perizinan,
 * Pilih Pengguna, Pilih Anak): blue line art at the top and the striped "balls" at the bottom.
 * Positions are Figma's, measured on the 412×917 frame.
 */
@Composable
fun AuthBackground(
    modifier: Modifier = Modifier,
    showDecorations: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .fillMaxSize()
            .background(SurfiaTheme.colors.bgStart)
            .clipToBounds(),
    ) {
        if (showDecorations) {
            // Figma: a 490×468 drawing rotated 87.76° inside a 487×508 box placed at (-14, -11).
            Box(
                Modifier
                    .offset((-14).dp, (-11).dp)
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .requiredSize(487.dp, 508.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.bg_lines),
                    contentDescription = null,
                    modifier = Modifier
                        .wrapContentSize(unbounded = true)
                        .requiredSize(489.98.dp, 468.215.dp)
                        .rotate(87.76f),
                )
            }
            // Figma: 396×397 at x = 177, its top 178 above the frame's bottom edge.
            Image(
                painter = painterResource(R.drawable.bg_balls),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(177.dp, 219.dp)
                    .wrapContentSize(Alignment.BottomStart, unbounded = true)
                    .requiredSize(396.dp, 397.dp),
            )
        }
        content()
    }
}
