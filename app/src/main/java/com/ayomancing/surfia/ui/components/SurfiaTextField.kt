package com.ayomancing.surfia.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * Labeled text field of the auth screens: a label above a 40dp white pill with a grey outline.
 * With `isPassword`, input is masked and an eye icon toggles it.
 *
 * Figma uses a 12sp label on Register and 10sp on Login: pass `labelStyle = ArimoStyles.caption`
 * for the Login size.
 */
@Composable
fun SurfiaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isPassword: Boolean = false,
    placeholder: String? = null,
    enabled: Boolean = true,
    labelStyle: TextStyle = ArimoStyles.label,
    keyboardOptions: KeyboardOptions = KeyboardOptions(
        keyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Text,
    ),
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    var isRevealed by rememberSaveable { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.medium
    val colors = SurfiaTheme.colors

    Column(modifier) {
        Text(label, style = labelStyle, color = Color.Black)
        Spacer(Modifier.height(5.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = ArimoStyles.field.copy(color = Color.Black),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            // The label is a separate Text, so give the field its name for TalkBack.
            modifier = Modifier.semantics { contentDescription = label },
            visualTransformation = if (isPassword && !isRevealed) {
                PasswordVisualTransformation('•')
            } else {
                VisualTransformation.None
            },
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorationBox = { innerField ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .background(if (enabled) Color.White else colors.cardInCard, shape)
                        .border(1.dp, colors.strokeCic, shape)
                        .padding(start = 22.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(placeholder, style = ArimoStyles.field, color = colors.textHint)
                        }
                        innerField()
                    }
                    if (isPassword) {
                        Box(
                            Modifier
                                .size(32.dp)
                                .clickable(role = Role.Button) { isRevealed = !isRevealed },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_eye),
                                contentDescription = if (isRevealed) "Sembunyikan sandi" else "Tampilkan sandi",
                                tint = Color.Unspecified,
                                modifier = Modifier.size(16.5.dp),
                            )
                        }
                    }
                }
            },
        )
    }
}
