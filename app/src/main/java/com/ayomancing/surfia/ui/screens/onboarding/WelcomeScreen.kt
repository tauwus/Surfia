package com.ayomancing.surfia.ui.screens.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * Welcome (Figma 280:1828): blue wave across the top 550dp of the 412×917 frame, the title and
 * pitch below it, and a "Lanjutkan →" link at the bottom right.
 *
 * The wave keeps its 412:550 ratio; on short screens it is cropped from the top (the blue part)
 * so the text and the button always fit.
 */
@Composable
fun WelcomeScreen(onContinue: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(Color.White),
    ) {
        Column(Modifier.fillMaxSize()) {
            // Blue wave; drawn behind the status bar on purpose (edge to edge).
            Image(
                painter = painterResource(R.drawable.welcome_wave),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.BottomCenter,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .aspectRatio(412f / 550f),
            )
            Column(
                modifier = Modifier
                    // Leave room for the button anchored below (36dp tall, 80dp from the bottom).
                    .navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 25.dp, bottom = 132.dp)
                    .widthIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.welcome_title),
                    style = ArimoStyles.heading.copy(lineHeight = 44.sp),
                    color = Color.Black,
                )
                Text(
                    text = stringResource(R.string.welcome_subtitle),
                    style = ArimoStyles.body,
                    color = Color.Black,
                )
            }
        }

        ContinueButton(
            onClick = onContinue,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 39.dp, bottom = 80.dp),
        )
    }
}

/** "Lanjutkan" in blue, then the round blue arrow button; the whole row is tappable. */
@Composable
private fun ContinueButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.welcome_continue),
            style = ArimoStyles.body.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
        )
        // Figma: a 36dp slot whose drawing (circle plus the arrow's tail) spills 10.7dp to the left.
        Box(Modifier.size(36.dp)) {
            Image(
                painter = painterResource(R.drawable.welcome_arrow_button),
                contentDescription = null,
                modifier = Modifier
                    .wrapContentSize(Alignment.CenterEnd, unbounded = true)
                    .requiredSize(46.7278.dp, 36.dp),
            )
        }
    }
}

@Preview(widthDp = 412, heightDp = 917)
@Composable
private fun WelcomeScreenPreview() {
    SurfiaTheme {
        WelcomeScreen(onContinue = {})
    }
}
