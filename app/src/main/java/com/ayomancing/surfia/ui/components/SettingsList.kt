package com.ayomancing.surfia.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.InterFamily
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/*
 * Pieces shared by the settings-style screens: Profil (Figma 280:833) and the child's
 * Pengaturan (Figma 456:121). Figma sets them in Rubik; the app uses Inter at the same size
 * and weight.
 */

/** Inter at [size] and [weight], as the settings screens use it. */
fun settingsText(size: Float, weight: FontWeight, lineHeight: Float? = null) = TextStyle(
    fontFamily = InterFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight?.sp ?: TextUnit.Unspecified,
)

private val ActiveGreen = Color(0xFF28705A)  // a green status such as "Aktif"
private val LogoutBorder = Color(0xFFFF8383) // outline of "Keluar"
private val LogoutText = Color(0xFFB94750)   // "Keluar" text (the icon has it baked in)

/**
 * A heading (Inter semibold 16) over an outlined list with 15dp corners and no fill. Put
 * [SettingRow]s in [content], with a [SettingDivider] between two rows where Figma has a line.
 */
@Composable
fun SettingsGroup(
    heading: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = heading,
            style = settingsText(16f, FontWeight.SemiBold),
            color = SurfiaTheme.colors.textStrong,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .border(1.dp, SurfiaTheme.colors.strokeCic, shape),
            content = content,
        )
    }
}

/** The 1dp line between two [SettingRow]s of a [SettingsGroup]. */
@Composable
fun SettingDivider() {
    HorizontalDivider(thickness = 1.dp, color = SurfiaTheme.colors.strokeCic)
}

/** 60dp row: 20dp grey icon, title over description, optional green status, chevron. */
@Composable
fun SettingRow(
    @DrawableRes icon: Int,
    title: String,
    description: String,
    onClick: () -> Unit,
    status: String? = null,
) {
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
            painter = painterResource(icon),
            contentDescription = null,
            tint = muted,
            modifier = Modifier.size(20.dp),
        )
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = settingsText(14f, FontWeight.Medium),
                color = SurfiaTheme.colors.textStrong,
            )
            Text(
                text = description,
                style = settingsText(11f, FontWeight.Normal),
                color = muted,
            )
        }
        if (status != null) {
            Text(text = status, style = settingsText(11f, FontWeight.Normal), color = ActiveGreen)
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
fun LogoutButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = MaterialTheme.shapes.small
    Row(
        modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .border(1.dp, LogoutBorder, shape)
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
            style = settingsText(14f, FontWeight.Medium, lineHeight = 20f),
            color = LogoutText,
        )
    }
}

/** "Surfia · Versi 1.0" and, when [showSampleNote], Figma's sample-data line under it. */
@Composable
fun AppVersionInfo(appVersion: String, showSampleNote: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = stringResource(R.string.profil_app_version, appVersion),
            style = settingsText(11f, FontWeight.Normal),
            color = SurfiaTheme.colors.textMuted,
        )
        if (showSampleNote) {
            Text(
                text = stringResource(R.string.profil_sample_note),
                style = settingsText(10f, FontWeight.Normal),
                color = SurfiaTheme.colors.textMuted,
            )
        }
    }
}

/**
 * Back arrow (with an optional [backLabel] beside it) over a big Arimo 24 title. The blue
 * variant ([onPrimary] true) is the Pengaturan / Izin & Blokir header; the plain one sits on the
 * grey screen background (Riwayat, Tentang Surfia). Figma: 20dp side and 30dp vertical
 * padding, 12dp between arrow and title; the status bar height is added on top.
 */
@Composable
fun TitledBackHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backLabel: String? = null,
    onPrimary: Boolean = false,
) {
    val content = if (onPrimary) Color.White else Color.Black
    Column(
        modifier
            .fillMaxWidth()
            .background(if (onPrimary) MaterialTheme.colorScheme.primary else SurfiaTheme.colors.screenBackground)
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 30.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 22dp tall in the layout; the touch area is 40dp tall without moving anything.
        Box(Modifier.height(22.dp), contentAlignment = Alignment.CenterStart) {
            Row(
                Modifier
                    .requiredHeight(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onBack)
                    .padding(end = if (backLabel != null) 4.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = stringResource(R.string.izin_blokir_back_cd),
                    tint = content,
                    modifier = Modifier.size(22.dp),
                )
                if (backLabel != null) {
                    Text(text = backLabel, style = MaterialTheme.typography.labelMedium, color = content)
                }
            }
        }
        Text(title, style = ArimoStyles.heading, color = content)
    }
}
