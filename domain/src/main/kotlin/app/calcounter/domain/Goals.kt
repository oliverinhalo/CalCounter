package app.calcounter.domain

import kotlin.math.roundToInt

data class Goals(val kcal: Int, val protein: Int, val carbs: Int, val fat: Int) {
    val kcalFromMacros: Int get() = 4 * protein + 4 * carbs + 9 * fat

    /** Protein stays, because it goes with body weight. Carbs and fat share the rest as before. */
    fun withEnergy(kcal: Int): Goals {
        val before = this.kcal - 4 * protein
        val change = if (before > 0) ((kcal - 4 * protein).toDouble() / before).coerceAtLeast(0.0) else 1.0
        return copy(kcal = kcal, carbs = (carbs * change).roundToInt(), fat = (fat * change).roundToInt())
    }

    companion object {
        val UkReferenceIntake = Goals(kcal = 2000, protein = 75, carbs = 240, fat = 70)
        val KcalRange = 800..10_000
    }
}

fun List<Goals>.average(): Goals? = takeIf { it.isNotEmpty() }?.let {
    fun mean(of: (Goals) -> Int) = map(of).average().roundToInt()
    Goals(mean { it.kcal }, mean { it.protein }, mean { it.carbs }, mean { it.fat })
}

enum class Sex { Female, Male }

enum class Activity(val factor: Double) {
    Sedentary(1.2), Light(1.375), Moderate(1.55), Active(1.725), VeryActive(1.9);

    companion object {
        /** How active somebody is besides the exercise that is added to the goal on the day. */
        val BesidesExercise = listOf(Sedentary, Light, VeryActive)
    }
}

enum class Pace(val kgPerWeek: Double) {
    LoseFaster(-0.75), Lose(-0.5), LoseSlowly(-0.25), Maintain(0.0), GainSlowly(0.25), Gain(0.5);

    val kcalADay: Double get() = kgPerWeek * GoalCalculator.KCAL_PER_KG / 7
}

data class BodyProfile(
    val sex: Sex,
    val age: Int,
    val heightCm: Double,
    val weightKg: Double,
    val activity: Activity,
    val pace: Pace,
) {
    companion object {
        /** The formula was made for adults. */
        val Ages = 18..100

        fun of(sex: Sex?, age: Int?, heightCm: Double?, weightKg: Double?, activity: Activity?, pace: Pace): BodyProfile? =
            if (sex != null && age != null && age in Ages && heightCm != null && weightKg != null && activity != null) BodyProfile(sex, age, heightCm, weightKg, activity, pace) else null
    }
}

object GoalCalculator {
    const val KCAL_PER_KG = 7700.0
    private const val LARGEST_PROTEIN_SHARE = 0.35

    /** The Mifflin-St Jeor equation, the most accurate one published for healthy adults. */
    fun restingEnergy(p: BodyProfile): Double =
        10 * p.weightKg + 6.25 * p.heightCm - 5 * p.age + if (p.sex == Sex.Male) 5 else -161

    fun burnedInADay(p: BodyProfile): Double = restingEnergy(p) * p.activity.factor

    /** Nobody should go below this to lose weight without a doctor's advice. */
    private fun leastKcal(sex: Sex?): Double = if (sex == Sex.Male) 1500.0 else 1200.0

    fun suggest(p: BodyProfile): Goals = suggest(burnedInADay(p), p.weightKg, p.pace, p.sex)

    fun suggest(burnedInADay: Double, weightKg: Double, pace: Pace, sex: Sex?): Goals {
        val least = if (pace.kgPerWeek < 0) minOf(leastKcal(sex), burnedInADay) else 0.0
        val kcal = (maxOf(burnedInADay + pace.kcalADay, least) / 10).roundToInt() * 10
        val protein = minOf(weightKg * if (pace == Pace.Maintain) 1.4 else 1.8, kcal * LARGEST_PROTEIN_SHARE / 4).roundToInt()
        val fat = (kcal * 0.30 / 9).roundToInt()
        val carbs = ((kcal - 4 * protein - 9 * fat) / 4.0).roundToInt().coerceAtLeast(0)
        return Goals(kcal, protein, carbs, fat)
    }

    fun kgPerWeek(eatenInADay: Double, burnedInADay: Double): Double = (eatenInADay - burnedInADay) * 7 / KCAL_PER_KG
}
