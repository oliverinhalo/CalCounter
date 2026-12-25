package app.calcounter

import app.calcounter.ui.Target
import app.calcounter.ui.food.PortionScreenState
import app.calcounter.ui.food.PortionViewModel
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class PortionTest : AppTest() {
    private fun open(slug: String) = PortionViewModel(app, "cofid:$slug", Target(LocalDate.of(2026, 12, 23).toEpochDay(), 1), entryId = 0).also { screen ->
        waitUntil("the food") { screen.state is PortionScreenState.Ready }
    }

    private val PortionViewModel.shown get() = assertIs<PortionScreenState.Ready>(state).value

    private fun PortionViewModel.choose(measure: String) = setMeasure(shown.measures.first { it.label == measure })

    private fun PortionViewModel.type(amount: String): String {
        amount.indices.forEach { setAmount(amount.take(it + 1)) }
        return "${shown.amount} ${shown.measure.label}"
    }

    @Test
    fun `a number that can only be a weight is one`() {
        val chicken = open("chicken-breast-skinless")
        assertEquals(false, chicken.shown.measure.isWeight)
        assertEquals("180 g", chicken.type("180"))
        val measure = chicken.shown.measures[1]
        chicken.setMeasure(measure)
        assertEquals("1 ${measure.label}", "${chicken.shown.amount} ${chicken.shown.measure.label}")
        assertEquals("12 ${measure.label}", chicken.type("12"))
        assertNull(chicken.shown.probablyGrams)
    }

    @Test
    fun `a number that may be a count is asked about`() {
        val almonds = open("almonds")
        almonds.choose("Almond")
        assertEquals("60 Almond", almonds.type("60"))
        assertEquals(60.0, almonds.shown.probablyGrams)
        almonds.countInGrams()
        assertEquals("60 g", "${almonds.shown.amount} ${almonds.shown.measure.label}")
    }
}
