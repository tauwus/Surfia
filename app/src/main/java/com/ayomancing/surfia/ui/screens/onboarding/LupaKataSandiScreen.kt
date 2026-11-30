package com.ayomancing.surfia.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.AuthFooterLink
import com.ayomancing.surfia.ui.components.PrimaryButton
import com.ayomancing.surfia.ui.components.SurfiaTextField
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * Lupa Kata Sandi (not in Figma; built like Login), its own screen opened from Login's
 * "Lupa kata sandi?". Two states:
 * - **form** ([sentTo] null): the email field and "Kirim Link", which shows a spinner while
 *   [sending];
 * - **sent**: where the link went, what to do with it, "Kembali ke Masuk", a resend with a
 *   countdown ([resendInSeconds]) and "Ganti email" to fix a typo.
 *
 * Stateless: every value comes from the caller.
 */
@Composable
fun LupaKataSandiScreen(
    email: String,
    onEmailChange: (String) -> Unit,
    sending: Boolean,
    sentTo: String?,
    resendInSeconds: Int,
    onSend: () -> Unit,
    onChangeEmail: () -> Unit,
    onBackToLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthPage(modifier) {
        AnimatedContent(
            targetState = sentTo,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "LupaKataSandi",
        ) { sent ->
            Column(Modifier.fillMaxWidth()) {
                if (sent == null) {
                    ForgotForm(email, onEmailChange, sending, onSend, onBackToLogin)
                } else {
                    ForgotSent(sent, sending, resendInSeconds, onSend, onChangeEmail, onBackToLogin)
                }
            }
        }
    }
}

@Composable
private fun ForgotForm(
    email: String,
    onEmailChange: (String) -> Unit,
    sending: Boolean,
    onSend: () -> Unit,
    onBackToLogin: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        AuthPageHeader(
            title = stringResource(R.string.forgot_title),
            subtitle = stringResource(R.string.forgot_subtitle),
        )
        Spacer(Modifier.height(28.dp))
        SurfiaTextField(
            value = email,
            onValueChange = onEmailChange,
            label = stringResource(R.string.forgot_email_label),
            labelStyle = ArimoStyles.caption,
            enabled = !sending,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(28.dp))
        PrimaryButton(
            text = stringResource(R.string.forgot_send),
            onClick = onSend,
            loading = sending,
            loadingText = stringResource(R.string.forgot_sending),
        )
        Spacer(Modifier.height(28.dp))
        AuthFooterLink(
            prompt = stringResource(R.string.forgot_remembered_prompt),
            action = stringResource(R.string.forgot_login),
            onClick = { if (!sending) onBackToLogin() },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun ForgotSent(
    sentTo: String,
    sending: Boolean,
    resendInSeconds: Int,
    onResend: () -> Unit,
    onChangeEmail: () -> Unit,
    onBackToLogin: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        AuthPageHeader(
            title = stringResource(R.string.forgot_sent_title),
            subtitle = stringResource(R.string.forgot_sent_subtitle),
        )
        Spacer(Modifier.height(12.dp))
        EmailPill(sentTo)
        Spacer(Modifier.height(12.dp))
        AuthNote(stringResource(R.string.forgot_sent_steps))
        Spacer(Modifier.height(28.dp))
        PrimaryButton(text = stringResource(R.string.forgot_back_to_login), onClick = onBackToLogin)
        Spacer(Modifier.height(24.dp))
        ResendLine(
            sending = sending,
            resendInSeconds = resendInSeconds,
            onResend = onResend,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.forgot_change_email),
            style = ArimoStyles.label,
            color = SurfiaTheme.colors.textMuted,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clickable(enabled = !sending, role = Role.Button, onClick = onChangeEmail)
                .padding(vertical = 4.dp),
        )
    }
}

@Composable
private fun ResendLine(sending: Boolean, resendInSeconds: Int, onResend: () -> Unit, modifier: Modifier = Modifier) {
    when {
        sending -> Text(
            text = stringResource(R.string.forgot_sending),
            style = ArimoStyles.label,
            color = SurfiaTheme.colors.textMuted,
            modifier = modifier,
        )
        resendInSeconds > 0 -> Text(
            text = stringResource(R.string.forgot_resend_wait, "%d:%02d".format(resendInSeconds / 60, resendInSeconds % 60)),
            style = ArimoStyles.label,
            color = SurfiaTheme.colors.textMuted,
            modifier = modifier,
        )
        else -> Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.forgot_resend_prompt) + " ", style = ArimoStyles.label, color = Color.Black)
            Text(
                text = stringResource(R.string.forgot_resend),
                style = ArimoStyles.label,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(role = Role.Button, onClick = onResend),
            )
        }
    }
}

@Preview(name = "Lupa Kata Sandi", widthDp = 412, heightDp = 917)
@Composable
private fun LupaKataSandiPreview() {
    SurfiaTheme {
        LupaKataSandiScreen(
            email = "naruto@gmail.com",
            onEmailChange = {},
            sending = false,
            sentTo = null,
            resendInSeconds = 0,
            onSend = {},
            onChangeEmail = {},
            onBackToLogin = {},
        )
    }
}

@Preview(name = "Lupa Kata Sandi - terkirim", widthDp = 412, heightDp = 917)
@Composable
private fun LupaKataSandiSentPreview() {
    SurfiaTheme {
        LupaKataSandiScreen(
            email = "naruto@gmail.com",
            onEmailChange = {},
            sending = false,
            sentTo = "naruto@gmail.com",
            resendInSeconds = 42,
            onSend = {},
            onChangeEmail = {},
            onBackToLogin = {},
        )
    }
}
