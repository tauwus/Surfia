package com.ayomancing.surfia

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ayomancing.surfia.ui.dev.DevGallery
import com.ayomancing.surfia.ui.theme.SurfiaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SurfiaTheme {
                // Until real navigation exists, the app opens a gallery of the built screens.
                DevGallery()
            }
        }
    }
}
