package app.stillbell

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.stillbell.ui.StillbellUi
import app.stillbell.ui.TimerViewModel

class MainActivity : ComponentActivity() {

    private val timer: TimerViewModel by viewModels { TimerViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { timer.state.value == null }
        enableEdgeToEdge()
        setContent {
            val state by timer.state.collectAsStateWithLifecycle()
            state?.let { StillbellUi(it, timer) }
        }
    }
}
