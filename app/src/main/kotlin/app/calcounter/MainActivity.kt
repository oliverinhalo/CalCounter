package app.calcounter

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import app.calcounter.data.settings.Settings
import app.calcounter.domain.RecipeTextParser
import app.calcounter.domain.SharedLink
import app.calcounter.ui.AppRoot
import app.calcounter.ui.LaunchRequest
import app.calcounter.ui.Target
import app.calcounter.ui.scan.ScanMode
import app.calcounter.ui.settings.FirstRun
import app.calcounter.ui.settings.GoalsScreen
import app.calcounter.ui.settings.GoalsStart
import app.calcounter.ui.settings.saveGoals
import app.calcounter.ui.theme.CalCounterTheme
import com.google.mlkit.vision.barcode.common.Barcode
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

class MainActivity : ComponentActivity() {
    private val app by lazy { (application as CalCounterApp).container }
    private var request by mutableStateOf<LaunchRequest?>(null)
    private var settings: Settings? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        // The splash stays up until the settings are read, so the first frame already has the right theme and goals.
        installSplashScreen().setKeepOnScreenCondition { settings == null }
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.auto(Color.Transparent.toArgb(), Color.Transparent.toArgb())
        enableEdgeToEdge(clear, clear)
        if (savedInstanceState == null) request = read(intent)
        setContent {
            val current by app.settings.settings.collectAsState(null)
            settings = current
            val loaded = current ?: return@setContent
            CalCounterTheme(loaded.theme, loaded.wallpaperColours, loaded.energyUnit, loaded.view) {
                if (loaded.setupDone) {
                    AppRoot(app, request) { request = null }
                } else {
                    val firstRun = FirstRun(loaded.view) { view -> app.scope.launch { app.settings.update { it.copy(view = view) } } }
                    Column(Modifier.background(MaterialTheme.colorScheme.background).navigationBarsPadding()) {
                        GoalsScreen(GoalsStart(loaded), onBack = null, firstRun) { chosen -> app.scope.launch { app.saveGoals(chosen) { it.copy(setupDone = true) } } }
                    }
                }
            }
        }
        lifecycleScope.launch { checkForUpdate() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        read(intent)?.let { request = it }
    }

    private fun read(intent: Intent): LaunchRequest? = when (intent.action) {
        ACTION_SCAN -> LaunchRequest.Scan(ScanMode.Barcode, readTarget(intent))
        ACTION_PHOTO -> LaunchRequest.Scan(ScanMode.Photo)
        ACTION_ADD -> {
            val words = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (words != null) LaunchRequest.Said(words.take(LONGEST_SEARCH)) else readTarget(intent)?.let { LaunchRequest.Meal(it) } ?: LaunchRequest.Search("")
        }
        Intent.ACTION_SEND -> readShare(intent)
        else -> null
    }

    /** The meal that a reminder or the widget was about. */
    private fun readTarget(intent: Intent): Target? =
        if (intent.hasExtra(EXTRA_MEAL) && intent.hasExtra(EXTRA_DAY)) Target(intent.getLongExtra(EXTRA_DAY, 0), intent.getLongExtra(EXTRA_MEAL, 0)) else null

    private fun readShare(intent: Intent): LaunchRequest? {
        if (intent.type?.startsWith("image/") == true) {
            return IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { LaunchRequest.Photo(it) }
        }
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() } ?: return null
        val link = SharedLink.parse(text, intent.getStringExtra(Intent.EXTRA_SUBJECT))
        val recipe = if (RecipeTextParser.isRecipe(text)) RecipeTextParser.parse(text) else null
        return when {
            recipe != null -> LaunchRequest.Cook(recipe)
            link != null -> LaunchRequest.Link(link)
            else -> LaunchRequest.Search(text.take(LONGEST_SEARCH))
        }
    }

    private suspend fun checkForUpdate() {
        val settings = app.settings.current()
        val now = System.currentTimeMillis()
        if (!settings.checkUpdates || now - settings.lastUpdateCheck < TimeUnit.DAYS.toMillis(1)) return
        try {
            val update = app.updates.check()
            app.settings.update { it.copy(lastUpdateCheck = now) }
            if (update != null) {
                app.messages.show("Version ${update.version} is ready", "Download") {
                    startActivity(Intent(Intent.ACTION_VIEW, update.url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        } catch (_: IOException) {
            // Offline: tomorrow is soon enough.
        } catch (_: SerializationException) {
            // GitHub changed its reply; Settings still offers a check by hand.
        }
    }

    companion object {
        const val ACTION_SCAN = "app.calcounter.SCAN"
        const val ACTION_ADD = "app.calcounter.ADD"
        const val ACTION_PHOTO = "app.calcounter.PHOTO"
        const val EXTRA_MEAL = "meal"
        const val EXTRA_DAY = "day"

        /** Long enough for a shared or spoken line that lists a whole meal. */
        const val LONGEST_SEARCH = 300
    }
}
