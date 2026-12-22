package app.calcounter.domain

/** Decides when to ask about a meal that hasn't been logged. */
object MealReminder {
    /** How long after the usual moment of logging. Earlier would interrupt somebody who was about to do it. */
    private const val AFTER_USUAL = 30

    /** How long after the meal's own time, as long as nothing is known about when it gets logged. */
    private const val AFTER_MEAL = 60
    private const val FEWEST_TIMES = 5
    private const val EARLY = 120
    private const val LATE = 240

    /** Close to midnight, but still on the day that it is about. */
    private const val LATEST = 23 * 60 + 30

    /**
     * @param mealMinute the time set for the meal, in minutes after midnight like all of these.
     * @param loggedAt when the meal was logged on past days. Catching up in the evening says nothing about when to ask, so only
     * times around the meal count.
     */
    fun minuteFor(mealMinute: Int, loggedAt: List<Int>): Int {
        val usual = loggedAt.filter { it in mealMinute - EARLY..mealMinute + LATE }.sorted()
        val minute = if (usual.size >= FEWEST_TIMES) usual[usual.size / 2] + AFTER_USUAL else mealMinute + AFTER_MEAL
        return minute.coerceAtMost(maxOf(LATEST, mealMinute))
    }
}
