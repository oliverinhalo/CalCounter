package app.calcounter

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import app.calcounter.data.settings.Settings
import app.calcounter.domain.RecipeTextParser
import app.calcounter.domain.SharedLink
import app.calcounter.problems.Problem
import app.calcounter.ui.AppRoot
import app.calcounter.ui.LaunchRequest
import app.calcounter.ui.Target
import app.calcounter.ui.components.BetweenTheSides
import app.calcounter.ui.scan.ScanMode
import app.calcounter.ui.settings.AfterAProblemScreen
import app.calcounter.ui.settings.FirstRunScreen
import app.calcounter.ui.settings.momentText
import app.calcounter.ui.theme.CalCounterTheme
import app.calcounter.update.UpdateWorker
import com.google.mlkit.vision.barcode.common.Barcode
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val app by lazy { (application as CalCounterApp).container }
    private var request by mutableStateOf<LaunchRequest?>(null)
    private var settings: Settings? = null
    private var lastEnding by mutableStateOf<LastEnding?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Then the first frame already has the right theme and goals.
        installSplashScreen().setKeepOnScreenCondition { settings == null || lastEnding == null }
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.auto(Color.Transparent.toArgb(), Color.Transparent.toArgb())
        enableEdgeToEdge(clear, clear)
        if (savedInstanceState == null) request = read(intent)
        setContent {
            val current by app.settings.settings.collectAsState(null)
            settings = current
            val loaded = current ?: return@setContent
            val problem = (lastEnding ?: return@setContent).problem
            CalCounterTheme(loaded.theme, loaded.wallpaperColours, loaded.energyUnit, loaded.view) {
                BetweenTheSides {
                    if (problem != null) {
                        AfterAProblemScreen(app, problem) { carryOnAfter(problem) }
                    } else if (loaded.setupDone) {
                        AppRoot(app, request) { request = null }
                    } else {
                        FirstRunScreen(app, loaded)
                    }
                }
            }
        }
        lifecycleScope.launch(app.onFailure) { lastEnding = LastEnding(app.problems.unseen()) }
        lifecycleScope.launch(app.onFailure) { saySomethingAtMostOnce() }
    }

    private fun carryOnAfter(problem: Problem) {
        lastEnding = LastEnding(problem = null)
        app.scope.launch { app.problems.setSeen(problem) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        read(intent)?.let { request = it }
    }

    private fun read(intent: Intent): LaunchRequest? = when (intent.action) {
        ACTION_SCAN -> LaunchRequest.Scan(ScanMode.Barcode, readMealAndDay(intent))
        ACTION_PHOTO -> LaunchRequest.Scan(ScanMode.Photo)
        ACTION_ADD -> {
            val words = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (words != null) LaunchRequest.Spoken(words.take(LONGEST_MEAL_IN_WORDS)) else readMealAndDay(intent)?.let { LaunchRequest.Meal(it) } ?: LaunchRequest.Search("")
        }
        Intent.ACTION_SEND -> readShare(intent)
        else -> null
    }

    private fun readMealAndDay(intent: Intent): Target? =
        if (intent.hasExtra(EXTRA_MEAL) && intent.hasExtra(EXTRA_DAY)) Target(intent.getLongExtra(EXTRA_DAY, 0), intent.getLongExtra(EXTRA_MEAL, 0)) else null

    private fun readShare(intent: Intent): LaunchRequest? {
        if (intent.type?.startsWith("image/") == true) {
            return IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { LaunchRequest.Photo(it) }
        }
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() } ?: return null
        val link = SharedLink.parse(text, intent.getStringExtra(Intent.EXTRA_SUBJECT))
        val recipe = if (RecipeTextParser.looksLikeRecipe(text)) RecipeTextParser.parse(text) else null
        return when {
            recipe != null -> LaunchRequest.Cook(recipe)
            link != null -> LaunchRequest.Link(link)
            else -> LaunchRequest.Search(text.take(LONGEST_MEAL_IN_WORDS))
        }
    }

    private suspend fun saySomethingAtMostOnce() {
        val settings = app.settings.current()
        when {
            settings.openedVersion != BuildConfig.VERSION_NAME -> sayItWasUpdated(settings)
            settings.backupFailed && isOver(settings.lastBackup, days = 7) -> sayBackupIsOld(settings)
            settings.checkUpdates && isOver(settings.lastUpdateCheck, days = 1) -> offerUpdate()
        }
    }

    private suspend fun sayItWasUpdated(settings: Settings) {
        app.settings.update { it.copy(openedVersion = BuildConfig.VERSION_NAME) }
        app.updater.removeDownloads()
        val isNewHere = !settings.setupDone
        if (isNewHere) return
        app.messages.show("CalCounter is now version ${BuildConfig.VERSION_NAME}", "What's new") { open("https://github.com/oliverinhalo/CalCounter/releases/tag/v${BuildConfig.VERSION_NAME}") }
    }

    private fun sayBackupIsOld(settings: Settings) =
        app.messages.show("Your last backup is from ${momentText(settings.lastBackup)}", "Try now") {
            app.messages.show(if (app.autoBackup.saveIfOn()) "Backup saved" else "That didn't work. To choose another file, turn it off and on in Settings under Backup.")
        }

    private suspend fun offerUpdate() {
        val update = try {
            app.updater.look()
        } catch (_: IOException) {
            return // The next start tries again.
        } ?: return
        val isOnItsWay = app.updater.willInstallByItself(update)
        if (isOnItsWay) UpdateWorker.installSoon(this)
        app.messages.show(if (isOnItsWay) "Version ${update.version} installs when you leave the app" else "Version ${update.version} is ready", "Show") { app.updater.isShown.value = true }
    }

    private fun isOver(since: Long, days: Long) = System.currentTimeMillis() - since >= TimeUnit.DAYS.toMillis(days)

    private fun open(page: String) = startActivity(Intent(Intent.ACTION_VIEW, page.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    /** @property problem null when the app ended as it should, the time before this one. */
    private class LastEnding(val problem: Problem?)

    companion object {
        const val ACTION_SCAN = "app.calcounter.SCAN"
        const val ACTION_ADD = "app.calcounter.ADD"
        const val ACTION_PHOTO = "app.calcounter.PHOTO"
        const val EXTRA_MEAL = "meal"
        const val EXTRA_DAY = "day"

        const val LONGEST_MEAL_IN_WORDS = 300
    }
}
