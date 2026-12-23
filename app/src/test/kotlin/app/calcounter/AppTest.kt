package app.calcounter

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.settings.Settings
import app.calcounter.domain.SaidFood
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = CalCounterApp::class)
abstract class AppTest {
    @get:Rule val compose = createEmptyComposeRule()

    protected val app get() = (ApplicationProvider.getApplicationContext<Application>() as CalCounterApp).container

    /** On a phone, a provider in the manifest does this before the app starts. */
    @BeforeTest
    fun startWorkManager() {
        if (!WorkManager.isInitialized()) WorkManager.initialize(app.context, Configuration.Builder().build())
    }

    protected open val problemsAreExpected = false

    /** Every test in a run shares one settings file, so an app that is left running would act on the next test's settings. */
    @AfterTest
    fun endApp() {
        app.scope.cancel()
        runBlocking { app.settings.update { Settings() } }
        Thread.setDefaultUncaughtExceptionHandler(null)
        if (!problemsAreExpected) assertEquals(emptyList(), runBlocking { app.problems.all() })
    }

    protected fun skipSetup() = runBlocking { app.settings.update { it.copy(setupDone = true, checkUpdates = false, openedVersion = BuildConfig.VERSION_NAME) } }

    protected fun see(matcher: SemanticsMatcher) = await(matcher.description) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    protected fun await(what: String, condition: () -> Boolean) = try {
        compose.waitUntil(8_000) {
            compose.waitForIdle()
            condition()
        }
    } catch (e: ComposeTimeoutException) {
        throw AssertionError("Never saw: $what\n" + compose.onAllNodes(isRoot()).printToString(maxDepth = 40), e)
    }

    protected fun see(text: String) = see(hasText(text))

    protected fun tap(matcher: SemanticsMatcher) {
        see(matcher)
        compose.onAllNodes(matcher).onFirst().performClick()
    }

    protected fun tap(text: String) = tap(hasText(text))

    /** For what happens without a screen. */
    protected fun waitUntil(what: String, condition: () -> Boolean) {
        val end = System.nanoTime() + 8_000_000_000
        while (!condition()) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
            check(System.nanoTime() < end) { "Never came: $what" }
        }
    }

    protected fun awaitNo(text: String) = await("no $text") { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty() }

    protected fun type(text: String, label: String) {
        val field = hasText(label) and hasSetTextAction()
        see(field)
        compose.onNode(field).performTextReplacement(text)
    }

    protected fun scrollTo(text: String) {
        see(text)
        compose.onAllNodes(hasText(text)).onFirst().performScrollTo()
    }

    protected fun scrollListTo(matcher: SemanticsMatcher) {
        see(hasScrollToNodeAction())
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(matcher)
    }

    protected fun launch(intent: Intent.() -> Unit = {}): ActivityScenario<MainActivity> =
        ActivityScenario.launch(Intent(ApplicationProvider.getApplicationContext<Context>(), MainActivity::class.java).apply(intent))

    protected fun find(food: String, name: String) {
        tap("Add food")
        see(hasSetTextAction())
        compose.onNode(hasSetTextAction()).performTextInput(food)
        tap(name)
        see(addButton)
    }

    protected val addButton = hasText("Add,", substring = true)

    protected fun diary(day: LocalDate = LocalDate.now()): List<DiaryEntryEntity> = runBlocking { app.diary.observeDay(day).first() }

    protected fun logged(vararg keys: String, day: LocalDate = LocalDate.now()) = runBlocking {
        val meal = app.diary.meals().first()
        app.diary.addAll(keys.mapNotNull { app.foods.get(it) }.map { app.mealReader.portion(it, SaidFood(it.name), null).toEntry(day, meal.id) })
    }
}
