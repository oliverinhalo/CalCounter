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

/** "Cal Add" has an icon of its own, because every assistant and the side button can open an app by its name. */
class VoiceActivity : ComponentActivity() {
    private val app by lazy { (application as CalCounterApp).container }

    private var startToHandle by mutableStateOf<Start?>(null)

    private class Start(val wordsFromAnotherApp: String?, val day: LocalDate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(clear, clear)
        if (savedInstanceState == null) startToHandle = read(intent)
        setContent {
            val settings by app.settings.settings.collectAsState(null)
            val loaded = settings ?: return@setContent
            if (loaded.setupDone) CalCounterTheme(loaded.theme, loaded.wallpaperColours, loaded.energyUnit, loaded.view) { Voice(loaded) }
            else LaunchedEffect(Unit) { openApp(MainActivity.ACTION_ADD) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        startToHandle = read(intent)
    }

    private fun read(intent: Intent) = Start(intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.take(MainActivity.LONGEST_MEAL_IN_WORDS), intent.dayOr(LocalDate.now()))

    private fun Intent.dayOr(today: LocalDate) = LocalDate.ofEpochDay(getLongExtra(MainActivity.EXTRA_DAY, today.toEpochDay()))

    @Composable
    private fun Voice(settings: Settings) {
        val model = viewModel { VoiceViewModel(app) }
        val speechInput = rememberSpeechInputOrNull("Say what you had, or ask “how much have I got left?”") { said -> if (said.isNotEmpty()) model.hear(said, isFromAnotherApp = false) else if (model.state == VoiceState.Listening) finish() }
        val listen = {
            model.listen()
            if (speechInput != null) speechInput() else openApp(MainActivity.ACTION_ADD)
        }
        LaunchedEffect(startToHandle) {
            val start = startToHandle ?: return@LaunchedEffect
            startToHandle = null
            model.dayUnlessSaid = start.day
            if (start.wordsFromAnotherApp != null) model.hear(listOf(start.wordsFromAnotherApp), isFromAnotherApp = true) else listen()
        }
        val reply = remember { SpokenReply(this) }
        DisposableEffect(reply) { onDispose(reply::close) }
        val state = model.state
        val accessibility = LocalAccessibilityManager.current
        LaunchedEffect(state) {
            if (state == VoiceState.Over) finish()
            val words = state.spokenOrNull(settings) ?: return@LaunchedEffect
            if (model.isStillToBeSaid(state) && settings.voiceReply) reply.say(words)
            if (!state.canCloseByItself) return@LaunchedEffect
            delay(accessibility?.calculateRecommendedTimeoutMillis(MS_TO_READ_AND_REACH_UNDO, containsText = true, containsControls = true) ?: MS_TO_READ_AND_REACH_UNDO)
            finish()
        }
        if (state != VoiceState.Listening && state != VoiceState.Over) {
            val meals by model.meals.collectAsStateWithLifecycle()
            BottomSheet(::finish, scrolls = false) {
                VoiceCard(state, meals, settings, VoiceActions(listen, model::setMeal, model::add, model::takeOutToChange, model::undo, model::redo, openDiary = { openApp(Intent.ACTION_MAIN) }, typeInstead = { openApp(MainActivity.ACTION_ADD, it) }))
            }
        }
    }

    private fun openApp(action: String, words: String? = null) {
        startActivity(Intent(this, MainActivity::class.java).setAction(action).putExtra(Intent.EXTRA_TEXT, words).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private companion object {
        const val MS_TO_READ_AND_REACH_UNDO = 6_000L
    }
}
