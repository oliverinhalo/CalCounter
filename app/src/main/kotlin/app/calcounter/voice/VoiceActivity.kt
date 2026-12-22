package app.calcounter.voice

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.calcounter.CalCounterApp
import app.calcounter.MainActivity
import app.calcounter.data.settings.Settings
import app.calcounter.ui.components.BottomSheet
import app.calcounter.ui.theme.CalCounterTheme
import java.time.LocalDate
import kotlinx.coroutines.delay

/**
 * "Cal Add": listens as soon as it opens, does what it hears in the diary and closes again.
 *
 * It has an icon of its own because opening an app by its name is something every assistant and the side button can do.
 */
class VoiceActivity : ComponentActivity() {
    private val app by lazy { (application as CalCounterApp).container }

    /** What to start with: words from another app, or none to listen. Null once it's under way. */
    private var start by mutableStateOf<Start?>(null)

    private class Start(val words: String?, val day: LocalDate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(clear, clear)
        if (savedInstanceState == null) start = read(intent)
        setContent {
            val settings by app.settings.settings.collectAsState(null)
            val loaded = settings ?: return@setContent
            if (loaded.setupDone) CalCounterTheme(loaded.theme, loaded.wallpaperColours, loaded.energyUnit, loaded.view) { Voice(loaded) }
            else LaunchedEffect(Unit) { openApp(MainActivity.ACTION_ADD) }
        }
    }

    /** Asked for again while it's still open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        start = read(intent)
    }

    private fun read(intent: Intent) = Start(intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.take(MainActivity.LONGEST_SEARCH), intent.dayOr(LocalDate.now()))

    private fun Intent.dayOr(today: LocalDate) = LocalDate.ofEpochDay(getLongExtra(MainActivity.EXTRA_DAY, today.toEpochDay()))

    @Composable
    private fun Voice(settings: Settings) {
        val model = viewModel { VoiceViewModel(app) }
        val speechInput = rememberListening { said -> if (said.isNotEmpty()) model.hear(said, isUser = true) else if (model.state == VoiceState.Listening) finish() }
        val listen = {
            model.listen()
            if (speechInput != null) speechInput() else openApp(MainActivity.ACTION_ADD)
        }
        LaunchedEffect(start) {
            val asked = start ?: return@LaunchedEffect
            start = null
            model.day = asked.day
            if (asked.words != null) model.hear(listOf(asked.words), isUser = false) else listen()
        }
        val reply = remember { SpokenReply(this) }
        DisposableEffect(reply) { onDispose(reply::close) }
        val state = model.state
        val accessibility = LocalAccessibilityManager.current
        LaunchedEffect(state) {
            if (state == VoiceState.Over) finish()
            val words = state.reply(settings) ?: return@LaunchedEffect
            if (model.isNews(state) && settings.voiceReply) reply.say(words)
            if (!state.isDone) return@LaunchedEffect
            delay(accessibility?.calculateRecommendedTimeoutMillis(SHOWN_MS, containsText = true, containsControls = true) ?: SHOWN_MS)
            finish()
        }
        if (state != VoiceState.Listening && state != VoiceState.Over) {
            val meals by model.meals.collectAsStateWithLifecycle()
            BottomSheet(::finish) {
                VoiceCard(state, meals, settings, VoiceActions(listen, model::setMeal, model::add, model::change, model::undo, model::redo, open = { openApp(Intent.ACTION_MAIN) }, type = { openApp(MainActivity.ACTION_ADD, it) }))
            }
        }
    }

    private fun openApp(action: String, words: String? = null) {
        startActivity(Intent(this, MainActivity::class.java).setAction(action).putExtra(Intent.EXTRA_TEXT, words).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private companion object {
        /** Long enough to see that the weight is right, and to reach Undo. */
        const val SHOWN_MS = 6_000L
    }
}
