package app.calcounter

import android.app.Application
import android.content.Context
import android.content.Intent
import android.view.KeyCharacterMap
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.StateKind
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Uses the whole app the way a person does, from the first screen to the database. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = CalCounterApp::class)
class AppFlowTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app get() = (ApplicationProvider.getApplicationContext<Application>() as CalCounterApp).container

    private fun launch(intent: Intent.() -> Unit = {}): ActivityScenario<MainActivity> =
        ActivityScenario.launch(Intent(ApplicationProvider.getApplicationContext<Context>(), MainActivity::class.java).apply(intent))

    private fun skipSetup() = runBlocking { app.settings.update { it.copy(setupDone = true, checkUpdates = false) } }

    private fun see(matcher: SemanticsMatcher) = await(matcher.description) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    /** Says what was on the screen when something never appears. */
    private fun await(what: String, condition: () -> Boolean) = try {
        compose.waitUntil(8_000) {
            // Lets the app's own main thread carry on between looks.
            compose.waitForIdle()
            condition()
        }
    } catch (e: ComposeTimeoutException) {
        throw AssertionError("Never saw: $what\n" + compose.onAllNodes(isRoot()).printToString(maxDepth = 40), e)
    }

    private fun see(text: String) = see(hasText(text))

    private fun tap(matcher: SemanticsMatcher) {
        see(matcher)
        compose.onAllNodes(matcher).onFirst().performClick()
    }

    private fun tap(text: String) = tap(hasText(text))

    private fun diary(): List<DiaryEntryEntity> = runBlocking { app.diary.observeDay(LocalDate.now()).first() }

    private fun find(food: String, name: String) {
        tap("Add food")
        see(hasSetTextAction())
        compose.onNode(hasSetTextAction()).performTextInput(food)
        tap(name)
        see(hasText("Add,", substring = true))
    }

    private fun addButton() = hasText("Add,", substring = true)

    @Test
    fun `first run, then logging a cooked food`() {
        runBlocking { app.settings.update { it.copy(setupDone = false, checkUpdates = false) } }
        launch().use {
            tap("Type it in")
            tap("Start tracking")
            find("chicken breast", "Chicken breast, skinless")
            tap("Grilled")
            // Straight from the scale, while the portion is still counted in breasts.
            compose.onNode(hasSetTextAction()).performTextReplacement("150")
            tap("Use 150 g")
            tap(addButton())
            await("diary change") { diary().isNotEmpty() }
            val entry = diary().single()
            assertEquals("Grilled", entry.stateLabel)
            assertEquals(150.0, entry.grams)
            tap(hasContentDescription("Back"))
            see("150 g")
        }
    }

    @Test
    fun `tapping add twice logs once`() {
        skipSetup()
        launch().use {
            find("banana", "Banana")
            val button = compose.onNode(addButton())
            button.performTouchInput {
                down(center); up()
                advanceEventTime(40)
                down(center); up()
            }
            await("diary change") { diary().isNotEmpty() }
            see("Food, brand or meal")
            assertEquals(1, diary().size)
        }
    }

    @Test
    fun `correcting a food from the diary changes the entry instead of adding one`() {
        skipSetup()
        launch().use {
            find("banana", "Banana")
            tap(addButton())
            await("diary change") { diary().size == 1 }
            tap(hasContentDescription("Back"))
            tap("Banana")
            tap(hasContentDescription("Edit this food"))
            see(hasText("Name"))
            compose.onNode(hasText("Name") and hasSetTextAction()).performTextReplacement("Red banana")
            tap("Save food")
            tap(hasText("Save,", substring = true))
            await("diary change") { diary().single().name == "Red banana" }
        }
    }

    @Test
    fun `a swiped entry comes back in full when undone`() {
        skipSetup()
        launch().use {
            find("banana", "Banana")
            tap(addButton())
            await("diary change") { diary().size == 1 }
            tap(hasContentDescription("Back"))
            see("Banana")
            compose.onNode(hasText("Banana")).performTouchInput { swipeLeft() }
            await("diary change") { diary().isEmpty() }
            see("Removed Banana")
            tap("Undo")
            await("diary change") { diary().size == 1 }
            tap("Banana")
            see(hasText("Save,", substring = true))
            assertEquals(1, diary().size)
        }
    }

    @Test
    fun `fast typing keeps every letter in order`() {
        skipSetup()
        launch().use {
            tap("Add food")
            typeFast("chicken breast")
            see(hasSetTextAction() and hasText("chicken breast"))
            tap("Chicken breast, skinless")
            see(hasText("Add,", substring = true))
            // Tapping the amount selects it, so typing replaces it.
            tap(hasSetTextAction())
            typeFast("1875")
            see(hasSetTextAction() and hasText("1875"))
        }
    }

    /** A key every frame through the keyboard, without waiting for the app to catch up. */
    private fun typeFast(text: String) {
        see(hasSetTextAction() and isFocused())
        val keys = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(text.toCharArray())
        compose.mainClock.autoAdvance = false
        keys.forEach { key ->
            compose.onNode(hasSetTextAction()).performKeyPress(KeyEvent(key))
            if (key.action == android.view.KeyEvent.ACTION_UP) compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun `cooking adds the oil and the next food is suggested`() {
        skipSetup()
        launch().use {
            find("chicken breast", "Chicken breast, skinless")
            compose.onNode(hasSetTextAction()).performTextReplacement("180")
            tap("Use 180 g")
            scrollTo("Stainless steel pan")
            tap("Stainless steel pan")
            scrollTo("15 g")
            tap("15 g")
            tap(addButton())
            await("diary change") { diary().isNotEmpty() }
            val chicken = diary().single()
            assertEquals("stainless", chicken.cooking?.method)
            assertEquals(listOf(AdditionRole.Fat to 7.0, AdditionRole.Baste to 15.0, AdditionRole.Salt to 0.9, AdditionRole.Pepper to 0.2), chicken.cooking?.additions?.map { it.role to it.grams })
            assertEquals(chicken.nutrients.kcal, chicken.foodNutrients.kcal + chicken.cooking!!.toPlan().cooking.nutrients.kcal, 1e-6)

            see("Goes with chicken breast")
            tap(hasContentDescription("Add White rice, basmati", substring = true))
            await("diary change") { diary().size == 2 }
            val rice = diary().last()
            assertEquals("White rice, basmati" to StateKind.Uncooked, rice.name to rice.stateKind)
            assertTrue(rice.grams in 50.0..80.0, "a normal helping, weighed dry, not ${rice.grams} g")

            // Opening it again shows the same choices, and saving changes nothing.
            tap(hasContentDescription("Back"))
            tap("Chicken breast, skinless")
            see("What did you cook it in?")
            tap(hasText("Save,", substring = true))
            await("diary") { compose.onAllNodes(hasText("Add food")).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(chicken.cooking, diary().first().cooking)
            assertEquals(chicken.nutrients.kcal, diary().first().nutrients.kcal, 1e-6)
        }
    }

    private fun scrollTo(text: String) {
        see(hasText(text))
        compose.onAllNodes(hasText(text)).onFirst().performScrollTo()
    }

    @Test
    fun `a shared shop link opens its page`() {
        skipSetup()
        launch {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Heinz Baked Beans 415g https://www.ocado.com/products/heinz-baked-beans-415g-1234")
        }.use { see("From Ocado") }
    }

    @Test
    fun `shared words are searched for`() {
        skipSetup()
        launch {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "greek yogurt")
        }.use { see(hasText("yogurt", substring = true, ignoreCase = true) and !hasSetTextAction()) }
    }

    @Test
    fun `the scan shortcut asks for the camera`() {
        skipSetup()
        launch { action = MainActivity.ACTION_SCAN }.use { see("CalCounter needs the camera to scan") }
    }
}
