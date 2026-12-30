package app.stillbell

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.stillbell.data.AppSettings
import app.stillbell.ui.PrivacyScreen

/** Opened by Health Connect when the user asks why the app wants to write mindfulness sessions. */
class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val flow = remember { graph.settings.settings }
            val settings by flow.collectAsStateWithLifecycle(AppSettings())
            settings.look.look.Theme { PrivacyScreen(onBack = ::finish) }
        }
    }
}
