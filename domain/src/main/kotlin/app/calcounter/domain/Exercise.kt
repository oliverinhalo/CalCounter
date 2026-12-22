package app.calcounter.domain

/**
 * Kinds of exercise, each with its energy as a multiple of resting (MET), from the 2024 Adult Compendium of Physical Activities.
 *
 * @property isCommon offered first when logging by hand.
 */
enum class Exercise(val label: String, val met: Double, val isCommon: Boolean = false) {
    Walking("Walking", 3.8, true),
    BriskWalking("Brisk walking", 4.8, true),
    Running("Running", 8.0, true),
    Cycling("Cycling", 7.0, true),
    Strength("Weights", 3.5, true),
    Swimming("Swimming", 5.8, true),
    Yoga("Yoga", 2.3, true),
    Hiit("HIIT", 7.0, true),
    Football("Football", 7.0, true),
    Hiking("Hiking", 6.0),
    ExerciseBike("Exercise bike", 6.8),
    CrossTrainer("Cross trainer", 5.0),
    RowingMachine("Rowing machine", 5.0),
    StairMachine("Stair machine", 9.3),
    Stairs("Climbing stairs", 6.8),
    Circuits("Circuit training", 5.0),
    Bodyweight("Bodyweight exercises", 3.8),
    Pilates("Pilates", 2.8),
    Stretching("Stretching", 2.3),
    Aerobics("Aerobics class", 7.3),
    Dancing("Dancing", 4.5),
    Badminton("Badminton", 5.5),
    Basketball("Basketball", 7.5),
    Boxing("Boxing", 5.8),
    Climbing("Climbing", 8.0),
    Cricket("Cricket", 4.8),
    Golf("Golf", 4.5),
    IceSkating("Ice skating", 7.0),
    MartialArts("Martial arts", 10.3),
    Paddling("Kayaking", 5.0),
    HorseRiding("Horse riding", 5.5),
    Rugby("Rugby", 6.3),
    Skiing("Skiing", 6.3),
    Squash("Squash", 7.3),
    Surfing("Surfing", 3.0),
    TableTennis("Table tennis", 4.0),
    Tennis("Tennis", 6.8),
    Volleyball("Volleyball", 4.0),
    Gardening("Gardening", 3.8),
    Housework("Housework", 3.3),
    Other("Workout", 5.0),
    ;

    /** What it burns on top of resting, because a daily goal already covers resting around the clock. */
    fun extraKcal(minutes: Double, kg: Double): Double = (met - 1) * restingKcal(minutes, kg)

    companion object {
        /** Used until a weight has been logged. */
        const val TYPICAL_KG = 75.0

        /** One MET is, by definition, one kilocalorie an hour for each kilogram. */
        fun restingKcal(minutes: Double, kg: Double): Double = kg * minutes / 60
    }
}

/** A workout another app recorded. Apps give the energy with resting included, without it, or not at all. */
data class RecordedWorkout(
    val id: String, val source: String, val kind: Exercise, val startedAt: Long, val endedAt: Long, val activeKcal: Double? = null, val totalKcal: Double? = null,
) {
    val minutes: Double get() = (endedAt - startedAt) / 60_000.0

    /** On top of resting. Without a measured energy the kind of exercise decides. */
    fun extraKcal(kg: Double): Double {
        val resting = Exercise.restingKcal(minutes, kg)
        // Health Connect fills in a total for people at rest when an app gave none.
        val total = totalKcal?.takeIf { it > resting * 1.3 }
        return activeKcal?.takeIf { it > 0 } ?: total?.minus(resting) ?: kind.extraKcal(minutes, kg)
    }

    companion object {
        /** Leaves out the copy when two apps recorded the same workout, keeping the one that knows its energy, or else the longer. */
        fun withoutRepeats(workouts: List<RecordedWorkout>): List<RecordedWorkout> {
            val best = compareByDescending<RecordedWorkout> { it.activeKcal != null || it.totalKcal != null }.thenByDescending { it.endedAt - it.startedAt }.thenBy { it.id }
            return workouts.sortedWith(best).fold(emptyList<RecordedWorkout>()) { kept, next -> if (kept.any { it.isSameAs(next) }) kept else kept + next }.sortedBy { it.startedAt }
        }
    }

    private fun isSameAs(other: RecordedWorkout): Boolean {
        val shared = minOf(endedAt, other.endedAt) - maxOf(startedAt, other.startedAt)
        return source != other.source && shared > minOf(endedAt - startedAt, other.endedAt - other.startedAt) / 2
    }
}
