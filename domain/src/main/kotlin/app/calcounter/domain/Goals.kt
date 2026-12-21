package app.calcounter.domain

import kotlin.math.roundToInt

data class Goals(val kcal: Int, val protein: Int, val carbs: Int, val fat: Int) {
    val kcalFromMacros: Int get() = 4 * protein + 4 * carbs + 9 * fat

    companion object {
        /** UK reference intake for an average adult, used until the user sets their own. */
        val Default = Goals(kcal = 2000, protein = 75, carbs = 240, fat = 70)
    }
}

enum class Sex { Female, Male }

enum class Activity(val factor: Double) {
    Sedentary(1.2), Light(1.375), Moderate(1.55), Active(1.725), VeryActive(1.9)
}

/** Weekly weight change; the energy value uses the common approximation of 7,700 kcal per kilogram. */
enum class Pace(val kgPerWeek: Double) {
    LoseFaster(-0.75), Lose(-0.5), LoseSlowly(-0.25), Maintain(0.0), GainSlowly(0.25), Gain(0.5)
}

data class BodyProfile(
    val sex: Sex,
    val age: Int,
    val heightCm: Double,
    val weightKg: Double,
    val activity: Activity,
    val pace: Pace,
)

object GoalCalculator {
    private const val KCAL_PER_KG = 7700.0

    /** Mifflin-St Jeor resting energy, the equation with the best published accuracy for healthy adults. */
    fun restingEnergy(p: BodyProfile): Double =
        10 * p.weightKg + 6.25 * p.heightCm - 5 * p.age + if (p.sex == Sex.Male) 5 else -161

    /** Never suggests less than resting energy or 1,200 kcal, whichever is higher. */
    fun suggest(p: BodyProfile): Goals {
        val resting = restingEnergy(p)
        val target = resting * p.activity.factor + p.pace.kgPerWeek * KCAL_PER_KG / 7
        val kcal = (maxOf(target, resting, 1200.0) / 10).roundToInt() * 10
        val protein = (p.weightKg * if (p.pace == Pace.Maintain) 1.4 else 1.8).roundToInt()
        val fat = (kcal * 0.30 / 9).roundToInt()
        val carbs = ((kcal - 4 * protein - 9 * fat) / 4.0).roundToInt().coerceAtLeast(0)
        return Goals(kcal, protein, carbs, fat)
    }
}
