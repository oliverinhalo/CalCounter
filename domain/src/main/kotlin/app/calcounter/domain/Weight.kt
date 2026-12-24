package app.calcounter.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class WeighIn(val day: Long, val kg: Double)

enum class WeightUnit(val label: String) {
    Kilograms("kg"), Stones("st and lb"), Pounds("lb");

    fun text(kg: Double): String {
        if (this != Stones) return "${figure(kg)} $label"
        val (stones, pounds) = stones(kg)
        return "$stones st ${oneDecimal(pounds)} lb"
    }

    fun changeWithoutSign(kg: Double): String {
        val size = abs(kg)
        if (this == Kilograms) return "${oneDecimal(size)} kg"
        return if (this == Stones && size * POUNDS_PER_KG >= POUNDS_PER_STONE) text(size) else "${oneDecimal(size * POUNDS_PER_KG)} lb"
    }

    fun figure(kg: Double): String = oneDecimal(value(kg))

    fun value(kg: Double): Double = if (this == Kilograms) kg else kg * POUNDS_PER_KG

    fun toKg(value: Double): Double = if (this == Kilograms) value else value / POUNDS_PER_KG

    companion object {
        const val POUNDS_PER_KG = 2.2046226218
        const val POUNDS_PER_STONE = 14

        val KG_OF_A_GROWN_PERSON = 30.0..300.0

        fun stones(kg: Double): Pair<Int, Double> {
            val tenthsOfPounds = (kg * POUNDS_PER_KG * 10).roundToInt()
            return tenthsOfPounds / (POUNDS_PER_STONE * 10) to tenthsOfPounds % (POUNDS_PER_STONE * 10) / 10.0
        }

        private fun oneDecimal(value: Double) = "%.1f".format(Locale.UK, value)
    }
}

/** Smooths the ups and downs of water and food, which are far larger than a day's real change. */
object WeightTrend {
    private const val SPREAD_DAYS = 5.0
    private const val REACH_DAYS = 3 * SPREAD_DAYS
    private const val STEADY_KG_PER_DAY = 0.05 / 7
    private const val FURTHEST_FORECAST_DAYS = 3 * 365

    private const val DAMPING_FOR_FEW_WEIGH_INS = 30.0

    /** Fits a line through the weigh-ins around [day], with nearer ones counting more. */
    fun at(day: Long, weighIns: List<WeighIn>): Double? {
        val near = weighIns.filter { abs(it.day - day) <= REACH_DAYS }.map { it to exp(-(it.day - day) * (it.day - day) / (2 * SPREAD_DAYS * SPREAD_DAYS)) }
        val total = near.sumOf { it.second }
        if (total == 0.0) return null
        val x = near.sumOf { (point, share) -> share * (point.day - day) } / total
        val y = near.sumOf { (point, share) -> share * point.kg } / total
        val across = near.sumOf { (point, share) -> share * (point.day - day - x) * (point.kg - y) }
        val along = near.sumOf { (point, share) -> share * (point.day - day - x) * (point.day - day - x) }
        return y - x * across / (along + DAMPING_FOR_FEW_WEIGH_INS)
    }

    fun of(weighIns: List<WeighIn>): List<WeighIn> = weighIns.map { WeighIn(it.day, at(it.day, weighIns)!!) }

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

    data class Change(val perDay: Double, val standardError: Double) {
        val perWeek: Double get() = perDay * 7
    }

    fun daysUntil(target: Double, now: Double, perDay: Double): Int? {
        val days = (target - now) / perDay
        val isSteady = abs(perDay) < STEADY_KG_PER_DAY
        return days.takeIf { !isSteady && it > 0 && it <= FURTHEST_FORECAST_DAYS }?.roundToInt()
    }
}

/** What someone really burns in a day, worked out from what they ate and what that did to their weight. */
sealed interface EnergyNeed {
    /** The true figure is within [margin] about four times out of five. */
    data class Measured(val kcal: Int, val margin: Int, val firstDay: Long, val lastDay: Long) : EnergyNeed {
        val days: Int get() = (lastDay - firstDay + 1).toInt()
    }

    data class NotYet(val moreWeighIns: Int, val moreLoggedDays: Int, val isSettling: Boolean = false) : EnergyNeed

    data object Unclear : EnergyNeed

    companion object {
        const val WINDOW_DAYS = 28
        const val SETTLING_DAYS = 7

        /** Enough of the diary to see whether it was begun just before the window. */
        const val DIARY_DAYS = WINDOW_DAYS + SETTLING_DAYS
        private const val SHORTEST_DAYS = 14
        private const val FEWEST_WEIGH_INS = 8
        private const val LOGGED_SHARE = 0.75
        private const val WIDEST_MARGIN = 350.0
        private const val FOUR_IN_FIVE = 1.28

        private const val LEAST_MARGIN = 50
        private val PLAUSIBLE = 1000.0..6000.0

        /**
         * Somebody who begins a diary, or begins again after more than a week, usually eats differently from then on. What the
         * scales show in the first week is mostly water, and would be taken for hundreds of calories burned.
         *
         * @return the first day after that, or null without a diary.
         */
        fun settledFrom(kcalByDay: Map<Long, Double>): Long? {
            val logged = kcalByDay.filterValues { it > 0 }.keys.sorted()
            val begun = logged.zipWithNext().lastOrNull { (day, next) -> next - day > SETTLING_DAYS }?.second ?: logged.firstOrNull()
            return begun?.plus(SETTLING_DAYS)
        }

        /** @param kcalByDay of the last [DIARY_DAYS] days. */
        fun measure(weighIns: List<WeighIn>, kcalByDay: Map<Long, Double>, today: Long): EnergyNeed {
            val settledFrom = settledFrom(kcalByDay) ?: (today + SETTLING_DAYS)
            val recent = weighIns.filter { it.day in maxOf(today - WINDOW_DAYS, settledFrom)..today }.sortedBy { it.day }
            val first = recent.firstOrNull()?.day ?: today
            val lastBeforeWeighIn = (recent.lastOrNull()?.day ?: today) - 1
            val logged = kcalByDay.filterKeys { it in first..lastBeforeWeighIn }.values.filter { it > 0 }.sorted()
            val usual = logged.getOrNull(logged.size / 2) ?: 0.0
            val loggedInFull = logged.filter { it >= usual / 2 }
            val span = (lastBeforeWeighIn - first + 1).toInt().coerceAtLeast(0)
            val wanted = (maxOf(span, SHORTEST_DAYS) * LOGGED_SHARE).roundToInt()
            val missing = NotYet(
                moreWeighIns = maxOf(FEWEST_WEIGH_INS - recent.size, if (span < SHORTEST_DAYS) 1 else 0),
                moreLoggedDays = maxOf(wanted - loggedInFull.size, SHORTEST_DAYS - span, 0) + (settledFrom - today).toInt().coerceAtLeast(0),
                isSettling = settledFrom > today,
            )
            if (missing.moreWeighIns > 0 || missing.moreLoggedDays > 0) return missing
            val change = WeightTrend.change(recent) ?: return Unclear
            val kcal = loggedInFull.average() - change.perDay * GoalCalculator.KCAL_PER_KG
            val margin = FOUR_IN_FIVE * change.standardError * GoalCalculator.KCAL_PER_KG
            if (kcal !in PLAUSIBLE || margin > WIDEST_MARGIN) return Unclear
            return Measured(toTen(kcal), maxOf(toTen(margin), LEAST_MARGIN), first, lastBeforeWeighIn)
        }

        private fun toTen(value: Double) = (value / 10).roundToInt() * 10
    }
}
