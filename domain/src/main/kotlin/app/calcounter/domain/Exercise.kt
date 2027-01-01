package app.calcounter.domain

/**
 * The [met] values, energy as a multiple of resting, are from the 2024 Adult Compendium of Physical Activities.
 *
 * @property kmPerHour how fast most people are, for what is often measured by its distance.
 */
enum class Exercise(val label: String, val met: Double, val isCommon: Boolean = false, val kmPerHour: Double? = null) {
    Walking("Walking", 3.8, true, kmPerHour = 5.0),
    BriskWalking("Brisk walking", 4.8, true, kmPerHour = 6.0),
    Running("Running", 8.0, true, kmPerHour = 9.5),
    Cycling("Cycling", 7.0, true, kmPerHour = 18.0),
    Strength("Weights", 3.5, true),
    Swimming("Swimming", 5.8, true, kmPerHour = 2.2),
    Yoga("Yoga", 2.3, true),
    Hiit("HIIT", 7.0, true),
    Football("Football", 7.0, true),
    Hiking("Hiking", 6.0, kmPerHour = 4.5),
    ExerciseBike("Exercise bike", 6.8, kmPerHour = 20.0),
    CrossTrainer("Cross trainer", 5.0),
    RowingMachine("Rowing machine", 5.0, kmPerHour = 10.0),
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
    Paddling("Kayaking", 5.0, kmPerHour = 5.0),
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

    val inSentence: String get() = if (this == Hiit) label else label.lowercase()

    /** Leaves out resting, which a daily goal already covers around the clock. */
    fun extraKcal(minutes: Double, kg: Double): Double = (met - 1) * restingKcal(minutes, kg)

    /** A kilometre takes about the same however fast it was, which makes this closer than going by the time. Null where distance says nothing. */
    fun extraKcalOver(km: Double, kg: Double): Double? = kmPerHour?.let { speed -> km * if (this == Running) RUNNING_KCAL_PER_KG_AND_KM * kg else extraKcal(60.0, kg) / speed }

    companion object {
        const val KG_WHEN_UNKNOWN = 75.0

        private const val RESTING_KCAL_PER_KG_AND_HOUR = 1.0

        /** The same from 8 to 12 km an hour in the Compendium. */
        private const val RUNNING_KCAL_PER_KG_AND_KM = 0.92

        fun restingKcal(minutes: Double, kg: Double): Double = RESTING_KCAL_PER_KG_AND_HOUR * kg * minutes / 60
    }
}

/** Other apps give the energy with resting included ([totalKcal]), without it ([activeKcal]), or not at all. */
data class RecordedWorkout(
    val id: String, val source: String, val kind: Exercise, val startedAt: Long, val endedAt: Long, val activeKcal: Double? = null, val totalKcal: Double? = null,
) {
    val minutes: Double get() = (endedAt - startedAt) / 60_000.0

    fun extraKcal(kg: Double): Double {
        val resting = Exercise.restingKcal(minutes, kg)
        val isFilledInByHealthConnect = totalKcal != null && totalKcal <= resting * 1.3
        val measuredTotal = totalKcal.takeUnless { isFilledInByHealthConnect }
        return activeKcal?.takeIf { it > 0 } ?: measuredTotal?.minus(resting) ?: kind.extraKcal(minutes, kg)
    }

    companion object {
        /** Two apps may record the same workout. This keeps the one that knows its energy, or else the longer. */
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
