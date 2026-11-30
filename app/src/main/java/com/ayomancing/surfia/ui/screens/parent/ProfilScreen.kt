package com.ayomancing.surfia.ui.screens.parent

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.AppVersionInfo
import com.ayomancing.surfia.ui.components.LogoutButton
import com.ayomancing.surfia.ui.components.PrimaryButton
import com.ayomancing.surfia.ui.components.SettingDivider
import com.ayomancing.surfia.ui.components.SettingRow
import com.ayomancing.surfia.ui.components.SettingsGroup
import com.ayomancing.surfia.ui.components.settingsText
import com.ayomancing.surfia.ui.components.SurfiaBottomNav
import com.ayomancing.surfia.ui.components.SurfiaTab
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/** The signed-in parent, shown on the Profil account card. */
data class ParentProfile(
    val name: String,
    val email: String,
    val phone: String,
    val childCount: Int,
)

/**
 * The rows of the Profil lists, top to bottom: "Pengaturan akun" first, then the [other] rows
 * under "Lainnya".
 */
enum class ProfilSetting(
    @param:DrawableRes val icon: Int,
    @param:StringRes val title: Int,
    @param:StringRes val description: Int,
    val other: Boolean = false,
) {
    IzinBlokir(R.drawable.profil_ic_shield_check, R.string.profil_setting_izin_blokir, R.string.profil_setting_izin_blokir_desc),
    Notifikasi(R.drawable.ic_bell, R.string.profil_setting_notifikasi, R.string.profil_setting_notifikasi_desc),
    UbahKataSandi(R.drawable.profil_ic_lock, R.string.profil_setting_password, R.string.profil_setting_password_desc),
    PusatBantuan(R.drawable.profil_ic_help, R.string.profil_setting_help, R.string.profil_setting_help_desc, other = true),
    TentangSurfia(R.drawable.ic_info, R.string.profil_setting_about, R.string.profil_setting_about_desc, other = true),
}

/** Figma sets this screen in Rubik; the app uses Inter at the same size and weight. */
private fun inter(size: Float, weight: FontWeight, lineHeight: Float? = null) = settingsText(size, weight, lineHeight)

/**
 * Profil (Figma 280:833): the parent's account and settings tab. On the grey background: a
 * big "Profil" title and subtitle, a white account card (initial avatar, name, children
 * count, email, phone, "Edit Profil"), the "Pengaturan akun" list of three outlined rows, the
 * "Lainnya" list (Pusat bantuan, Tentang Surfia), a red outlined "Keluar" button and the app version, all scrolling above [SurfiaBottomNav].
 *
 * @param notificationsEnabled shows the green "Aktif" on the Notifikasi row when true.
 * @param appVersion shown as "Surfia · Versi <appVersion>" at the bottom.
 * @param showSampleNote shows Figma's "Informasi akun di atas adalah contoh." line under the
 *   version; it reads as a design placeholder, so it is off by default.
 */
@Composable
fun ProfilScreen(
    profile: ParentProfile,
    onEditProfile: () -> Unit,
    onSettingClick: (ProfilSetting) -> Unit,
    onLogout: () -> Unit,
    onTabSelect: (SurfiaTab) -> Unit,
    modifier: Modifier = Modifier,
    notificationsEnabled: Boolean = true,
    appVersion: String = "1.0.0",
    showSampleNote: Boolean = false,
) {
    // Figma puts the title 59dp from the top; keep it clear of a taller status bar.
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Column(
        modifier
            .fillMaxSize()
            .background(SurfiaTheme.colors.screenBackground),
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = max(59.dp, statusBarTop + 24.dp), bottom = 20.dp),
        ) {
            ProfilHeader()
            Spacer(Modifier.height(58.dp))
            AccountCard(profile = profile, onEditProfile = onEditProfile)
            Spacer(Modifier.height(16.dp))
            SettingsSection(
                heading = stringResource(R.string.profil_settings_heading),
                settings = ProfilSetting.entries.filterNot { it.other },
                dividers = true,
                notificationsEnabled = notificationsEnabled,
                onSettingClick = onSettingClick,
            )
            Spacer(Modifier.height(16.dp))
            SettingsSection(
                heading = stringResource(R.string.profil_other_heading),
                settings = ProfilSetting.entries.filter { it.other },
                // Figma 448:124 has no line between the two "Lainnya" rows.
                dividers = false,
                notificationsEnabled = notificationsEnabled,
                onSettingClick = onSettingClick,
            )
            Spacer(Modifier.height(16.dp))
            LogoutButton(onClick = onLogout)
            Spacer(Modifier.height(16.dp))
            AppVersionInfo(appVersion = appVersion, showSampleNote = showSampleNote)
        }
        SurfiaBottomNav(selected = SurfiaTab.Profil, onSelect = onTabSelect)
    }
}

