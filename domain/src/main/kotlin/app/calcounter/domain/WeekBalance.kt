package app.calcounter.domain

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What the finished days of a week leave for the days that are still to come.
 *
 * @property under how much less was eaten than the goals of [days] finished days; less than nothing when it was more.
 * @property perDay what each day that is left can have for the week to come out even, or null when that is too far from the
 * goal to be good advice.
 */
data class WeekBalance(val under: Double, val days: Int, val perDay: Int?) {
    val isEven: Boolean get() = abs(under) < EVEN * days

    class Day(val goal: Double, val eaten: Double)

    companion object {
        /** Closer than this a day, the difference is within what food can be weighed to. */
        private const val EVEN = 50.0

        /** How far from the goal the days left may go, as a share of it. Going hungry for a big meal helps nobody, and neither does a feast. */
        private val SENSIBLE = -0.1..0.25

        /**
         * @param finished the days so far, without today. Those with less than half the goal weren't logged in full and don't count.
         * @param stillToCome the goals of today and the days after it.
         */
        fun of(finished: List<Day>, stillToCome: List<Double>): WeekBalance? {
            val full = finished.filter { it.goal > 0 && it.eaten >= it.goal / 2 }
            if (full.isEmpty() || stillToCome.isEmpty()) return null
            val under = full.sumOf { it.goal - it.eaten }
            val goal = stillToCome.average()
            val change = under / stillToCome.size
            return WeekBalance(under, full.size, if (change / goal in SENSIBLE) ((goal + change) / 10).roundToInt() * 10 else null)
        }
    }
}
