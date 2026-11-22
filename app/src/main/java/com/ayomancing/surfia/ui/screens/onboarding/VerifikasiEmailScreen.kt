package com.ayomancing.surfia.ui.screens.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.AuthBackground
import com.ayomancing.surfia.ui.components.AuthCard
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * Verifikasi Email (not in Figma; built like Login). A verification link goes to [email]; the
 * user only has to tap it. There is no "I've verified" button: the caller checks on its own
 * (the link opens the app, and it also checks every few seconds and on return to the app), and
 * this screen shows that it is waiting. While [sending] the resend line shows a spinner; after
 * a send it counts down [resendInSeconds]. [hint] is an optional extra line (demo mode).
 */
@Composable
fun VerifikasiEmailScreen(
    email: String,
    resendInSeconds: Int,
    onResend: () -> Unit,
    onChangeAccount: () -> Unit,
    modifier: Modifier = Modifier,
    sending: Boolean = false,
    hint: String? = null,
) {
    AuthBackground(modifier) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 27.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                AuthCard(contentPadding = PaddingValues(start = 19.dp, end = 19.dp, top = 40.dp, bottom = 36.dp)) {
                    Image(
                        painter = painterResource(R.drawable.ic_logo_shield),
                        contentDescription = null,
                        modifier = Modifier
                            .size(64.dp)
                            .align(Alignment.CenterHorizontally),
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = stringResource(R.string.verify_title),
                        style = ArimoStyles.title,
                        color = Color.Black,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.verify_subtitle),
                        style = ArimoStyles.label,
                        color = SurfiaTheme.colors.textMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = email,
                        style = ArimoStyles.field,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfiaTheme.colors.cardInCard, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.verify_steps),
                        style = ArimoStyles.caption,
                        color = SurfiaTheme.colors.textMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (hint != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = hint,
                            style = ArimoStyles.caption,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(Modifier.height(24.dp))
                    WaitingRow(Modifier.align(Alignment.CenterHorizontally))

                    Spacer(Modifier.height(24.dp))
                    ResendRow(
                        sending = sending,
                        resendInSeconds = resendInSeconds,
                        onResend = onResend,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.verify_change_account),
                        style = ArimoStyles.label,
                        color = SurfiaTheme.colors.textMuted,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clickable(role = Role.Button, onClick = onChangeAccount)
                            .padding(vertical = 4.dp),
                    )
                }
            }
        }
    }
}

/** A small spinner with "Menunggu verifikasi…": the screen moves on by itself. */
@Composable
private fun WaitingRow(modifier: Modifier = Modifier) {
    Row(
        modifier
            .background(SurfiaTheme.colors.cardInCard, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 2.dp,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.verify_waiting),
            style = ArimoStyles.label,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * "Tidak menerima email? Kirim ulang"; "Mengirim…" while [sending]; afterwards the countdown
 * "Kirim ulang link dalam 0:42".
 */
@Composable
private fun ResendRow(sending: Boolean, resendInSeconds: Int, onResend: () -> Unit, modifier: Modifier = Modifier) {
    if (sending) {
        Text(
            text = stringResource(R.string.verify_sending),
            style = ArimoStyles.label,
            color = SurfiaTheme.colors.textMuted,
            modifier = modifier,
        )
    } else if (resendInSeconds > 0) {
        val time = "%d:%02d".format(resendInSeconds / 60, resendInSeconds % 60)
        Text(
            text = stringResource(R.string.verify_resend_wait, time),
            style = ArimoStyles.label,
            color = SurfiaTheme.colors.textMuted,
            modifier = modifier,
        )
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.verify_resend_prompt) + " ", style = ArimoStyles.label, color = Color.Black)
            Text(
                text = stringResource(R.string.verify_resend),
                style = ArimoStyles.label,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(role = Role.Button, onClick = onResend),
            )
        }
    }
}

@Preview(name = "Verifikasi Email", widthDp = 412, heightDp = 917)
@Composable
private fun VerifikasiEmailPreview() {
    SurfiaTheme {
        VerifikasiEmailScreen(
            email = "naruto@gmail.com",
            resendInSeconds = 42,
            onResend = {},
            onChangeAccount = {},
        )
    }
}

@Preview(name = "Verifikasi Email - kirim ulang", widthDp = 412, heightDp = 917)
@Composable
private fun VerifikasiEmailResendPreview() {
    SurfiaTheme {
        VerifikasiEmailScreen(
            email = "naruto@gmail.com",
            resendInSeconds = 0,
            onResend = {},
            onChangeAccount = {},
            hint = "Mode demo: email tidak dikirim",
        )
    }
}
