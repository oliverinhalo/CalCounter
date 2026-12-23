package app.calcounter.domain

/** "A large Big Mac meal" is a Big Mac with large fries and a large drink. */
data class MealOrder(val main: SaidFood, val size: String, val count: Double? = null) {
    private val oneEach = SaidAmount(count, size = size)

    fun fries(name: String) = SaidFood(name, oneEach)

    /** @param said what comes after the meal in "a Big Mac meal with a Diet Coke", when that is a drink. */
    fun drink(said: SaidFood?): SaidFood = when {
        said == null -> SaidFood("coke", oneEach)
        said.amount.copy(number = null).isEmpty && (said.amount.number ?: 1.0) == 1.0 -> said.copy(amount = oneEach)
        else -> said
    }

    companion object {
        private const val SIZES = "small|medium|regular|large"
        private val order = Regex("^(?:($SIZES) )?(.+?)(?: ($SIZES))?( happy| kids'?| child'?s| children'?s)? meals?$")
        private val happyMealByItself = Regex("^(?:mcdonald'?s |maccies )?happy meals?$")
        private val nuggets = Regex("\\b(?:mc)?nuggets?$")
        private val notOrdered = Regex("\\b(?:ready|deal|evening|main|set|roast|school|family|happy|one|protein|balanced)$")
        private const val NUGGETS_IN_A_HAPPY_MEAL = 4.0

        fun of(said: SaidFood): MealOrder? {
            if (said.kcal != null || said.amount.unit != null || said.amount.grams != null) return null
            val count = said.amount.number
            if (happyMealByItself.matches(said.name)) return MealOrder(SaidFood("mcdonalds cheeseburger", SaidAmount(count)), "small", count)
            val (sizeBefore, main, sizeAfter, forChildren) = order.matchEntire(said.name)?.destructured ?: return null
            if (notOrdered.containsMatchIn(main)) return null
            val isHappyMealOfNuggets = forChildren.isNotEmpty() && nuggets.containsMatchIn(main)
            val amount = if (isHappyMealOfNuggets) SaidAmount((count ?: 1.0) * NUGGETS_IN_A_HAPPY_MEAL) else SaidAmount(count)
            val size = if (forChildren.isNotEmpty()) "small" else said.amount.size ?: sizeAfter.ifEmpty { sizeBefore }.ifEmpty { "medium" }
            return MealOrder(SaidFood(if (isHappyMealOfNuggets) "mcnuggets" else main, amount), if (size == "regular") "medium" else size, count)
        }

        fun isDrink(food: Food): Boolean = food.isLiquid || FoodPicture.of(food.name, food.category) in drinks

        private val drinks = setOf(FoodPicture.Cola, FoodPicture.Juice, FoodPicture.Water, FoodPicture.Shake, FoodPicture.Coffee, FoodPicture.Tea, FoodPicture.Beer)

        /** @return what the fries are called that come with [main], and null when it isn't sold as a meal. */
        fun friesWith(main: Food): String? = when {
            FoodPicture.of(main.name, main.category) !in setOf(FoodPicture.Burger, FoodPicture.Breaded, FoodPicture.Wrap, FoodPicture.Chicken, FoodPicture.Roll) -> null
            main.isFromMenu -> main.brand?.takeIf { it in chainsWithFries }?.let { "${it.lowercase()} fries" }
            FoodPicture.of(main.name, main.category) == FoodPicture.Burger -> "fries"
            else -> null
        }

        private val chainsWithFries = setOf("McDonald's", "Burger King", "KFC", "Leon")
    }
}
