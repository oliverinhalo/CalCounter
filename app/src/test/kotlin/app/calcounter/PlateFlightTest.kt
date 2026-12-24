package app.calcounter

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.calcounter.domain.FoodPicture
import app.calcounter.ui.components.FoodLine
import app.calcounter.ui.components.FoodPlate
import app.calcounter.ui.components.LocalPlateFlight
import app.calcounter.ui.components.PlateFlight
import app.calcounter.ui.components.PlateInTheAir
import app.calcounter.ui.components.landingPlace
import app.calcounter.ui.theme.CalCounterTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlateFlightTest {
    @get:Rule val compose = createComposeRule()

    private val banana = FoodPicture.of("Banana")
    private val flight = PlateFlight()
    private var isOpen by mutableStateOf(false)

    private fun show(foodScreen: @Composable () -> Unit) = compose.setContent {
        CalCounterTheme {
            CompositionLocalProvider(LocalPlateFlight provides flight) {
                if (isOpen) foodScreen() else FoodLine("Banana", banana, "100 g", onClick = { isOpen = true })
            }
            PlateInTheAir(flight)
        }
    }

    @Test
    fun `the tapped plate flies until it has landed on the food's screen`() {
        show {
            LaunchedEffect(Unit) { flight.fly() }
            FoodPlate(banana, Modifier.landingPlace())
        }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Banana").performClick()
        compose.mainClock.advanceTimeBy(50)
        val start = flight.place()
        assertEquals(banana, flight.picture)
        compose.mainClock.advanceTimeBy(100)
        assertNotEquals(start, flight.place())
        compose.mainClock.advanceTimeBy(2_000)
        assertNull(flight.picture)
    }

    @Test
    fun `a plate that has nowhere to land goes away`() {
        show { LaunchedEffect(Unit) { flight.fly() } }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Banana").performClick()
        compose.mainClock.advanceTimeBy(100)
        assertEquals(banana, flight.picture)
        compose.mainClock.advanceTimeBy(1_000)
        assertNull(flight.picture)
    }

    @Test
    fun `nothing flies unless a food was tapped`() {
        show { LaunchedEffect(Unit) { flight.fly() } }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { isOpen = true }
        compose.mainClock.advanceTimeBy(100)
        assertNull(flight.picture)
    }
}
