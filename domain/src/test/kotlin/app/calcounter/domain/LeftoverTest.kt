package app.calcounter.domain

import app.calcounter.domain.Leftover.Helping
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LeftoverTest {
    private fun left(makes: Double, vararg eaten: Pair<Long, Double>, today: Long) = Leftover.of(makes, eaten.map { (day, servings) -> Helping(day, servings) }, today)

    @Test
    fun `what was cooked and not eaten yet is left`() {
        assertEquals(Leftover(10, 3.0), left(4.0, 10L to 1.0, today = 11))
        assertEquals(Leftover(10, 1.5), left(4.0, 10L to 1.0, 11L to 1.5, today = 12))
    }

    @Test
    fun `nothing is left of a finished dish, nor of one for a single meal`() {
        assertNull(left(2.0, 10L to 1.0, 11L to 1.0, today = 12))
        assertNull(left(2.0, 10L to 1.7, today = 11))
        assertNull(left(1.0, 10L to 0.5, today = 11))
        assertNull(left(4.0, today = 11))
    }

    @Test
    fun `it is offered for as long as it keeps`() {
        assertEquals(Leftover(10, 3.0), left(4.0, 10L to 1.0, today = 14))
        assertNull(left(4.0, 10L to 1.0, today = 15))
    }

    @Test
    fun `a helping after the last batch is from a new one`() {
        assertEquals(Leftover(12, 1.0), left(2.0, 10L to 1.0, 11L to 1.0, 12L to 1.0, today = 13))
        assertEquals(Leftover(20, 3.0), left(4.0, 10L to 1.0, 20L to 1.0, today = 21))
        assertEquals(Leftover(11, 1.0), left(2.0, 10L to 3.0, 11L to 1.0, today = 12))
    }
}
