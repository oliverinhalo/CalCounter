package app.calcounter.domain

/**
 * Nutrient amounts in grams, plus energy in kilocalories.
 *
 * The four headline values are always known. The rest are nullable because "not stated" and "zero" are different
 * facts, and the app must never present the first as the second.
 */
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

    /** Optional nutrients are summed over the foods that state them, so a total is a lower bound when some don't. */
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

    /** Nutrients in [grams] of a food for which this object holds the values per 100 g. */
    fun forGrams(grams: Double): Nutrients = this * (grams / 100.0)

    /** Energy implied by the macronutrients, using the factors printed food labels are required to use. */
    val energyFromMacros: Double
        get() = 4 * protein + 4 * carbs + 9 * fat + 2 * (fibre ?: 0.0)

    /** True when stated energy and macronutrients agree closely enough to rule out a misread digit. */
    fun isConsistent(): Boolean {
        val expected = energyFromMacros
        return kotlin.math.abs(expected - kcal) <= maxOf(15.0, 0.12 * maxOf(expected, kcal))
    }

    companion object {
        val Zero = Nutrients(0.0, 0.0, 0.0, 0.0)
        const val KJ_PER_KCAL = 4.184

        private fun sumKnown(a: Double?, b: Double?): Double? = when {
            a == null -> b
            b == null -> a
            else -> a + b
        }
    }
}

fun Iterable<Nutrients>.total(): Nutrients = fold(Nutrients.Zero, Nutrients::plus)
