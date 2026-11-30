package com.ayomancing.surfia.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

// Previews of the shared components, sized like the 412×917 Figma frames.

@Preview(name = "Auth form", widthDp = 412, heightDp = 917)
@Composable
internal fun AuthFormPreview() {
    SurfiaTheme {
        AuthBackground {
            AuthCard(
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 27.dp),
                verticalArrangement = Arrangement.spacedBy(19.dp),
            ) {
                Text(
                    "Daftar Akun Surfia",
                    style = ArimoStyles.title,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                SurfiaTextField("Naruto Uzumaki", {}, label = "Nama Lengkap")
                SurfiaTextField("naruto@gmail.com", {}, label = "Alamat Email")
                SurfiaTextField("rahasia123", {}, label = "Kata Sandi", isPassword = true)
                CheckboxRow(checked = false, onCheckedChange = {}) {
                    Text("Saya menyetujui Ketentuan Layanan", style = ArimoStyles.caption)
                }
                PrimaryButton("Daftar Sekarang", onClick = {})
                AuthFooterLink("Sudah punya akun?", "Masuk", onClick = {}, Modifier.fillMaxWidth())
            }
        }
    }
}

@Preview(name = "Parent chrome", widthDp = 412, heightDp = 917)
@Composable
internal fun ParentChromePreview() {
    SurfiaTheme {
        Column(
            Modifier
                .fillMaxSize()
                .background(SurfiaTheme.colors.screenBackground),
        ) {
            BackHeader("Laporan Aktifitas", onBack = {})
            Column(Modifier.padding(23.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SegmentedTabs(PeriodOptions, selectedIndex = 0, onSelect = {})
                PrimaryButton("Blokir", onClick = {}, containerColor = SurfiaTheme.colors.blocked.main)
            }
            Box(Modifier.weight(1f))
            SurfiaBottomNav(selected = SurfiaTab.Home, onSelect = {})
        }
    }
}
