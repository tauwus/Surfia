package com.ayomancing.surfia

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ayomancing.surfia.navigation.SurfiaNavHost
import com.ayomancing.surfia.ui.theme.SurfiaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SurfiaTheme {
                SurfiaNavHost()
            }
        }
    }
}
