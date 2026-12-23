package app.calcounter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import app.calcounter.ui.components.BetweenTheSides
import app.calcounter.ui.settings.AboutScreen
import app.calcounter.ui.theme.CalCounterTheme

/** Opened by Health Connect when the user asks why CalCounter wants to use health data. */
class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = (application as CalCounterApp).container.settings.settings
        setContent {
            settings.collectAsState(null).value?.let { CalCounterTheme(it.theme, it.wallpaperColours, it.energyUnit, it.view) { BetweenTheSides { AboutScreen(::finish) } } }
        }
    }
}
