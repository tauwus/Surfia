package com.ayomancing.surfia.ui.screens.child

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.AppVersionInfo
import com.ayomancing.surfia.ui.components.LogoutButton
import com.ayomancing.surfia.ui.components.SettingDivider
import com.ayomancing.surfia.ui.components.SettingRow
import com.ayomancing.surfia.ui.components.SettingsGroup
import com.ayomancing.surfia.ui.components.TitledBackHeader
import com.ayomancing.surfia.ui.components.settingsText
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * Pengaturan (Figma 456:121): the child device's settings, opened from the gear on the Savior
 * screen while Savior is off. Under the blue header ("Savior" back label): a white card with the
 * child's initial, name and "Perangkat Anak · <age>", the "Informasi & Aktivitas" list (Riwayat,
 * Tentang Surfia), "Akun" with the red outlined "Keluar", and the app version.
 *
 * Keluar signs the parent's account out of this phone, so the caller asks for the parent's
 * password first.
 */
@Composable
fun PengaturanScreen(
    childName: String,
    childAge: String,
    appVersion: String,
    onBack: () -> Unit,
    onOpenRiwayat: () -> Unit,
    onOpenTentang: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(SurfiaTheme.colors.screenBackground),
    ) {
        TitledBackHeader(
            title = stringResource(R.string.pengaturan_title),
            onBack = onBack,
            backLabel = stringResource(R.string.pengaturan_back_label),
            onPrimary = true,
        )
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 15.dp, bottom = 40.dp),
            // Figma: 49dp between the card, the two groups and the version.
            verticalArrangement = Arrangement.spacedBy(49.dp),
        ) {
            ChildCard(name = childName, age = childAge)
            SettingsGroup(heading = stringResource(R.string.pengaturan_info_heading)) {
                SettingRow(
                    icon = R.drawable.pengaturan_ic_clock,
                    title = stringResource(R.string.pengaturan_history),
                    description = stringResource(R.string.pengaturan_history_desc),
                    onClick = onOpenRiwayat,
                )
                SettingDivider()
                SettingRow(
                    icon = R.drawable.ic_info,
                    title = stringResource(R.string.profil_setting_about),
                    description = stringResource(R.string.profil_setting_about_desc),
                    onClick = onOpenTentang,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.pengaturan_account_heading),
                    style = settingsText(16f, FontWeight.SemiBold),
                    color = SurfiaTheme.colors.textStrong,
                )
                LogoutButton(onClick = onLogout)
            }
            AppVersionInfo(appVersion = appVersion, showSampleNote = false)
        }
    }
}

/** White card, 1dp soft border, 15dp corners, 16dp padding: initial avatar, name, role · age. */
@Composable
private fun ChildCard(name: String, age: String) {
    val shape = MaterialTheme.shapes.medium
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White, shape)
            .border(1.dp, SurfiaTheme.colors.dividerSoft, shape)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .background(SurfiaTheme.colors.decoration, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.trim().take(1).uppercase(),
                style = settingsText(18.48f, FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = name,
                style = settingsText(19f, FontWeight.SemiBold),
                color = SurfiaTheme.colors.textStrong,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.pengaturan_child_role, age),
                style = settingsText(12f, FontWeight.SemiBold, lineHeight = 18f),
                color = SurfiaTheme.colors.textMuted,
            )
        }
    }
}

@Preview(name = "Pengaturan", widthDp = 412, heightDp = 917)
@Composable
private fun PengaturanScreenPreview() {
    SurfiaTheme {
        PengaturanScreen(
            childName = "Budi",
            childAge = "6 tahun",
            appVersion = "1.0",
            onBack = {},
            onOpenRiwayat = {},
            onOpenTentang = {},
            onLogout = {},
        )
    }
}
