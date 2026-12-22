package app.calcounter.domain

import kotlin.math.ln

object WhatFits {
    /** Offered even when the day is full, because being hungry doesn't stop at the goal. */
    const val BITE_KCAL = 100.0

    private const val LEEWAY = 1.05
    private const val LEAST_SHARE_OF_LATER_MEALS = 0.1
    private const val FEWEST_DAYS_FOR_A_HABIT = 3

    private const val LEAST_KCAL_OF_FOOD = 15.0

    /** Shares out the day's remaining energy between this meal and [usualKcalOfLaterMeals]. */
    fun budget(kcalLeft: Double, usualKcalStillToEat: Double, usualKcalOfLaterMeals: List<Double>): Double {
        if (isUsedUp(kcalLeft)) return BITE_KCAL
        val later = usualKcalOfLaterMeals.sum()
        val own = usualKcalStillToEat.coerceAtLeast(later * LEAST_SHARE_OF_LATER_MEALS)
        val share = if (later > 0) kcalLeft * own / (own + later) else kcalLeft
        return share.coerceAtLeast(minOf(kcalLeft, BITE_KCAL))
    }

    fun isUsedUp(kcalLeft: Double): Boolean = kcalLeft < BITE_KCAL / 2

    /** The median of the past days, or an ordinary share of the goal while there are too few of them. */
    fun usualKcal(kcalOnPastDays: List<Double>, shareOfGoal: Double, goal: Double): Double =
        if (kcalOnPastDays.size < FEWEST_DAYS_FOR_A_HABIT) goal * shareOfGoal else kcalOnPastDays.sorted()[kcalOnPastDays.size / 2]

    data class Dish<T>(val what: T, val kcal: Double, val protein: Double, val timesHad: Int)

    /** Prefers what is had often, brings the missing protein and, for whole meals, comes close to the budget. */
    fun <T> best(dishes: List<Dish<T>>, budget: Double, missingProtein: Double, areMeals: Boolean): List<T> =
        dishes.filter { it.kcal in LEAST_KCAL_OF_FOOD..budget * LEEWAY }.sortedByDescending { dish ->
            val habit = ln(1.0 + dish.timesHad) / 2
            val protein = if (missingProtein > 5) (dish.protein / missingProtein).coerceIn(0.0, 1.0) else 0.0
            val fill = if (areMeals) (dish.kcal / budget).coerceAtMost(1.0) else 0.0
            habit + protein + fill
        }.map { it.what }

    fun isEatenByItself(name: String): Boolean = FoodPicture.of(name) !in eatenWithOtherFood

    private val eatenWithOtherFood = setOf(
        FoodPicture.Butter, FoodPicture.Oil, FoodPicture.Ketchup, FoodPicture.Sauce, FoodPicture.Mayo, FoodPicture.Seasoning, FoodPicture.Sugar, FoodPicture.Honey, FoodPicture.Jam,
        FoodPicture.Garlic, FoodPicture.Lemon, FoodPicture.Water,
    )
}

enum class IdeasForNewDiaries(slugs: String) {
    Breakfast("egg greek-yogurt porridge-oats fromage-frais-fat-free cottage-cheese smoked-salmon baked-beans banana strawberries blueberries"),
    Main("chicken-breast-skinless cod-fillet salmon-fillet king-prawns turkey-breast tuna-in-brine-drained tofu egg chickpeas baked-beans lentil-soup vegetable-soup cottage-cheese broccoli carrots strawberries"),
    Snack("greek-yogurt fromage-frais-fat-free cottage-cheese egg apple banana strawberries raspberries blueberries orange carrots almonds houmous oatcakes"),
    ;

    val keys: List<String> = slugs.split(' ').map(FoodGroup::key)
}
