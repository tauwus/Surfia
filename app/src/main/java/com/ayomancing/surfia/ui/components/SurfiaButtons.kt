package com.ayomancing.surfia.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * Full-width filled button: 40dp tall, 15dp corners, Arimo bold 18 in white ("Masuk",
 * "Daftar Sekarang", "Lanjutkan"). Change `containerColor` for the red "Blokir" and green
 * "Izinkan" buttons, and `height`/`textStyle` where a screen uses another size.
 *
 * `loading` is for a button whose action is running (signing in, sending an email): it keeps
 * its colour, shows a small spinner before `loadingText` (or `text`) and ignores taps until the
 * caller sets it back. The caller owns the flag, so the button stays stateless.
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    loadingText: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = Color.White,
    height: Dp = 40.dp,
    shape: Shape = MaterialTheme.shapes.medium,
    textStyle: TextStyle = ArimoStyles.button,
) {
    val label = if (loading) loadingText ?: text else text
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics { if (loading) stateDescription = label },
        enabled = enabled && !loading,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            // While loading the button is disabled for taps but must not look greyed out.
            disabledContainerColor = if (loading) containerColor else containerColor.copy(alpha = 0.4f),
            disabledContentColor = if (loading) contentColor else contentColor.copy(alpha = 0.8f),
        ),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        AnimatedContent(
            targetState = loading,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "PrimaryButtonLoading",
        ) { isLoading ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = contentColor,
                        trackColor = contentColor.copy(alpha = 0.25f),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text(if (isLoading) loadingText ?: text else text, style = textStyle, maxLines = 1)
            }
        }
    }
}

/**
 * The 12dp square checkbox of the auth forms: white with a grey outline and 3dp corners;
 * ticked, an 8dp blue square (2dp corners) fills its middle, as in Figma's Login "Ingat Saya".
 */
@Composable
fun SmallCheckbox(checked: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier
            .size(12.dp)
            .background(Color.White, shape)
            .border(1.dp, SurfiaTheme.colors.strokeCic, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Box(
                Modifier
                    .size(8.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
            )
        }
    }
}

/**
 * A `SmallCheckbox` followed by its label; the whole row toggles. Put any text in `label`
 * (e.g. the Register terms with a bold blue part).
 */
@Composable
fun CheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        SmallCheckbox(checked)
        label()
    }
}
