package com.ayomancing.surfia.ui.dev

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/**
 * Second launcher icon, "Surfia Galeri", that opens every screen directly. Enabled only in
 * debug builds (manifest placeholder `devGalleryEnabled`).
 */
class DevGalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SurfiaTheme { DevGallery() }
        }
    }
}
