package com.ayomancing.surfia.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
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

/** What the user has typed on the Register screen. */
data class RegisterForm(
    val fullName: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val acceptedTerms: Boolean = false,
)

/**
 * Register (Figma `280:1744` terms unticked, `280:2264` terms ticked): the white auth card,
 * vertically centred on the light-blue auth background, with the four fields, the terms
 * checkbox, "Daftar Sekarang" and the "Sudah punya akun? Masuk" link.
 *
 * Stateless: the caller owns [form] and validates it in [onRegister]; while [busy] the button
 * shows a spinner and the form is locked. The card scrolls when the keyboard or a short screen
 * leaves too little room.
 */
@Composable
fun RegisterScreen(
    form: RegisterForm,
    onFormChange: (RegisterForm) -> Unit,
    onRegister: () -> Unit,
    onLogin: () -> Unit,
    onTermsClick: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
) {
    AuthBackground(modifier) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 27.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                RegisterCard(
                    form = form,
                    onFormChange = onFormChange,
                    onRegister = onRegister,
                    onLogin = onLogin,
                    onTermsClick = onTermsClick,
                    busy = busy,
                )
            }
        }
    }
}

@Composable
private fun RegisterCard(
    form: RegisterForm,
    onFormChange: (RegisterForm) -> Unit,
    onRegister: () -> Unit,
    onLogin: () -> Unit,
    onTermsClick: () -> Unit,
    busy: Boolean,
) {
    // Figma: 358×590 card, 40dp top/bottom and 19dp side padding (AuthCard's defaults).
    AuthCard(contentPadding = PaddingValues(horizontal = 19.dp, vertical = 40.dp)) {
        Text(
            text = stringResource(R.string.register_title),
            style = ArimoStyles.title,
            color = Color.Black,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(40.dp))

        SurfiaTextField(
            value = form.fullName,
            onValueChange = { onFormChange(form.copy(fullName = it)) },
            label = stringResource(R.string.register_full_name),
            enabled = !busy,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Next,
            ),
        )
        Spacer(Modifier.height(20.dp))
        SurfiaTextField(
            value = form.email,
            onValueChange = { onFormChange(form.copy(email = it)) },
            label = stringResource(R.string.register_email),
            enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        )
        Spacer(Modifier.height(20.dp))
        SurfiaTextField(
            value = form.password,
            onValueChange = { onFormChange(form.copy(password = it)) },
            label = stringResource(R.string.register_password),
            enabled = !busy,
            isPassword = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
        )
        Spacer(Modifier.height(20.dp))
        SurfiaTextField(
            value = form.confirmPassword,
            onValueChange = { onFormChange(form.copy(confirmPassword = it)) },
            label = stringResource(R.string.register_confirm_password),
            enabled = !busy,
            isPassword = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onRegister() }),
        )
        Spacer(Modifier.height(10.dp))

        TermsRow(
            checked = form.acceptedTerms,
            onCheckedChange = { if (!busy) onFormChange(form.copy(acceptedTerms = it)) },
            onTermsClick = onTermsClick,
        )
        // Figma: the terms text starts at y = 578 and the button at y = 630.
        Spacer(Modifier.height(29.dp))

        PrimaryButton(
            text = stringResource(R.string.register_submit),
            onClick = onRegister,
            loading = busy,
            loadingText = stringResource(R.string.register_submitting),
        )
        Spacer(Modifier.height(30.dp))

        AuthFooterLink(
            prompt = stringResource(R.string.register_have_account),
            action = stringResource(R.string.register_login),
            onClick = { if (!busy) onLogin() },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

/**
 * "Saya menyetujui **Ketentuan Layanan & Kebijakan Privasi** Perlindungan Anak Surfia." with its
 * checkbox. The row toggles the checkbox; the bold blue part opens the terms instead.
 */
@Composable
private fun TermsRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onTermsClick: () -> Unit,
) {
    val prefix = stringResource(R.string.register_terms_prefix)
    val link = stringResource(R.string.register_terms_link)
    val suffix = stringResource(R.string.register_terms_suffix)
    val linkStyle = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    val text = buildAnnotatedString {
        append(prefix)
        append(' ')
        withLink(LinkAnnotation.Clickable(tag = "terms", linkInteractionListener = { onTermsClick() })) {
            withStyle(linkStyle) { append(link) }
        }
        append(' ')
        append(suffix)
    }

    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        SmallCheckbox(checked)
        Text(text = text, style = ArimoStyles.caption, color = Color.Black)
    }
}

private val SampleForm = RegisterForm(
    fullName = "Naruto Uzumaki",
    email = "naruto@gmail.com",
    password = "rahasia123",
    confirmPassword = "rahasia123",
)

@Preview(name = "Register (280:1744)", widthDp = 412, heightDp = 917)
@Composable
private fun RegisterScreenPreview() {
    SurfiaTheme {
        RegisterScreen(
            form = SampleForm,
            onFormChange = {},
            onRegister = {},
            onLogin = {},
            onTermsClick = {},
        )
    }
}

@Preview(name = "Register, terms accepted (280:2264)", widthDp = 412, heightDp = 917)
@Composable
private fun RegisterScreenAcceptedPreview() {
    SurfiaTheme {
        RegisterScreen(
            form = SampleForm.copy(acceptedTerms = true),
            onFormChange = {},
            onRegister = {},
            onLogin = {},
            onTermsClick = {},
        )
    }
}
