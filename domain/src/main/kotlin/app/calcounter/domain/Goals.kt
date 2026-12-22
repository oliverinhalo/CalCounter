package app.calcounter.domain

import kotlin.math.roundToInt

data class Goals(val kcal: Int, val protein: Int, val carbs: Int, val fat: Int) {
    val kcalFromMacros: Int get() = 4 * protein + 4 * carbs + 9 * fat

    /** The same way of eating on a day with more or less energy: protein stays, because it goes with body weight, and carbs and fat share the rest as before. */
    fun withEnergy(kcal: Int): Goals {
        val before = this.kcal - 4 * protein
        val change = if (before > 0) ((kcal - 4 * protein).toDouble() / before).coerceAtLeast(0.0) else 1.0
        return copy(kcal = kcal, carbs = (carbs * change).roundToInt(), fat = (fat * change).roundToInt())
    }

    companion object {
        /** UK reference intake for an average adult, used until the user sets their own. */
        val Default = Goals(kcal = 2000, protein = 75, carbs = 240, fat = 70)
    }
}

enum class Sex { Female, Male }

enum class Activity(val factor: Double) {
    Sedentary(1.2), Light(1.375), Moderate(1.55), Active(1.725), VeryActive(1.9)
}

/** Weekly weight change. */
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
    /** The common approximation for body weight gained or lost. */
    const val KCAL_PER_KG = 7700.0

    /** Mifflin-St Jeor resting energy, the equation with the best published accuracy for healthy adults. */
    fun restingEnergy(p: BodyProfile): Double =
        10 * p.weightKg + 6.25 * p.heightCm - 5 * p.age + if (p.sex == Sex.Male) 5 else -161

    /** Never suggests less than resting energy or 1,200 kcal, whichever is higher. */
    fun suggest(p: BodyProfile): Goals {
        val resting = restingEnergy(p)
        return suggest(resting * p.activity.factor, p.weightKg, p.pace, leastKcal = resting)
    }

    /** @param need what is burned in a day, for example as [EnergyNeed] measured it. */
    fun suggest(need: Double, weightKg: Double, pace: Pace, leastKcal: Double = 0.0): Goals {
        val target = need + pace.kgPerWeek * KCAL_PER_KG / 7
        val kcal = (maxOf(target, leastKcal, 1200.0) / 10).roundToInt() * 10
        // By weight alone, somebody heavy would be told to live on meat: 35 % of the energy is as far as advice goes.
        val protein = minOf(weightKg * if (pace == Pace.Maintain) 1.4 else 1.8, kcal * 0.35 / 4).roundToInt()
        val fat = (kcal * 0.30 / 9).roundToInt()
        val carbs = ((kcal - 4 * protein - 9 * fat) / 4.0).roundToInt().coerceAtLeast(0)
        return Goals(kcal, protein, carbs, fat)
    }
}
