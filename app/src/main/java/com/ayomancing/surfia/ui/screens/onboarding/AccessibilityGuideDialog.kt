package com.ayomancing.surfia.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

// Dot colors for the disclosure sections.
private val DoColor = Color(0xFF1E40AF) // what Surfia checks — Surfia blue
private val WhyColor = Color(0xFF2E7D32) // why — green
private val NotColor = Color(0xFF64748B) // what it does not do — neutral

/**
 * The consent/disclosure shown when "Aksesibilitas" is tapped on Perizinan. Android has no dialog
 * for this permission and no public way to open one app's page, so the user reads what the service
 * does — and does not do — before Settings opens. It mirrors the text Settings shows
 * (monitor_service_description), laid out in sections so it is easy to read.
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
            if (available) DisclosureBody() else Text(
                stringResource(R.string.perizinan_a11y_unavailable),
                style = ArimoStyles.label,
            )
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

@Composable
private fun DisclosureBody() {
    Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.perizinan_a11y_lead), style = ArimoStyles.label)

        Section(
            color = DoColor,
            title = stringResource(R.string.perizinan_a11y_do_title),
            lines = listOf(
                stringResource(R.string.perizinan_a11y_do_browser),
                stringResource(R.string.perizinan_a11y_do_app),
                stringResource(R.string.perizinan_a11y_do_usage),
            ),
        )
        Section(
            color = WhyColor,
            title = stringResource(R.string.perizinan_a11y_why_title),
            lines = listOf(
                stringResource(R.string.perizinan_a11y_why_check),
                stringResource(R.string.perizinan_a11y_why_block),
                stringResource(R.string.perizinan_a11y_why_apps),
            ),
        )
        Section(
            color = NotColor,
            title = stringResource(R.string.perizinan_a11y_not_title),
            lines = listOf(
                stringResource(R.string.perizinan_a11y_not_input),
                stringResource(R.string.perizinan_a11y_not_audio),
            ),
        )

        // The control note sits in a soft card so it reads as reassurance, not a step.
        Box(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(SurfiaTheme.colors.decoration)
                .padding(12.dp),
        ) {
            Text(stringResource(R.string.perizinan_a11y_control), style = ArimoStyles.label)
        }

        StepsSection()
    }
}

@Composable
private fun Section(color: Color, title: String, lines: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = ArimoStyles.label.copy(fontWeight = FontWeight.Bold))
        lines.forEach { line -> Bullet(color, line) }
    }
}

@Composable
private fun Bullet(color: Color, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 6.dp, end = 10.dp)
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(text, style = ArimoStyles.label, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun StepsSection() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.perizinan_a11y_steps_title),
            style = ArimoStyles.label.copy(fontWeight = FontWeight.Bold),
        )
        listOf(
            R.string.perizinan_a11y_step1,
            R.string.perizinan_a11y_step2,
            R.string.perizinan_a11y_step3,
        ).forEachIndexed { index, step ->
            Text("${index + 1}. ${stringResource(step)}", style = ArimoStyles.label)
        }
    }
}

@Preview(widthDp = 360, heightDp = 760)
@Composable
private fun AccessibilityGuideDialogPreview() {
    SurfiaTheme { AccessibilityGuideDialog(available = true, onOpenSettings = {}, onDismiss = {}) }
}

@Preview
@Composable
private fun AccessibilityGuideDialogUnavailablePreview() {
    SurfiaTheme { AccessibilityGuideDialog(available = false, onOpenSettings = {}, onDismiss = {}) }
}
