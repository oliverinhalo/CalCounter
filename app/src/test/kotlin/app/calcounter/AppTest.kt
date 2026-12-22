package app.calcounter

import android.app.Application
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ApplicationProvider
import app.calcounter.data.db.DiaryEntryEntity
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The whole app, with ways to look for things on its screens and tap them. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = CalCounterApp::class)
abstract class AppTest {
    @get:Rule val compose = createEmptyComposeRule()

    protected val app get() = (ApplicationProvider.getApplicationContext<Application>() as CalCounterApp).container

    /** Every test in a run shares one settings file, so an app that is left running would act on the next test's settings. */
    @AfterTest
    fun endApp() = app.scope.cancel()

    protected fun skipSetup() = runBlocking { app.settings.update { it.copy(setupDone = true, checkUpdates = false) } }

    protected fun see(matcher: SemanticsMatcher) = await(matcher.description) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    /** Says what was on the screen when something never appears. */
    protected fun await(what: String, condition: () -> Boolean) = try {
        compose.waitUntil(8_000) {
            // Lets the app's own main thread carry on between looks.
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

    protected fun diary(): List<DiaryEntryEntity> = runBlocking { app.diary.observeDay(LocalDate.now()).first() }
}
