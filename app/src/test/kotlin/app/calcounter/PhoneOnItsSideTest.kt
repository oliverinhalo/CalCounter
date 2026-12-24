package app.calcounter

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextReplacement
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import kotlin.test.Test
import kotlin.test.assertTrue
import org.robolectric.annotation.Config

/** With the camera on the left, Samsung's three buttons on the right, and a keyboard that takes half of the height. */
@Config(qualifiers = "w892dp-h412dp-land-xxhdpi")
class PhoneOnItsSideTest : AppTest() {
    private fun ActivityScenario<MainActivity>.show(keyboard: Boolean) = onActivity { activity ->
        fun Float.px() = (this * activity.resources.displayMetrics.density).toInt()
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, STATUS_BAR.px(), 0, 0))
            .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(CAMERA.px(), 0, 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, BUTTONS.px(), 0))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, if (keyboard) KEYBOARD.px() else 0))
            .setVisible(WindowInsetsCompat.Type.ime(), keyboard)
        ViewCompat.dispatchApplyWindowInsets(activity.window.decorView, insets.build())
    }

    private fun whereIs(matcher: SemanticsMatcher): Rect {
        see(matcher)
        val node = compose.onAllNodes(matcher).onFirst().fetchSemanticsNode()
        val density = node.layoutInfo.density.density
        return with(node.boundsInRoot) { Rect(left / density, top / density, right / density, bottom / density) }
    }

    private val aboveTheKeyboard = Rect(CAMERA, STATUS_BAR, 892 - BUTTONS, 412 - KEYBOARD)

    private operator fun Rect.contains(other: Rect) = other.width > 0 && other.height > 0 && intersect(other) == other

    @Test
    fun `an amount is in sight while it is typed`() {
        skipSetup()
        launch().use { phone ->
            see("Add food")
            phone.show(keyboard = false)
            find("banana", "Banana")
            phone.show(keyboard = true)
            compose.onNode(hasSetTextAction()).performTextReplacement("2")
            val field = whereIs(hasSetTextAction())
            assertTrue(field in aboveTheKeyboard, "The amount is at $field")
            phone.show(keyboard = false)
            tap(addButton)
            await("two bananas") { diary().singleOrNull()?.quantity == 2.0 }
        }
    }

    @Test
    fun `results are in sight while a food is typed`() {
        skipSetup()
        launch().use { phone ->
            see("Add food")
            phone.show(keyboard = true)
            tap("Add food")
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextReplacement("banana")
            val search = whereIs(hasSetTextAction())
            val result = whereIs(hasText("Banana"))
            assertTrue(search in aboveTheKeyboard && result in aboveTheKeyboard, "The search is at $search and the result at $result")
        }
    }

    @Test
    fun `nothing is under the camera or the buttons`() {
        skipSetup()
        launch().use { phone ->
            see("Add food")
            phone.show(keyboard = false)
            for (matcher in listOf("Previous day", "More").map { hasContentDescription(it) } + listOf("Diary", "Settings").map { hasText(it) }) {
                val at = whereIs(matcher)
                assertTrue(at.left >= CAMERA && at.right <= 892 - BUTTONS, "${matcher.description} is at $at")
            }
        }
    }

    private companion object {
        const val STATUS_BAR = 24f
        const val CAMERA = 30f
        const val BUTTONS = 48f
        const val KEYBOARD = 210f
    }
}
