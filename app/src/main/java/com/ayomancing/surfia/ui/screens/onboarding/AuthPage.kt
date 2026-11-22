package com.ayomancing.surfia.ui.screens.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.AuthBackground
import com.ayomancing.surfia.ui.components.AuthCard
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/*
 * Building blocks of the smaller account screens (Lupa Kata Sandi, Atur Ulang Kata Sandi), so
 * they look like Login and Verifikasi Email: the auth background, a centred white card that
 * scrolls when the keyboard is up, the shield logo, a title and a muted subtitle.
 */

/** The auth background with one centred [AuthCard]; scrolls with the keyboard up. */
@Composable
internal fun AuthPage(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    AuthBackground(modifier) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding(),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 27.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                AuthCard(
                    contentPadding = PaddingValues(start = 19.dp, end = 19.dp, top = 40.dp, bottom = 36.dp),
                    content = content,
                )
            }
        }
    }
}

/** Logo, title and subtitle at the top of an [AuthPage]. */
@Composable
internal fun ColumnScope.AuthPageHeader(title: String, subtitle: String) {
    Image(
        painter = painterResource(R.drawable.ic_logo_shield),
        contentDescription = null,
        modifier = Modifier
            .size(64.dp)
            .align(Alignment.CenterHorizontally),
    )
    Spacer(Modifier.height(20.dp))
    Text(
        text = title,
        style = ArimoStyles.title,
        color = Color.Black,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = subtitle,
        style = ArimoStyles.label,
        color = SurfiaTheme.colors.textMuted,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** An email address in a light pill, as on Verifikasi Email. */
@Composable
internal fun EmailPill(email: String, modifier: Modifier = Modifier) {
    Text(
        text = email,
        style = ArimoStyles.field,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .background(SurfiaTheme.colors.cardInCard, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

/** Small muted text, centred. */
@Composable
internal fun AuthNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = ArimoStyles.caption,
        color = SurfiaTheme.colors.textMuted,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth(),
    )
}
