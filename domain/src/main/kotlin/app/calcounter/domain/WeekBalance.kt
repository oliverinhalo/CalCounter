package app.calcounter.domain

import kotlin.math.abs
import kotlin.math.roundToInt

/** @property kcalPerDayLeft evens out the week, and is null when that is too far from the goal to be good advice. */
data class WeekBalance(val kcalUnderGoal: Double, val finishedDays: Int, val kcalPerDayLeft: Int?) {
    val isEven: Boolean get() = abs(kcalUnderGoal) < KCAL_A_DAY_WITHIN_WEIGHING_ERROR * finishedDays

    class Day(val goal: Double, val eaten: Double)

    companion object {
        private const val KCAL_A_DAY_WITHIN_WEIGHING_ERROR = 50.0

        /** Going hungry for a big meal helps nobody, and neither does a feast. */
        private val SENSIBLE_CHANGE_OF_GOAL = -0.1..0.25

        fun of(finished: List<Day>, goalsStillToCome: List<Double>): WeekBalance? {
            val loggedInFull = finished.filter { it.goal > 0 && it.eaten >= it.goal / 2 }
            if (loggedInFull.isEmpty() || goalsStillToCome.isEmpty()) return null
            val under = loggedInFull.sumOf { it.goal - it.eaten }
            val goal = goalsStillToCome.average()
            val change = under / goalsStillToCome.size
            return WeekBalance(under, loggedInFull.size, if (change / goal in SENSIBLE_CHANGE_OF_GOAL) ((goal + change) / 10).roundToInt() * 10 else null)
        }
    }
}
