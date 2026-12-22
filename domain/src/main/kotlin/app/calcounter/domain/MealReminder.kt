package app.calcounter.domain

object MealReminder {
    private const val MINUTES_AFTER_USUAL_LOGGING = 30

    private const val MINUTES_AFTER_MEAL_TIME = 60
    private const val FEWEST_TIMES_FOR_A_HABIT = 5
    private const val MOST_MINUTES_EARLY = 120
    private const val MOST_MINUTES_LATE = 240

    private const val LATEST_MINUTE_OF_THE_DAY = 23 * 60 + 30

    /** All times are minutes after midnight. Logging far from the meal, to catch up in the evening, says nothing about when to ask. */
    fun minuteFor(mealMinute: Int, loggedAtMinutes: List<Int>): Int {
        val aroundTheMeal = loggedAtMinutes.filter { it in mealMinute - MOST_MINUTES_EARLY..mealMinute + MOST_MINUTES_LATE }.sorted()
        val minute = if (aroundTheMeal.size >= FEWEST_TIMES_FOR_A_HABIT) aroundTheMeal[aroundTheMeal.size / 2] + MINUTES_AFTER_USUAL_LOGGING else mealMinute + MINUTES_AFTER_MEAL_TIME
        return minute.coerceAtMost(maxOf(LATEST_MINUTE_OF_THE_DAY, mealMinute))
    }
}
