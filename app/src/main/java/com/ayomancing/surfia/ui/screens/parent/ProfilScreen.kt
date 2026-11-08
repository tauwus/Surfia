package com.ayomancing.surfia.ui.screens.parent

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.PrimaryButton
import com.ayomancing.surfia.ui.components.SurfiaBottomNav
import com.ayomancing.surfia.ui.components.SurfiaTab
import com.ayomancing.surfia.ui.theme.InterFamily
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/** The signed-in parent, shown on the Profil account card. */
data class ParentProfile(
    val name: String,
    val email: String,
    val phone: String,
    val childCount: Int,
)

/** The rows of the "Pengaturan akun" list, top to bottom. */
enum class ProfilSetting(
    @param:DrawableRes val icon: Int,
    @param:StringRes val title: Int,
    @param:StringRes val description: Int,
) {
    IzinBlokir(R.drawable.profil_ic_shield_check, R.string.profil_setting_izin_blokir, R.string.profil_setting_izin_blokir_desc),
    Notifikasi(R.drawable.ic_bell, R.string.profil_setting_notifikasi, R.string.profil_setting_notifikasi_desc),
    UbahKataSandi(R.drawable.profil_ic_lock, R.string.profil_setting_password, R.string.profil_setting_password_desc),
    PusatBantuan(R.drawable.profil_ic_help, R.string.profil_setting_help, R.string.profil_setting_help_desc),
}

// Colors Figma uses on this screen that the theme has no token for.
private val ProfilActiveGreen = Color(0xFF28705A)  // "Aktif" next to Notifikasi
private val ProfilLogoutBorder = Color(0xFFFF8383) // outline of "Keluar"
private val ProfilLogoutText = Color(0xFFB94750)   // "Keluar" text (the icon has it baked in)

/** Figma sets this screen in Rubik; the app uses Inter at the same size and weight. */
private fun inter(size: Float, weight: FontWeight, lineHeight: Float? = null) = TextStyle(
    fontFamily = InterFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight?.sp ?: TextUnit.Unspecified,
)

/**
 * Profil (Figma 280:833): the parent's account and settings tab. On the grey background: a
 * big "Profil" title and subtitle, a white account card (initial avatar, name, children
 * count, email, phone, "Edit Profil"), the "Pengaturan akun" list of four outlined rows, a red
 * outlined "Keluar" button and the app version, all scrolling above [SurfiaBottomNav].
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
            SettingsSection(notificationsEnabled = notificationsEnabled, onSettingClick = onSettingClick)
            Spacer(Modifier.height(16.dp))
            LogoutButton(onClick = onLogout)
            Spacer(Modifier.height(16.dp))
            AppInfo(appVersion = appVersion, showSampleNote = showSampleNote)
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

/** "Pengaturan akun" heading over an outlined list (no fill), rows split by 1dp lines. */
@Composable
private fun SettingsSection(
    notificationsEnabled: Boolean,
    onSettingClick: (ProfilSetting) -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val stroke = SurfiaTheme.colors.strokeCic
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.profil_settings_heading),
            style = inter(16f, FontWeight.SemiBold),
            color = SurfiaTheme.colors.textStrong,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .border(1.dp, stroke, shape),
        ) {
            ProfilSetting.entries.forEachIndexed { index, setting ->
                if (index > 0) HorizontalDivider(thickness = 1.dp, color = stroke)
                SettingRow(
                    setting = setting,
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
}

/** 60dp row: 20dp icon, title over description, optional green status, chevron. */
@Composable
private fun SettingRow(setting: ProfilSetting, status: String?, onClick: () -> Unit) {
    val muted = SurfiaTheme.colors.textMuted
    Row(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(setting.icon),
            contentDescription = null,
            tint = muted,
            modifier = Modifier.size(20.dp),
        )
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = stringResource(setting.title),
                style = inter(14f, FontWeight.Medium),
                color = SurfiaTheme.colors.textStrong,
            )
            Text(
                text = stringResource(setting.description),
                style = inter(11f, FontWeight.Normal),
                color = muted,
            )
        }
        if (status != null) {
            Text(text = status, style = inter(11f, FontWeight.Normal), color = ProfilActiveGreen)
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = muted,
            modifier = Modifier.size(16.dp),
        )
    }
}

/** 42dp outlined button, 8dp corners, red-pink border; log-out icon and "Keluar" 8dp apart. */
@Composable
private fun LogoutButton(onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.small
    Row(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .border(1.dp, ProfilLogoutBorder, shape)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.profil_ic_logout),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(R.string.profil_logout),
            style = inter(14f, FontWeight.Medium, lineHeight = 20f),
            color = ProfilLogoutText,
        )
    }
}

@Composable
private fun AppInfo(appVersion: String, showSampleNote: Boolean) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = stringResource(R.string.profil_app_version, appVersion),
            style = inter(11f, FontWeight.Normal),
            color = SurfiaTheme.colors.textMuted,
        )
        if (showSampleNote) {
            Text(
                text = stringResource(R.string.profil_sample_note),
                style = inter(10f, FontWeight.Normal),
                color = SurfiaTheme.colors.textMuted,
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
