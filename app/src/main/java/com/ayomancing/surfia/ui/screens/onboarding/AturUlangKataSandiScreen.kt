package com.ayomancing.surfia.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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

/** What Atur Ulang Kata Sandi shows; see [AturUlangKataSandiScreen]. */
sealed interface ResetPasswordStep {
    data object Checking : ResetPasswordStep
    data class Form(val email: String) : ResetPasswordStep
    data class Invalid(val message: String) : ResetPasswordStep
    data class Done(val email: String) : ResetPasswordStep
}

/**
 * Atur Ulang Kata Sandi (not in Figma; built like Login), opened by the link in the reset
 * email, inside the app. Steps:
 * - **Checking** the link;
 * - **Form**: the account's email, new password twice, "Simpan Kata Sandi" (spinner while
 *   [saving]);
 * - **Invalid**: the link was used or expired → "Minta Link Baru";
 * - **Done** → "Masuk".
 *
 * Stateless: every value comes from the caller.
 */
@Composable
fun AturUlangKataSandiScreen(
    step: ResetPasswordStep,
    password: String,
    confirmPassword: String,
    saving: Boolean,
    onPasswordChange: (String) -> Unit,
    onConfirmChange: (String) -> Unit,
    onSave: () -> Unit,
    onRequestNewLink: () -> Unit,
    onLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthPage(modifier) {
        AnimatedContent(
            targetState = step,
            contentKey = { it::class },
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "AturUlangKataSandi",
        ) { current ->
            Column(Modifier.fillMaxWidth()) {
                when (current) {
                    ResetPasswordStep.Checking -> Checking()
                    is ResetPasswordStep.Form -> ResetForm(
                        email = current.email,
                        password = password,
                        confirmPassword = confirmPassword,
                        saving = saving,
                        onPasswordChange = onPasswordChange,
                        onConfirmChange = onConfirmChange,
                        onSave = onSave,
                    )
                    is ResetPasswordStep.Invalid -> {
                        AuthPageHeader(title = stringResource(R.string.reset_invalid_title), subtitle = current.message)
                        Spacer(Modifier.height(28.dp))
                        PrimaryButton(text = stringResource(R.string.reset_request_new), onClick = onRequestNewLink)
                        Spacer(Modifier.height(24.dp))
                        AuthFooterLink(
                            prompt = stringResource(R.string.forgot_remembered_prompt),
                            action = stringResource(R.string.forgot_login),
                            onClick = onLogin,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                    is ResetPasswordStep.Done -> {
                        AuthPageHeader(
                            title = stringResource(R.string.reset_done_title),
                            subtitle = stringResource(R.string.reset_done_subtitle),
                        )
                        Spacer(Modifier.height(12.dp))
                        EmailPill(current.email)
                        Spacer(Modifier.height(28.dp))
                        PrimaryButton(text = stringResource(R.string.reset_done_login), onClick = onLogin)
                    }
                }
            }
        }
    }
}

@Composable
private fun Checking() {
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(Modifier.size(32.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp)
        Spacer(Modifier.height(16.dp))
        AuthNote(stringResource(R.string.reset_checking))
    }
}

@Composable
private fun ColumnScope.ResetForm(
    email: String,
    password: String,
    confirmPassword: String,
    saving: Boolean,
    onPasswordChange: (String) -> Unit,
    onConfirmChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    AuthPageHeader(title = stringResource(R.string.reset_title), subtitle = stringResource(R.string.reset_subtitle))
    Spacer(Modifier.height(12.dp))
    EmailPill(email)
    Spacer(Modifier.height(24.dp))
    SurfiaTextField(
        value = password,
        onValueChange = onPasswordChange,
        label = stringResource(R.string.reset_password),
        labelStyle = ArimoStyles.caption,
        isPassword = true,
        enabled = !saving,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(16.dp))
    SurfiaTextField(
        value = confirmPassword,
        onValueChange = onConfirmChange,
        label = stringResource(R.string.reset_confirm),
        labelStyle = ArimoStyles.caption,
        isPassword = true,
        enabled = !saving,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSave() }),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    AuthNote(stringResource(R.string.reset_rule))
    Spacer(Modifier.height(24.dp))
    PrimaryButton(
        text = stringResource(R.string.reset_save),
        onClick = onSave,
        loading = saving,
        loadingText = stringResource(R.string.reset_saving),
    )
}

@Preview(name = "Atur Ulang Kata Sandi", widthDp = 412, heightDp = 917)
@Composable
private fun AturUlangKataSandiPreview() {
    SurfiaTheme {
        AturUlangKataSandiScreen(
            step = ResetPasswordStep.Form("naruto@gmail.com"),
            password = "rahasia1",
            confirmPassword = "rahasia1",
            saving = false,
            onPasswordChange = {},
            onConfirmChange = {},
            onSave = {},
            onRequestNewLink = {},
            onLogin = {},
        )
    }
}

@Preview(name = "Atur Ulang Kata Sandi - link tidak berlaku", widthDp = 412, heightDp = 917)
@Composable
private fun AturUlangKataSandiInvalidPreview() {
    SurfiaTheme {
        AturUlangKataSandiScreen(
            step = ResetPasswordStep.Invalid("Link atur ulang kata sandi sudah dipakai atau kedaluwarsa. Minta link baru."),
            password = "",
            confirmPassword = "",
            saving = false,
            onPasswordChange = {},
            onConfirmChange = {},
            onSave = {},
            onRequestNewLink = {},
            onLogin = {},
        )
    }
}
