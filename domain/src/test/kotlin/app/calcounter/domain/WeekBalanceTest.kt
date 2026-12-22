package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WeekBalanceTest {
    private fun day(eaten: Int, goal: Int = 2000) = WeekBalance.Day(goal.toDouble(), eaten.toDouble())

    @Test
    fun `what wasn't eaten is shared by the days that are left`() {
        val balance = WeekBalance.of(listOf(day(1700), day(1900)), List(5) { 2000.0 })!!
        assertEquals(400.0, balance.kcalUnderGoal)
        assertEquals(2080, balance.kcalPerDayLeft)
        assertFalse(balance.isEven)
    }

    @Test
    fun `a little too much can be made up for, a lot is let go`() {
        assertEquals(1900, WeekBalance.of(listOf(day(2500)), List(5) { 2000.0 })!!.kcalPerDayLeft)
        assertNull(WeekBalance.of(listOf(day(3500)), List(5) { 2000.0 })!!.kcalPerDayLeft)
        assertNull(WeekBalance.of(List(6) { day(2100) }, listOf(2000.0))!!.kcalPerDayLeft, "one day can't carry the whole week")
    }

    @Test
    fun `nobody is told to feast on the last day`() {
        assertNull(WeekBalance.of(List(6) { day(1700) }, listOf(2000.0))!!.kcalPerDayLeft)
        assertEquals(2500, WeekBalance.of(listOf(day(1500)), listOf(2000.0))!!.kcalPerDayLeft)
    }

    @Test
    fun `days with other goals count with their own`() {
        val balance = WeekBalance.of(listOf(day(2000)), listOf(2000.0, 2000.0, 2000.0, 2000.0, 2500.0, 2500.0))!!
        assertTrue(balance.isEven)
        assertEquals(2170, balance.kcalPerDayLeft)
    }

    @Test
    fun `a day that wasn't logged in full doesn't count as eating little`() {
        assertNull(WeekBalance.of(listOf(day(300), day(0)), List(5) { 2000.0 }))
        assertEquals(1, WeekBalance.of(listOf(day(300), day(1800)), List(5) { 2000.0 })!!.finishedDays)
    }

    @Test
    fun `nothing to say on the first or after the last day`() {
        assertNull(WeekBalance.of(emptyList(), List(7) { 2000.0 }))
        assertNull(WeekBalance.of(List(7) { day(1900) }, emptyList()))
    }
}
