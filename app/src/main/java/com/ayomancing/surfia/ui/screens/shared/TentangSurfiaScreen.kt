package com.ayomancing.surfia.ui.screens.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.TitledBackHeader
import com.ayomancing.surfia.ui.components.settingsText
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * Tentang Surfia (Figma 435:21 from Profil, 451:260 from the child's Pengaturan): the grey
 * back header, then "Surfia" in blue (semibold 36/44) over the version (14/20), centered.
 *
 * Figma titles the screen "About"; the app keeps it in Indonesian like the row that opens it.
 */
@Composable
fun TentangSurfiaScreen(
    appVersion: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(SurfiaTheme.colors.screenBackground),
    ) {
        TitledBackHeader(title = stringResource(R.string.tentang_title), onBack = onBack)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                // Figma: name at y 424 (44 tall), version at 474: 6dp apart.
                verticalArrangement = Arrangement.spacedBy(6.dp),
                // The header takes ~133dp of the 917dp frame; lift the block back to Figma's spot.
                modifier = Modifier.padding(bottom = 60.dp),
            ) {
                Text(
                    text = stringResource(R.string.tentang_app_name),
                    style = settingsText(36f, FontWeight.SemiBold, lineHeight = 44f),
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.tentang_version, appVersion),
                    style = settingsText(14f, FontWeight.Normal, lineHeight = 20f),
                    color = SurfiaTheme.colors.textStrong,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Preview(name = "Tentang Surfia", widthDp = 412, heightDp = 917)
@Composable
private fun TentangSurfiaScreenPreview() {
    SurfiaTheme {
        TentangSurfiaScreen(appVersion = "1.0", onBack = {})
    }
}
