package com.ayomancing.surfia.ui.screens.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.SmallCheckbox
import com.ayomancing.surfia.ui.components.AuthBackground
import com.ayomancing.surfia.ui.components.AuthCard
import com.ayomancing.surfia.ui.components.AuthFooterLink
import com.ayomancing.surfia.ui.components.PrimaryButton
import com.ayomancing.surfia.ui.components.SurfiaTextField
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/** What the user has typed on the Login screen. */
data class LoginForm(
    val email: String = "",
    val password: String = "",
    val rememberMe: Boolean = false,
)

/**
 * Login (Figma 280:1668, and 280:2184 with "Ingat Saya" ticked): the auth background with a
 * white card holding the logo, email and password fields, "Ingat Saya" / "Lupa kata sandi?",
 * the "Masuk" button and the "Belum punya akun? Daftar" link.
 *
 * The card is centered vertically (Figma: 525dp card at y = 196 on a 917dp frame) and the
 * whole form scrolls when the keyboard or a short screen leaves too little room.
 *
 * Stateless: while [busy] (signing in) the button shows a spinner and the form is locked.
 * "Lupa kata sandi?" opens its own screen ([onForgotPassword]).
 */
@Composable
fun LoginScreen(
    form: LoginForm,
    onFormChange: (LoginForm) -> Unit,
    onLogin: () -> Unit,
    onForgotPassword: () -> Unit,
    onRegister: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
) {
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
                LoginCard(
                    form = form,
                    onFormChange = onFormChange,
                    onLogin = onLogin,
                    onForgotPassword = onForgotPassword,
                    onRegister = onRegister,
                    busy = busy,
                )
            }
        }
    }
}

@Composable
private fun LoginCard(
    form: LoginForm,
    onFormChange: (LoginForm) -> Unit,
    onLogin: () -> Unit,
    onForgotPassword: () -> Unit,
    onRegister: () -> Unit,
    busy: Boolean,
) {
    AuthCard(
        contentPadding = PaddingValues(start = 19.dp, end = 19.dp, top = 45.dp, bottom = 40.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.ic_logo_shield),
            contentDescription = null,
            modifier = Modifier
                .size(70.dp)
                .align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(25.dp))
        // ArimoStyles.button is Arimo bold 18 with Figma's "normal" line height.
        Text(
            text = stringResource(R.string.login_brand),
            style = ArimoStyles.button,
            color = Color.Black,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = stringResource(R.string.login_subtitle),
            style = ArimoStyles.caption,
            color = Color.Black,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )

        Spacer(Modifier.height(40.dp))
        SurfiaTextField(
            value = form.email,
            onValueChange = { onFormChange(form.copy(email = it)) },
            label = stringResource(R.string.login_email_label),
            labelStyle = ArimoStyles.caption,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        SurfiaTextField(
            value = form.password,
            onValueChange = { onFormChange(form.copy(password = it)) },
            label = stringResource(R.string.login_password_label),
            labelStyle = ArimoStyles.caption,
            isPassword = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onLogin() }),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RememberMeRow(
                checked = form.rememberMe,
                onCheckedChange = { onFormChange(form.copy(rememberMe = it)) },
            )
            Text(
                text = stringResource(R.string.login_forgot_password),
                style = ArimoStyles.caption,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable(enabled = !busy, role = Role.Button, onClick = onForgotPassword)
                    .padding(vertical = 4.dp),
            )
        }

        Spacer(Modifier.height(30.dp))
        PrimaryButton(
            text = stringResource(R.string.login_submit),
            onClick = onLogin,
            loading = busy,
            loadingText = stringResource(R.string.login_submitting),
        )

        Spacer(Modifier.height(30.dp))
        AuthFooterLink(
            prompt = stringResource(R.string.login_footer_prompt),
            action = stringResource(R.string.login_footer_action),
            onClick = { if (!busy) onRegister() },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

/** "Ingat Saya": the shared checkbox with an 11dp gap to its label, as in Figma. */
@Composable
private fun RememberMeRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmallCheckbox(checked)
        Text(
            text = stringResource(R.string.login_remember_me),
            style = ArimoStyles.caption,
            color = Color.Black,
        )
    }
}

private val PreviewForm = LoginForm(email = "naruto@gmail.com", password = "naruto1234")

@Preview(name = "Login", widthDp = 412, heightDp = 917)
@Composable
private fun LoginScreenPreview() {
    SurfiaTheme {
        LoginScreen(
            form = PreviewForm,
            onFormChange = {},
            onLogin = {},
            onForgotPassword = {},
            onRegister = {},
        )
    }
}

@Preview(name = "Login - sedang masuk", widthDp = 412, heightDp = 917)
@Composable
private fun LoginScreenBusyPreview() {
    SurfiaTheme {
        LoginScreen(
            form = PreviewForm,
            onFormChange = {},
            onLogin = {},
            onForgotPassword = {},
            onRegister = {},
            busy = true,
        )
    }
}

@Preview(name = "Login - Ingat Saya", widthDp = 412, heightDp = 917)
@Composable
private fun LoginScreenRememberMePreview() {
    SurfiaTheme {
        LoginScreen(
            form = PreviewForm.copy(rememberMe = true),
            onFormChange = {},
            onLogin = {},
            onForgotPassword = {},
            onRegister = {},
        )
    }
}
