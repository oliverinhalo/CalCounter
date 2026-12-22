package app.calcounter.domain

import kotlin.math.ln

/** Finds what still fits a day: how much of what is left one meal can have, and what to have for it. */
object WhatFits {
    /** A small bite. That much is offered even when the day is full, because being hungry doesn't stop at the goal. */
    const val BITE_KCAL = 100.0

    /** Meals this close to what is left are still worth offering; nobody's day is exact to a bite. */
    private const val LEEWAY = 1.05
    private const val FEWEST_DAYS = 3

    /** Less than this isn't food but a coffee or a glass of water. */
    private const val LEAST_KCAL = 15.0

    /**
     * The share of what is left that one meal can have, when others are still to come.
     *
     * @param left the energy left for the whole day.
     * @param usual what this meal normally comes to, less what is in it already.
     * @param later what each meal still to come normally comes to.
     */
    fun budget(left: Double, usual: Double, later: List<Double>): Double {
        if (isUsedUp(left)) return BITE_KCAL
        val rest = later.sum()
        // A meal that is already bigger than usual still gets a little.
        val own = usual.coerceAtLeast(rest * 0.1)
        val share = if (rest > 0) left * own / (own + rest) else left
        return share.coerceAtLeast(minOf(left, BITE_KCAL))
    }

    /** Whether there is no longer enough left for even a bite. */
    fun isUsedUp(left: Double): Boolean = left < BITE_KCAL / 2

    /**
     * What a meal normally comes to: the middle of the past days, or a usual share of the [goal] while there are too few of them.
     *
     * @param past what it came to on each day with a diary, 0 where it was left out.
     */
    fun usualKcal(past: List<Double>, share: Double, goal: Double): Double = if (past.size < FEWEST_DAYS) goal * share else past.sorted()[past.size / 2]

    /** @property times how often it was had before. */
    data class Dish<T>(val what: T, val kcal: Double, val protein: Double, val times: Int)

    /**
     * What fits, best first: what is had often, brings the protein that is still missing and, for whole meals, uses what there is.
     *
     * @param protein how much is still missing for this meal; nothing or less when there is enough.
     */
    fun <T> best(dishes: List<Dish<T>>, budget: Double, protein: Double, areMeals: Boolean): List<T> =
        dishes.filter { it.kcal in LEAST_KCAL..budget * LEEWAY }.sortedByDescending { dish ->
            val habit = ln(1.0 + dish.times) / 2
            val help = if (protein > 5) (dish.protein / protein).coerceIn(0.0, 1.0) else 0.0
            val fill = if (areMeals) (dish.kcal / budget).coerceAtMost(1.0) else 0.0
            habit + help + fill
        }.map { it.what }

    /** Whether something is eaten for itself. Butter, oil and sauces always go with something else. */
    fun isDish(name: String): Boolean = FoodPicture.of(name) !in ADDITIONS

    private val ADDITIONS = setOf(
        FoodPicture.Butter, FoodPicture.Oil, FoodPicture.Ketchup, FoodPicture.Sauce, FoodPicture.Mayo, FoodPicture.Seasoning, FoodPicture.Sugar, FoodPicture.Honey, FoodPicture.Jam,
        FoodPicture.Garlic, FoodPicture.Lemon, FoodPicture.Water,
    )
}

/** Foods worth suggesting to somebody whose diary doesn't say much yet, most of them with a lot of protein or few calories. */
enum class FoodIdeas(slugs: String) {
    Breakfast("egg greek-yogurt porridge-oats fromage-frais-fat-free cottage-cheese smoked-salmon baked-beans banana strawberries blueberries"),
    Main("chicken-breast-skinless cod-fillet salmon-fillet king-prawns turkey-breast tuna-in-brine-drained tofu egg chickpeas baked-beans lentil-soup vegetable-soup cottage-cheese broccoli carrots strawberries"),
    Snack("greek-yogurt fromage-frais-fat-free cottage-cheese egg apple banana strawberries raspberries blueberries orange carrots almonds houmous oatcakes"),
    ;

    val keys: List<String> = slugs.split(' ').map(FoodGroup::key)
}
