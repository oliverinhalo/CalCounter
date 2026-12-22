package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class MealReminderTest {
    private fun at(hour: Int, minute: Int = 0) = hour * 60 + minute

    @Test
    fun `an hour after the meal while habits aren't known`() {
        assertEquals(at(9), MealReminder.minuteFor(at(8), emptyList()))
        assertEquals(at(9), MealReminder.minuteFor(at(8), List(4) { at(9, 30) }), "four times isn't a habit yet")
    }

    @Test
    fun `half an hour after the usual moment once they are`() {
        assertEquals(at(10), MealReminder.minuteFor(at(8), listOf(at(9), at(9, 25), at(9, 30), at(9, 40), at(11))))
        assertEquals(at(7, 45), MealReminder.minuteFor(at(8), List(6) { at(7, 15) }), "somebody early is asked early")
    }

    @Test
    fun `catching up in the evening doesn't move breakfast to the evening`() =
        assertEquals(at(9), MealReminder.minuteFor(at(8), List(10) { at(21) }))

    @Test
    fun `never on the next day`() {
        assertEquals(at(23, 30), MealReminder.minuteFor(at(23), emptyList()))
        assertEquals(at(23, 50), MealReminder.minuteFor(at(23, 50), emptyList()))
    }
}
