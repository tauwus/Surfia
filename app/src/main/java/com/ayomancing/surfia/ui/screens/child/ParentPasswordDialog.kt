package com.ayomancing.surfia.ui.screens.child

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.PrimaryButton
import com.ayomancing.surfia.ui.components.SurfiaTextField
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * "Matikan Savior?" on a child's device: only the parent can switch protection off, so it asks
 * for the parent account's password. Stateless apart from the typed password, which stays in
 * memory only (never saved, gone when the dialog closes). While [busy] the button spins and the
 * dialog can't be dismissed.
 */
@Composable
fun ParentPasswordDialog(
    busy: Boolean,
    onConfirm: (password: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !busy, dismissOnClickOutside = !busy),
        containerColor = Color.White,
        title = { Text(stringResource(R.string.savior_password_title), style = ArimoStyles.title, color = Color.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    stringResource(R.string.savior_password_message),
                    style = ArimoStyles.label,
                    color = SurfiaTheme.colors.textMuted,
                )
                SurfiaTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.savior_password_label),
                    isPassword = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (password.isNotEmpty()) onConfirm(password) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDismiss, enabled = !busy) {
                    Text(stringResource(R.string.savior_password_cancel), style = ArimoStyles.label)
                }
                PrimaryButton(
                    text = stringResource(R.string.savior_password_confirm),
                    onClick = { onConfirm(password) },
                    enabled = password.isNotEmpty(),
                    loading = busy,
                    loadingText = stringResource(R.string.savior_password_checking),
                    containerColor = SurfiaTheme.colors.blocked.main,
                    modifier = Modifier.fillMaxWidth(0.55f),
                )
            }
        },
    )
}

@Preview
@Composable
private fun ParentPasswordDialogPreview() {
    SurfiaTheme {
        ParentPasswordDialog(busy = false, onConfirm = {}, onDismiss = {})
    }
}
