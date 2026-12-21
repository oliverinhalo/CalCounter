package app.calcounter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import app.calcounter.ui.settings.AboutScreen
import app.calcounter.ui.theme.CalCounterTheme

/** Opened by Health Connect when the user asks why CalCounter wants to write nutrition data. */
class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { CalCounterTheme { Surface { Box(Modifier.safeDrawingPadding()) { AboutScreen(::finish) } } } }
    }
}
