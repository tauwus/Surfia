package com.ayomancing.surfia.ui.screens.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * Shown when "Aksesibilitas" is tapped on Perizinan. Android has no dialog for this permission and
 * no public way to open one app's page, so the user gets the steps before Settings opens. It
 * starts with the disclosure of what the service reads and why (the same text Settings shows).
 *
 * [available] false: this build has no accessibility service, so Surfia isn't in the Settings
 * list; the dialog says so and only offers OK.
 */
@Composable
fun AccessibilityGuideDialog(
    available: Boolean,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.perizinan_a11y_title), style = ArimoStyles.title) },
        text = {
            if (available) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // The disclosure comes first: what is read and why, before Settings opens.
                    Text(stringResource(R.string.monitor_service_description), style = ArimoStyles.label)
                    Text(stringResource(R.string.perizinan_a11y_intro), style = ArimoStyles.label)
                    listOf(
                        R.string.perizinan_a11y_step1,
                        R.string.perizinan_a11y_step2,
                        R.string.perizinan_a11y_step3,
                    ).forEachIndexed { i, step ->
                        Text("${i + 1}. ${stringResource(step)}", style = ArimoStyles.label)
                    }
                }
            } else {
                Text(stringResource(R.string.perizinan_a11y_unavailable), style = ArimoStyles.label)
            }
        },
        confirmButton = {
            if (available) {
                TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.perizinan_a11y_open)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_ok)) }
            }
        },
        dismissButton = if (available) {
            { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } }
        } else {
            null
        },
    )
}

@Preview
@Composable
private fun AccessibilityGuideDialogPreview() {
    SurfiaTheme { AccessibilityGuideDialog(available = true, onOpenSettings = {}, onDismiss = {}) }
}

@Preview
@Composable
private fun AccessibilityGuideDialogUnavailablePreview() {
    SurfiaTheme { AccessibilityGuideDialog(available = false, onOpenSettings = {}, onDismiss = {}) }
}
