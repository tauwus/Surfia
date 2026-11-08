package com.ayomancing.surfia.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * The white rounded card that holds the auth forms (358dp wide on the 412dp frame, so 27dp
 * side margins, 19dp inner side padding). `bordered` adds the grey outline that Pilih Pengguna
 * and Pilih Anak use.
 */
@Composable
fun AuthCard(
    modifier: Modifier = Modifier,
    bordered: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 19.dp, vertical = 40.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    var cardModifier = modifier
        .fillMaxWidth()
        .shadow(4.dp, shape)
        .background(Color.White, shape)
    if (bordered) cardModifier = cardModifier.border(1.dp, SurfiaTheme.colors.strokeCic, shape)
    Column(
        modifier = cardModifier.padding(contentPadding),
        verticalArrangement = verticalArrangement,
        horizontalAlignment = horizontalAlignment,
        content = content,
    )
}

/** "Belum punya akun? Daftar": a plain prompt followed by a blue tappable action. */
@Composable
fun AuthFooterLink(
    prompt: String,
    action: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text("$prompt ", style = ArimoStyles.label, color = Color.Black)
        Text(
            text = action,
            style = ArimoStyles.label,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
        )
    }
}
