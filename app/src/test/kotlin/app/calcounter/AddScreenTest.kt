package app.calcounter

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.ui.Target
import app.calcounter.ui.add.AddActions
import app.calcounter.ui.add.AddContent
import app.calcounter.ui.add.AddNavigation
import app.calcounter.ui.add.SearchState
import app.calcounter.ui.add.ShelfState
import app.calcounter.ui.inWords
import app.calcounter.ui.theme.CalCounterTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AddScreenTest {
    @get:Rule val compose = createComposeRule()

    private class Keyboard : SoftwareKeyboardController {
        var timesHidden = 0
        override fun show() = Unit
        override fun hide() {
            timesHidden++
        }
    }

    @Test
    fun `the keyboard makes room for the lists`() {
        val keyboard = Keyboard()
        compose.setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                CalCounterTheme {
                    AddContent(
                        Target(20_000, 1), listOf(MealSlotEntity(1, "Breakfast", MealKind.Breakfast, 8 * 60)), SearchState(), ShelfState(ready = true), null, 0.0, false,
                        AddNavigation({}, { _, _, _ -> }, {}, {}, { _, _ -> }), AddActions(),
                    )
                }
            }
        }
        compose.onNodeWithText("Favourites").performClick()
        compose.runOnIdle { assertEquals(1, keyboard.timesHidden) }
        compose.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        compose.runOnIdle { assertEquals(2, keyboard.timesHidden) }
    }

    @Test
    fun `lists read as a sentence`() {
        assertEquals("", emptyList<String>().inWords())
        assertEquals("lunch", listOf("lunch").inWords())
        assertEquals("lunch and dinner", listOf("lunch", "dinner").inWords())
        assertEquals("lunch, snacks and dinner", listOf("lunch", "snacks", "dinner").inWords())
    }
}
