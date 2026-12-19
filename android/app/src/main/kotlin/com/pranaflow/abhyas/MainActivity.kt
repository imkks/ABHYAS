package com.pranaflow.abhyas

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.pranaflow.abhyas.core.service.PracticePlaybackService
import com.pranaflow.abhyas.ui.navigation.AbhyasApp

/**
 * Android native entry point for PranaFlow (Abhyas), launching the Vedic Serenity Compose UI
 * backed by the offline DataStore repositories and pure Kotlin :engine.
 */
class MainActivity : ComponentActivity() {
    private var openPlayerSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            AbhyasApp(openPlayerSignal = openPlayerSignal)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(PracticePlaybackService.EXTRA_OPEN_PLAYER, false) == true) {
            openPlayerSignal++
        }
    }
}
