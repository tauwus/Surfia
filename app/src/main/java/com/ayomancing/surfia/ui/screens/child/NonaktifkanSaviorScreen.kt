package com.ayomancing.surfia.ui.screens.child

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * Nonaktifkan "Savior" (Figma 280:1304): the child's phone with protection on. Tapping the
 * glowing power button turns Savior off. The layout lives in [SaviorScreen].
 */
@Composable
fun NonaktifkanSaviorScreen(onDeactivate: () -> Unit, modifier: Modifier = Modifier) =
    SaviorScreen(isActive = true, onToggle = onDeactivate, modifier = modifier)

@Preview(name = "Nonaktifkan Savior", widthDp = 412, heightDp = 917)
@Composable
private fun NonaktifkanSaviorScreenPreview() {
    SurfiaTheme {
        NonaktifkanSaviorScreen(onDeactivate = {})
    }
}
