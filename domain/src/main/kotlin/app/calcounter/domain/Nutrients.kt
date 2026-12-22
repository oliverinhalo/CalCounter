package app.calcounter.domain

import kotlin.math.abs

/** In grams. Null means that the value isn't stated, which the app must never show as zero. */
data class Nutrients(
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val sugar: Double? = null,
    val saturates: Double? = null,
    val fibre: Double? = null,
    val salt: Double? = null,
) {
    operator fun times(factor: Double) = Nutrients(
        kcal = kcal * factor,
        protein = protein * factor,
        carbs = carbs * factor,
        fat = fat * factor,
        sugar = sugar?.times(factor),
        saturates = saturates?.times(factor),
        fibre = fibre?.times(factor),
        salt = salt?.times(factor),
    )

    /** Sums what is stated, so the total of a nutrient that some foods don't state is a lower bound. */
    operator fun plus(other: Nutrients) = Nutrients(
        kcal = kcal + other.kcal,
        protein = protein + other.protein,
        carbs = carbs + other.carbs,
        fat = fat + other.fat,
        sugar = sumKnown(sugar, other.sugar),
        saturates = sumKnown(saturates, other.saturates),
        fibre = sumKnown(fibre, other.fibre),
        salt = sumKnown(salt, other.salt),
    )

    /** For an object that holds the values of 100 g. */
    fun forGrams(grams: Double): Nutrients = this * (grams / 100.0)

    /** Uses the factors that food labels are required to use. */
    val energyFromMacros: Double
        get() = 4 * protein + 4 * carbs + 9 * fat + 2 * (fibre ?: 0.0)

    fun energyMatchesMacros(): Boolean {
        val expected = energyFromMacros
        return abs(expected - kcal) <= maxOf(15.0, 0.12 * maxOf(expected, kcal))
    }

    companion object {
        val Zero = Nutrients(0.0, 0.0, 0.0, 0.0)
        const val KJ_PER_KCAL = 4.184
        const val SALT_PER_SODIUM = 2.5

        private fun sumKnown(a: Double?, b: Double?): Double? = when {
            a == null -> b
            b == null -> a
            else -> a + b
        }
    }
}

fun Iterable<Nutrients>.total(): Nutrients = fold(Nutrients.Zero, Nutrients::plus)