@Composable
private fun ProfilHeader() {
    val color = SurfiaTheme.colors.textStrong
    Text(
        text = stringResource(R.string.profil_title),
        style = inter(36f, FontWeight.SemiBold, lineHeight = 44f),
        color = color,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.profil_subtitle),
        style = inter(14f, FontWeight.Normal, lineHeight = 20f),
        color = color,
    )
}

/** White card, 1dp soft border, 15dp corners, 16dp padding, 12dp between its three parts. */
@Composable
private fun AccountCard(profile: ParentProfile, onEditProfile: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.White, shape)
            .border(1.dp, SurfiaTheme.colors.dividerSoft, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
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
                    text = profile.name.trim().take(1).uppercase(),
                    style = inter(18.48f, FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = profile.name,
                    style = inter(19f, FontWeight.SemiBold),
                    color = SurfiaTheme.colors.textStrong,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.profil_role_children, profile.childCount),
                    style = inter(12f, FontWeight.SemiBold, lineHeight = 18f),
                    color = SurfiaTheme.colors.textMuted,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ContactLine(R.drawable.profil_ic_email, R.string.profil_email_label, profile.email)
            ContactLine(R.drawable.profil_ic_phone, R.string.profil_phone_label, profile.phone)
        }
        PrimaryButton(
            text = stringResource(R.string.profil_edit),
            onClick = onEditProfile,
            height = 52.dp,
            shape = MaterialTheme.shapes.small,
            textStyle = inter(18f, FontWeight.SemiBold, lineHeight = 28f),
        )
    }
}

/** A 16dp dark icon (color kept from Figma) and a muted 13sp value, 10dp apart. */
@Composable
private fun ContactLine(@DrawableRes icon: Int, @StringRes label: Int, value: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(icon),
            contentDescription = stringResource(label),
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = value,
            style = inter(13f, FontWeight.Normal),
            color = SurfiaTheme.colors.textMuted,
        )
    }
}

/** One outlined list of [settings] under [heading]. */
@Composable
private fun SettingsSection(
    heading: String,
    settings: List<ProfilSetting>,
    dividers: Boolean,
    notificationsEnabled: Boolean,
    onSettingClick: (ProfilSetting) -> Unit,
) {
    SettingsGroup(heading = heading) {
        settings.forEachIndexed { index, setting ->
            if (dividers && index > 0) SettingDivider()
            SettingRow(
                icon = setting.icon,
                title = stringResource(setting.title),
                description = stringResource(setting.description),
                status = if (setting == ProfilSetting.Notifikasi && notificationsEnabled) {
                    stringResource(R.string.profil_setting_notifikasi_on)
                } else {
                    null
                },
                onClick = { onSettingClick(setting) },
            )
        }
    }
}

private val SampleProfile = ParentProfile(
    name = "Naruto",
    email = "naruto@gmail.com",
    phone = "+62 812 0000 1234",
    childCount = 2,
)

@Preview(name = "Profil", widthDp = 412, heightDp = 917)
@Composable
private fun ProfilScreenPreview() {
    SurfiaTheme {
        ProfilScreen(
            profile = SampleProfile,
            onEditProfile = {},
            onSettingClick = {},
            onLogout = {},
            onTabSelect = {},
            showSampleNote = true,
        )
    }
}
