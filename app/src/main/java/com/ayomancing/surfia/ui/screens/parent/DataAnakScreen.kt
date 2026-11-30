package com.ayomancing.surfia.ui.screens.parent

import com.ayomancing.surfia.data.model.ProtectionStatus
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.PrimaryButton
import com.ayomancing.surfia.ui.components.SurfiaBottomNav
import com.ayomancing.surfia.ui.components.SurfiaTab
import com.ayomancing.surfia.ui.theme.InterFamily
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/** One child registered by the parent, as shown on a Data Anak card. */
data class ChildProfile(
    val id: String,
    val name: String,
    val ageText: String,
    val gender: String,
    val birthDate: String,
    val isProtected: Boolean,
    /** The real state (see Child.protectionStatus); defaults to the switch alone for previews. */
    val protection: ProtectionStatus = if (isProtected) ProtectionStatus.Active else ProtectionStatus.Off,
)

/** Figma's green for the "Aktif" protection status (#28705A); the theme has no matching token. */
private val DataAnakActiveGreen = Color(0xFF28705A)

/** Inter text with Figma's sizes; a null line height keeps the font's "normal" spacing. */
private fun interStyle(size: Float, weight: FontWeight = FontWeight.Normal, lineHeight: Float? = null) = TextStyle(
    fontFamily = InterFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight?.sp ?: TextUnit.Unspecified,
)

/**
 * Data Anak (Figma 280:750): the parent's list of children on the grey screen background.
 * A large title and subtitle, "Anak terdaftar" with the count, one white card per child
 * (avatar initial, name, age · gender, edit pencil, birth date, Surfior protection status and
 * a "Lihat Laporan Aktifitas" row), a blue "+ Tambah Anak" button, a linking hint and a small
 * caption. Content scrolls above [SurfiaBottomNav] with Data Anak selected.
 *
 * Figma only shows the protected state ("Aktif" in green); an unprotected child shows
 * "Tidak aktif" in the Savior-off amber text color.
 */
@Composable
fun DataAnakScreen(
    children: List<ChildProfile>,
    onEditChild: (ChildProfile) -> Unit,
    onOpenReport: (ChildProfile) -> Unit,
    onAddChild: () -> Unit,
    onTabSelect: (SurfiaTab) -> Unit,
    modifier: Modifier = Modifier,
    /** Figma's "Data anak ... adalah contoh." caption; a designer's note, so off by default. */
    showSampleNote: Boolean = false,
) {
    val colors = SurfiaTheme.colors
    Column(
        modifier
            .fillMaxSize()
            .background(colors.screenBackground),
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 35.dp, bottom = 20.dp),
        ) {
            // Header: Figma puts the title at y = 59 on the 917dp frame (status bar included).
            Text(
                text = stringResource(R.string.data_anak_title),
                style = interStyle(36f, FontWeight.SemiBold, lineHeight = 44f),
                color = colors.textStrong,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.data_anak_subtitle),
                style = interStyle(14f, lineHeight = 20f),
                color = colors.textStrong,
            )

            Spacer(Modifier.height(58.dp))
            SectionHeading(count = children.size)

            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                children.forEach { child ->
                    ChildCard(
                        child = child,
                        onEdit = { onEditChild(child) },
                        onOpenReport = { onOpenReport(child) },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            // 12dp vertical padding around a 28sp line: 52dp tall.
            PrimaryButton(
                text = stringResource(R.string.data_anak_add_child),
                onClick = onAddChild,
                height = 52.dp,
                shape = RoundedCornerShape(8.dp),
                textStyle = interStyle(18f, FontWeight.SemiBold, lineHeight = 28f),
            )

            Spacer(Modifier.height(16.dp))
            LinkingHint()

            if (showSampleNote) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.data_anak_sample_note),
                    style = interStyle(10f),
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        SurfiaBottomNav(selected = SurfiaTab.DataAnak, onSelect = onTabSelect)
    }
}

/** "Anak terdaftar" on the left, "2 anak" on the right. */
@Composable
private fun SectionHeading(count: Int) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.data_anak_registered),
            style = interStyle(16f, FontWeight.SemiBold),
            color = SurfiaTheme.colors.textStrong,
        )
        Text(
            text = stringResource(R.string.data_anak_count, count),
            style = interStyle(12f),
            color = SurfiaTheme.colors.textMuted,
        )
    }
}

/** White card, 15dp corners, soft 1dp border, 16dp padding, sections 12dp apart. */
@Composable
private fun ChildCard(
    child: ChildProfile,
    onEdit: () -> Unit,
    onOpenReport: () -> Unit,
) {
    val colors = SurfiaTheme.colors
    val shape = MaterialTheme.shapes.medium
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White)
            .border(1.dp, colors.dividerSoft, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ChildIdentity(child = child, onEdit = onEdit)
        PersonalDetails(child)
        HorizontalDivider(thickness = 1.dp, color = colors.dividerSoft)
        ReportRow(onClick = onOpenReport)
    }
}

