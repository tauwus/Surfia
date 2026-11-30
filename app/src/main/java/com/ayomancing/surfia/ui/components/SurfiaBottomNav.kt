package com.ayomancing.surfia.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R

/** The three tabs of the parent app. */
enum class SurfiaTab(val label: String, @param:DrawableRes val icon: Int, val iconSize: Dp, val iconTop: Dp) {
    Home("Home", R.drawable.ic_nav_home, 22.dp, 13.dp),
    DataAnak("Data Anak", R.drawable.ic_nav_data_anak, 24.dp, 12.dp),
    Profil("Profil", R.drawable.ic_nav_profil, 22.dp, 13.dp),
}

/**
 * Bottom navigation of the parent screens: white, 63dp, icon over a 10sp label per tab.
 * Figma draws every tab the same; the selected one is only marked for accessibility.
 */
@Composable
fun SurfiaBottomNav(
    selected: SurfiaTab,
    onSelect: (SurfiaTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(Color.White)
            .navigationBarsPadding()
            .height(63.dp)
            .selectableGroup(),
    ) {
        SurfiaTab.entries.forEach { tab ->
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .selectable(selected = tab == selected, role = Role.Tab, onClick = { onSelect(tab) }),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // The label sits 35dp from the top on every tab; icons differ slightly in size.
                Box(Modifier.height(35.dp).padding(top = tab.iconTop)) {
                    Icon(
                        painter = painterResource(tab.icon),
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(tab.iconSize),
                    )
                }
                Text(tab.label, style = MaterialTheme.typography.labelSmall, color = Color.Black)
            }
        }
    }
}
