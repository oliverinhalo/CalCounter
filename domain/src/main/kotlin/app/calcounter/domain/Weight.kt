package app.calcounter.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What someone weighed on one day, counted from 1970. */
data class WeighIn(val day: Long, val kg: Double)

enum class WeightUnit(val label: String) {
    Kilograms("kg"), Stones("st and lb"), Pounds("lb");

    /** "78.4 kg", "12 st 4.8 lb", "172.8 lb". */
    fun text(kg: Double): String {
        if (this != Stones) return "${figure(kg)} $label"
        val (stones, pounds) = stones(kg)
        return "$stones st ${oneDecimal(pounds)} lb"
    }

    /** A gain or loss, without its sign. Half a stone reads better as pounds. */
    fun change(kg: Double): String {
        val size = abs(kg)
        if (this == Kilograms) return "${oneDecimal(size)} kg"
        return if (this == Stones && size * POUNDS_PER_KG >= POUNDS_PER_STONE) text(size) else "${oneDecimal(size * POUNDS_PER_KG)} lb"
    }

    /** The number for a scale or a text box; of stones, the pounds that make up the whole weight. */
    fun figure(kg: Double): String = oneDecimal(value(kg))

    fun value(kg: Double): Double = if (this == Kilograms) kg else kg * POUNDS_PER_KG

    fun toKg(value: Double): Double = if (this == Kilograms) value else value / POUNDS_PER_KG

    companion object {
        const val POUNDS_PER_KG = 2.2046226218
        const val POUNDS_PER_STONE = 14

        /** What a grown person can weigh. */
        val POSSIBLE_KG = 30.0..300.0

        /** Rounded together, so that 13.96 lb becomes the next stone and not "14.0 lb". */
        fun stones(kg: Double): Pair<Int, Double> {
            val tenths = (kg * POUNDS_PER_KG * 10).roundToInt()
            return tenths / (POUNDS_PER_STONE * 10) to tenths % (POUNDS_PER_STONE * 10) / 10.0
        }

        private fun oneDecimal(value: Double) = "%.1f".format(Locale.UK, value)
    }
}

/** Sees through the daily ups and downs of water and food, which are far larger than a day's real change. */
object WeightTrend {
    private const val SPREAD_DAYS = 5.0
    private const val REACH_DAYS = 3 * SPREAD_DAYS

    /** Keeps a line through two or three weigh-ins from swinging with every one of them. */
    private const val CAUTION = 30.0

    /** What the scale would show on [day] without the noise: a line through the weigh-ins around it, nearer ones counting more. */
    fun at(day: Long, weighIns: List<WeighIn>): Double? {
        val near = weighIns.filter { abs(it.day - day) <= REACH_DAYS }.map { it to exp(-(it.day - day) * (it.day - day) / (2 * SPREAD_DAYS * SPREAD_DAYS)) }
        val total = near.sumOf { it.second }
        if (total == 0.0) return null
        val x = near.sumOf { (point, share) -> share * (point.day - day) } / total
        val y = near.sumOf { (point, share) -> share * point.kg } / total
        val across = near.sumOf { (point, share) -> share * (point.day - day - x) * (point.kg - y) }
        val along = near.sumOf { (point, share) -> share * (point.day - day - x) * (point.day - day - x) }
        return y - x * across / (along + CAUTION)
    }

    fun of(weighIns: List<WeighIn>): List<WeighIn> = weighIns.map { WeighIn(it.day, at(it.day, weighIns)!!) }

    /** The steady change a day over all of [weighIns], and how far off that may be. Null when there are too few to tell. */
    fun change(weighIns: List<WeighIn>): Change? {
        if (weighIns.size < 4) return null
        val x = weighIns.map { it.day.toDouble() }.average()
        val y = weighIns.map { it.kg }.average()
        val along = weighIns.sumOf { (it.day - x) * (it.day - x) }
        if (along == 0.0) return null
        val slope = weighIns.sumOf { (it.day - x) * (it.kg - y) } / along
        val left = weighIns.sumOf { val miss = it.kg - y - slope * (it.day - x); miss * miss }
        return Change(slope, sqrt(left / (weighIns.size - 2) / along))
    }

