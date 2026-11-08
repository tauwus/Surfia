package com.ayomancing.surfia.ui.screens.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.AuthBackground
import com.ayomancing.surfia.ui.components.AuthCard
import com.ayomancing.surfia.ui.components.PrimaryButton
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

// Colors of the small toggle drawn in Figma ("on-button" / "off-button"); not in the theme yet.
private val ToggleOnTrack = Color(0xFF4CAF50)
private val ToggleOnThumb = Color(0xFFE8F5E9)
private val ToggleOffTrack = Color(0xFFB0BEC5)
private val ToggleOffThumb = Color(0xFFECEFF1)

/** One permission row: its label and whether the permission is already granted. */
data class PermissionItem(val title: String, val isGranted: Boolean)

/**
 * Perizinan (Figma 280:1350 / 280:2105): a white card listing the permissions Surfia needs,
 * each with a small toggle, and a "Lanjutkan" button.
 *
 * Stateless: a tap on a row is reported through [onPermissionClick] with its index; the caller
 * requests the permission and passes back the updated list. [highlightedIndex] marks the row
 * being handled (light blue fill, blue outline and text, as in 280:2105); a row also shows that
 * look while it is pressed.
 */
@Composable
fun PerizinanScreen(
    permissions: List<PermissionItem>,
    onPermissionClick: (Int) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
    highlightedIndex: Int? = null,
) {
    AuthBackground(modifier) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .fillMaxWidth()
                    .systemBarsPadding()
                    .padding(horizontal = 27.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                AuthCard(
                    contentPadding = PaddingValues(horizontal = 29.dp, vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.perizinan_title),
                        style = ArimoStyles.title.copy(lineHeight = 21.sp),
                        color = Color.Black,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = stringResource(R.string.perizinan_subtitle),
                        style = ArimoStyles.label,
                        color = Color.Black,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(40.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        permissions.forEachIndexed { index, item ->
                            PermissionRow(
                                item = item,
                                highlighted = index == highlightedIndex,
                                onClick = { onPermissionClick(index) },
                            )
                        }
                    }
                    Spacer(Modifier.height(30.dp))
                    PrimaryButton(text = stringResource(R.string.perizinan_continue), onClick = onContinue)
                }
            }
        }
    }
}

/** A 300×40 outlined row: bold label 30dp from the left, toggle 10dp from the right. */
@Composable
private fun PermissionRow(
    item: PermissionItem,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val active = highlighted || pressed
    val shape = MaterialTheme.shapes.medium
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(if (active) SurfiaTheme.colors.decoration else Color.White, shape)
            .border(1.dp, if (active) primary else SurfiaTheme.colors.strokeCic, shape)
            .toggleable(
                value = item.isGranted,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onValueChange = { onClick() },
            )
            .padding(start = 30.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = item.title,
            style = ArimoStyles.field.copy(fontWeight = FontWeight.Bold),
            color = if (active) primary else Color.Black,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        PermissionToggle(checked = item.isGranted)
    }
}

/**
 * The small 24dp toggle from Figma: a 22×13dp pill with an 11dp knob, green when on and grey
 * when off. Geometry is measured on Figma's 512px icon.
 */
@Composable
private fun PermissionToggle(checked: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.size(24.dp)) {
        val s = size.width / 512f
        drawRoundRect(
            color = if (checked) ToggleOnTrack else ToggleOffTrack,
            topLeft = Offset(20f * s, 106f * s),
            size = Size(470f * s, 278f * s),
            cornerRadius = CornerRadius(139f * s),
        )
        drawCircle(
            color = if (checked) ToggleOnThumb else ToggleOffThumb,
            radius = 117f * s,
            center = Offset((if (checked) 352f else 160f) * s, 245f * s),
        )
    }
}

@Composable
private fun samplePermissions(accessibilityGranted: Boolean) = listOf(
    PermissionItem(stringResource(R.string.perizinan_accessibility), accessibilityGranted),
    PermissionItem(stringResource(R.string.perizinan_notification), true),
    PermissionItem(stringResource(R.string.perizinan_device_admin), true),
    PermissionItem(stringResource(R.string.perizinan_media_capture), true),
)

@Preview(name = "Perizinan (280:1350)", widthDp = 412, heightDp = 917)
@Composable
private fun PerizinanScreenPreview() {
    SurfiaTheme {
        PerizinanScreen(
            permissions = samplePermissions(accessibilityGranted = false),
            onPermissionClick = {},
            onContinue = {},
        )
    }
}

@Preview(name = "Perizinan, Aksesibilitas aktif (280:2105)", widthDp = 412, heightDp = 917)
@Composable
private fun PerizinanScreenHighlightedPreview() {
    SurfiaTheme {
        PerizinanScreen(
            permissions = samplePermissions(accessibilityGranted = true),
            onPermissionClick = {},
            onContinue = {},
            highlightedIndex = 0,
        )
    }
}
