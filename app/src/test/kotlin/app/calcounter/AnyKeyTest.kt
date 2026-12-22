package app.calcounter

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.calcounter.data.settings.ViewStyle
import kotlin.test.Test
import kotlinx.coroutines.runBlocking

/** One letter finds foods that nobody would search for by name, and each of them has to be drawn. */
class AnyKeyTest : AppTest() {
    private val results = hasContentDescription("Add ", substring = true)

    private fun typeEveryLetter(view: ViewStyle) {
        skipSetup()
        runBlocking { app.settings.update { it.copy(view = view) } }
        ActivityScenario.launch<MainActivity>(Intent(ApplicationProvider.getApplicationContext<Context>(), MainActivity::class.java)).use {
            tap("Add food")
            see(hasSetTextAction())
            for (key in 'a'..'z') {
                compose.onNode(hasSetTextAction()).performTextInput(key.toString())
                see(results)
                compose.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
                compose.waitForIdle()
                compose.onNode(hasSetTextAction()).performTextClearance()
                await("an empty search") { compose.onAllNodes(results).fetchSemanticsNodes().isEmpty() }
            }
        }
    }

    @Test
    fun `any letter can be typed`() = typeEveryLetter(ViewStyle.Full)

    @Test
    fun `any letter can be typed in the minimal view`() = typeEveryLetter(ViewStyle.Minimal)
}