    /** @property error one standard error of [perDay]. */
    data class Change(val perDay: Double, val error: Double) {
        val perWeek: Double get() = perDay * 7
    }

    /** Days until [target] at this pace; null when the weight is steady, going the other way or years off. */
    fun daysUntil(target: Double, now: Double, perDay: Double): Int? {
        val days = (target - now) / perDay
        return days.takeIf { abs(perDay) >= 0.05 / 7 && it > 0 && it <= 3 * 365 }?.roundToInt()
    }
}

/** What someone really burns in a day, worked out from what they ate and what that did to their weight. */
sealed interface EnergyNeed {
    /**
     * @property margin the true figure is this close about four times out of five.
     * @property first the day it was measured from, up to and including [last].
     */
    data class Measured(val kcal: Int, val margin: Int, val first: Long, val last: Long) : EnergyNeed {
        val days: Int get() = (last - first + 1).toInt()
    }

    /** How many more weigh-ins, and more days with all food logged, are needed. */
    data class NotYet(val weighIns: Int, val loggedDays: Int) : EnergyNeed

    /** There is enough to go on, but it doesn't add up to a figure worth trusting. */
    data object Unclear : EnergyNeed

    companion object {
        const val WINDOW_DAYS = 28
        private const val SHORTEST_DAYS = 14
        private const val FEWEST_WEIGH_INS = 8
        private const val LOGGED_SHARE = 0.75
        private const val WIDEST_MARGIN = 350.0
        private const val FOUR_IN_FIVE = 1.28

        /** Even perfect scales can't make up for the odd forgotten biscuit. */
        private const val LEAST_MARGIN = 50
        private val PLAUSIBLE = 1000.0..6000.0

        /**
         * @param eaten the energy logged on each day. A day with less than half the usual was not logged in full and is left out.
         * @param today isn't over yet, so only the weight of today counts.
         */
        fun measure(weighIns: List<WeighIn>, eaten: Map<Long, Double>, today: Long): EnergyNeed {
            val recent = weighIns.filter { it.day in today - WINDOW_DAYS..today }.sortedBy { it.day }
            val first = recent.firstOrNull()?.day ?: today
            // Food eaten after the last weigh-in hasn't been weighed.
            val last = (recent.lastOrNull()?.day ?: today) - 1
            val logged = eaten.filterKeys { it in first..last }.values.filter { it > 0 }.sorted()
            val usual = logged.getOrNull(logged.size / 2) ?: 0.0
            val full = logged.filter { it >= usual / 2 }
            val span = (last - first + 1).toInt().coerceAtLeast(0)
            val wanted = (maxOf(span, SHORTEST_DAYS) * LOGGED_SHARE).roundToInt()
            val missing = NotYet(
                weighIns = maxOf(FEWEST_WEIGH_INS - recent.size, if (span < SHORTEST_DAYS) 1 else 0),
                loggedDays = maxOf(wanted - full.size, SHORTEST_DAYS - span, 0),
            )
            if (missing.weighIns > 0 || missing.loggedDays > 0) return missing
            val change = WeightTrend.change(recent) ?: return Unclear
            val kcal = full.average() - change.perDay * GoalCalculator.KCAL_PER_KG
            val margin = FOUR_IN_FIVE * change.error * GoalCalculator.KCAL_PER_KG
            if (kcal !in PLAUSIBLE || margin > WIDEST_MARGIN) return Unclear
            return Measured(toTen(kcal), maxOf(toTen(margin), LEAST_MARGIN), first, last)
        }

        private fun toTen(value: Double) = (value / 10).roundToInt() * 10
    }
}
