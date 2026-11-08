package com.ayomancing.surfia.ui.screens.onboarding

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.AuthBackground
import com.ayomancing.surfia.ui.components.AuthCard
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/** Who will use this phone, picked on the Pilih Pengguna screen. */
enum class UserRole { Parent, Child }

/** Figma's divider line under the choices (#E4DCD3); the theme has no matching token. */
private val PilihPenggunaDivider = Color(0xFFE4DCD3)

/**
 * Pilih Pengguna (Figma 280:1522): on the auth background, a bordered white card with the
 * title, a subtitle, two big choice boxes ("Orang Tua", "Anak"), a divider and a red
 * "Keluar" link.
 *
 * The card is centered vertically (Figma: 461dp card at y = 228 on a 917dp frame) and scrolls
 * when the screen is too short.
 */
@Composable
fun PilihPenggunaScreen(
    onSelectRole: (UserRole) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthBackground(modifier) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 27.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                PilihPenggunaCard(onSelectRole = onSelectRole, onLogout = onLogout)
            }
        }
    }
}

@Composable
private fun PilihPenggunaCard(
    onSelectRole: (UserRole) -> Unit,
    onLogout: () -> Unit,
) {
    val textColor = SurfiaTheme.colors.textWarm
    AuthCard(
        bordered = true,
        contentPadding = PaddingValues(start = 29.dp, end = 29.dp, top = 40.dp, bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Arimo bold 18 with Figma's "normal" line height.
        Text(
            text = stringResource(R.string.pilih_pengguna_title),
            style = ArimoStyles.button,
            color = textColor,
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = stringResource(R.string.pilih_pengguna_subtitle),
            style = ArimoStyles.caption,
            color = textColor,
        )

        Spacer(Modifier.height(40.dp))
        RoleChoiceBox(
            label = R.string.pilih_pengguna_parent,
            icon = R.drawable.pilih_pengguna_ic_user_tie,
            tileColor = SurfiaTheme.colors.infoContainer,
            onClick = { onSelectRole(UserRole.Parent) },
        )
        Spacer(Modifier.height(30.dp))
        RoleChoiceBox(
            label = R.string.pilih_pengguna_child,
            icon = R.drawable.pilih_pengguna_ic_child,
            tileColor = SurfiaTheme.colors.saviorOn.container,
            onClick = { onSelectRole(UserRole.Child) },
        )

        Spacer(Modifier.height(30.dp))
        HorizontalDivider(thickness = 0.5.dp, color = PilihPenggunaDivider)
        Spacer(Modifier.height(29.dp))
        LogoutLink(onClick = onLogout)
    }
}

/** A 100dp-tall outlined box: a 60dp colored tile with the role icon, then the role name. */
@Composable
private fun RoleChoiceBox(
    @StringRes label: Int,
    @DrawableRes icon: Int,
    tileColor: Color,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    Row(
        Modifier
            .fillMaxWidth()
            .height(100.dp)
            .clip(shape)
            .background(Color.White, shape)
            .border(1.dp, SurfiaTheme.colors.strokeCic, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(60.dp)
                .background(tileColor, shape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(30.dp),
            )
        }
        Text(
            text = stringResource(label),
            style = ArimoStyles.button,
            color = SurfiaTheme.colors.textWarm,
        )
    }
}

/** Red "Keluar" with the right-to-bracket icon, 5dp apart. */
@Composable
private fun LogoutLink(onClick: () -> Unit) {
    val red = SurfiaTheme.colors.blocked.main
    Row(
        Modifier.clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.pilih_pengguna_ic_logout),
            contentDescription = null,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = stringResource(R.string.pilih_pengguna_logout),
            style = ArimoStyles.label.copy(fontWeight = FontWeight.Bold),
            color = red,
        )
    }
}

@Preview(name = "Pilih Pengguna", widthDp = 412, heightDp = 917)
@Composable
private fun PilihPenggunaScreenPreview() {
    SurfiaTheme {
        PilihPenggunaScreen(onSelectRole = {}, onLogout = {})
    }
}