/** Avatar initial, name over "age · gender", and the edit pencil at the end. */
@Composable
private fun ChildIdentity(child: ChildProfile, onEdit: () -> Unit) {
    val colors = SurfiaTheme.colors
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .background(colors.decoration, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = child.name.firstOrNull()?.uppercase().orEmpty(),
                style = interStyle(15.84f, FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = child.name,
                style = interStyle(17f, FontWeight.SemiBold),
                color = colors.textStrong,
            )
            Text(
                text = stringResource(R.string.data_anak_age_gender, child.ageText, child.gender),
                style = interStyle(12f, FontWeight.SemiBold, lineHeight = 18f),
                color = colors.textMuted,
            )
        }
        // Figma: an 18dp pencil in a 30dp box. The touch target is 48dp, shifted right so the
        // icon keeps its place; the extra 9dp falls inside the card's 16dp padding.
        Box(
            Modifier
                .offset(x = 9.dp)
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onEdit, role = Role.Button),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.data_anak_ic_pencil),
                contentDescription = stringResource(R.string.data_anak_edit, child.name),
                tint = Color.Unspecified,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** "Tanggal lahir" and "Perlindungan Surfior", two equal columns 24dp apart. */
@Composable
private fun PersonalDetails(child: ChildProfile) {
    val colors = SurfiaTheme.colors
    val labelStyle = interStyle(11f)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.data_anak_birth_date), style = labelStyle, color = colors.textMuted)
            Text(child.birthDate, style = interStyle(13f), color = colors.textStrong)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.data_anak_protection), style = labelStyle, color = colors.textMuted)
            val statusColor = when (child.protection) {
                ProtectionStatus.Active -> DataAnakActiveGreen
                ProtectionStatus.Off -> colors.saviorOff.onContainer
                // Switched on but not checking anything: the parent must notice this one.
                ProtectionStatus.ServiceOff, ProtectionStatus.NotConnected -> colors.blocked.main
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.data_anak_ic_shield_check),
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(
                        when (child.protection) {
                            ProtectionStatus.Active -> R.string.data_anak_protection_on
                            ProtectionStatus.Off -> R.string.data_anak_protection_off
                            ProtectionStatus.ServiceOff -> R.string.data_anak_protection_service_off
                            ProtectionStatus.NotConnected -> R.string.data_anak_protection_not_connected
                        },
                    ),
                    style = interStyle(13f, FontWeight.Medium),
                    color = statusColor,
                )
            }
            val hint = when (child.protection) {
                ProtectionStatus.ServiceOff -> R.string.data_anak_protection_service_off_hint
                ProtectionStatus.NotConnected -> R.string.data_anak_protection_not_connected_hint
                else -> null
            }
            if (hint != null) {
                Text(stringResource(hint), style = interStyle(11f), color = colors.textMuted)
            }
        }
    }
}

/** Document tile, "Lihat Laporan Aktifitas", grey chevron; the whole row is clickable. */
@Composable
private fun ReportRow(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick, role = Role.Button),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.data_anak_img_report_tile),
            contentDescription = null,
            modifier = Modifier.size(width = 34.dp, height = 38.dp),
        )
        Text(
            text = stringResource(R.string.data_anak_open_report),
            style = interStyle(13f, FontWeight.Medium),
            color = SurfiaTheme.colors.textStrong,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = SurfiaTheme.colors.textMuted,
            modifier = Modifier.size(16.dp),
        )
    }
}

/** Light-blue box with a primary 1dp border: link icon and "Tambahkan anak, …". */
@Composable
private fun LinkingHint() {
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(SurfiaTheme.colors.decoration)
            .border(1.dp, MaterialTheme.colorScheme.primary, shape)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.data_anak_ic_link),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(R.string.data_anak_linking_hint),
            style = interStyle(12f, lineHeight = 18f),
            color = SurfiaTheme.colors.textStrong,
            modifier = Modifier.weight(1f),
        )
    }
}

private val SampleChildren = listOf(
    ChildProfile("1", "Budi", "6 tahun", "Laki-laki", "6 Juli 2020", isProtected = true),
    ChildProfile("2", "Sari", "7 tahun", "Perempuan", "17 Agustus 2019", isProtected = true),
)

@Preview(widthDp = 412, heightDp = 917)
@Composable
private fun DataAnakScreenPreview() {
    SurfiaTheme {
        DataAnakScreen(
            children = SampleChildren,
            onEditChild = {},
            onOpenReport = {},
            onAddChild = {},
            onTabSelect = {},
            showSampleNote = true,
        )
    }
}

/** Not in Figma: a child whose protection is off. */
@Preview(widthDp = 412, heightDp = 917)
@Composable
private fun DataAnakScreenUnprotectedPreview() {
    SurfiaTheme {
        DataAnakScreen(
            children = listOf(SampleChildren[0], SampleChildren[1].copy(isProtected = false)),
            onEditChild = {},
            onOpenReport = {},
            onAddChild = {},
            onTabSelect = {},
            showSampleNote = true,
        )
    }
}
