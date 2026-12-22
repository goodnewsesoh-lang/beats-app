package com.beats.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import com.beats.app.ui.BeatsRoot
import com.beats.app.ui.theme.BeatsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as BeatsApp).container
        setContent {
            val mode by container.settings.theme.collectAsState()
            BeatsTheme(mode) {
                BeatsRoot(container)
            }
        }
    }
}
