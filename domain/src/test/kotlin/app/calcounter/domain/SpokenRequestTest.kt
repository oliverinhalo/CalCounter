package app.calcounter.domain

import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals

class SpokenRequestTest {
    /** A Tuesday. */
    private val today = LocalDate.of(2026, 12, 22)
    private val meals = listOf("Breakfast", "Lunch", "Dinner", "Snacks", "Post-gym")

    /** In short: "water 500", "weight 78.4 1 ago", or "food". */
    private fun read(text: String, unit: WeightUnit = WeightUnit.Kilograms): String {
        fun LocalDate?.ago() = this?.let { " ${today.toEpochDay() - it.toEpochDay()} ago" }.orEmpty()
        return when (val request = SpokenRequest.of(SpokenMeal.read(text, today, meals), meals, unit)) {
            null -> "food"
            SpokenRequest.UndoLast -> "undo"
            SpokenRequest.SaidByMistake -> "nothing"
            is SpokenRequest.HowMuch -> "how much${request.day.ago()}"
            is SpokenRequest.WhatIsIn -> "in ${request.foods}"
            is SpokenRequest.Water -> "water ${request.ml}${request.day.ago()}"
            is SpokenRequest.Weight -> "weight ${(request.kg * 10).roundToInt() / 10.0}${request.day.ago()}"
            is SpokenRequest.Remove -> "remove ${request.foods.joinToString("+")}${request.meal?.let { " in $it" }.orEmpty()}${request.day.ago()}"
            is SpokenRequest.Workout -> "${request.kind} ${request.minutes ?: "?"}${request.distance?.let { " ${it.said}" }.orEmpty()}${request.kcal?.let { " ${it.roundToInt()} kcal" }.orEmpty()}${request.day.ago()}"
            is SpokenRequest.Repeat -> "repeat ${request.meal}${request.copyOf?.let { " from${it.ago()}" }.orEmpty()}${request.day?.let { " to${it.ago()}" }.orEmpty()}"
        }
    }

    private fun check(vararg expected: Pair<String, String>, unit: WeightUnit = WeightUnit.Kilograms) =
        assertEquals(emptyList(), expected.mapNotNull { (text, wanted) -> read(text, unit).takeIf { it != wanted }?.let { "$text: $it, not $wanted" } })

    @Test
    fun `food is still food`() = check(
        *listOf(
            "red apple", "250 gram sirloin steak in frying pan with a large plate of chips", "leftover curry", "a glass of squash", "butternut squash", "coconut water", "tonic water", "watermelon",
            "a sandwich and a glass of water", "water biscuits", "udon", "energy drink", "a protein bar", "walkers crisps", "rice", "usual suspects", "10 minute rice", "a 20 minute meal", "weetabix",
            "half a pound of mince", "low calorie tonic", "fat free yogurt", "sugar", "salt", "pound cake", "stone baked pizza", "2 eggs again", "running late", "calorie counted lasagne", "nothing bundt cake",
            "cal add", "", "200 grams of chicken", "a day of rest", "same day soup", "Lunch out, 650 calories", "minute steak", "row of chocolate", "ski yogurt", "a stroll through the garden", "boxing day turkey",
        ).map { it to "food" }.toTypedArray(),
    )

    @Test
    fun `how much is left`() = check(
        "how much have I got left" to "how much", "How many calories do I have left today?" to "how much 0 ago", "what's left" to "how much", "calories left" to "how much", "how am I doing" to "how much",
        "what did I eat yesterday" to "how much 1 ago", "how many calories have I had today" to "how much 0 ago", "how much protein have I had" to "how much", "cal add how many calories are left" to "how much",
        "how much water have I drunk today" to "how much 0 ago", "what have I eaten on Sunday" to "how much 2 ago", "am I over my goal" to "how much", "how many calories have I got left for dinner" to "how much",
        "ask CalCounter how much I have left" to "how much", "my total" to "how much",
        "how much protein do I need" to "how much", "how many calories can I still have" to "how much", "how much water do I still need to drink" to "how much", "am I on track" to "how much",
    )

    @Test
    fun `what is in a food`() = check(
        "how many calories are in a banana" to "in a banana", "calories in two slices of toast with butter" to "in two slices of toast with butter", "how many calories does a pint of lager have?" to "in a pint of lager",
        "how much protein is there in 200g of chicken breast" to "in 200g of chicken breast", "how many calories is a flat white" to "in a flat white",
    )

    @Test
    fun `taking it back`() = check(
        "undo" to "undo", "Undo that." to "undo", "undo the last one" to "undo", "take that back" to "undo", "take that out of my diary" to "undo", "delete the last food" to "undo", "scratch that" to "undo", "that was wrong" to "undo",
        "never mind" to "nothing", "cancel" to "nothing", "cancel that" to "undo",
        "no, take that out" to "undo", "oops, undo that" to "undo", "oops" to "undo", "thanks" to "nothing",
    )

    @Test
    fun `water by itself is water`() = check(
        "a glass of water" to "water 250", "water" to "water 250", "two glasses of water" to "water 500", "I drank half a litre of water" to "water 500", "add 500 ml of water" to "water 500", "a pint of tap water" to "water 568",
        "a large glass of water" to "water 350", "a bottle of water yesterday" to "water 500 1 ago", "a litre and a half of water" to "water 1500", "another glass of water" to "water 250", "three hundred ml of water" to "water 300",
        "cal add sparkling water" to "water 250", "large bottle of water" to "water 1000", "just had a big glass of cold water" to "water 350",
        "drank two glasses of water" to "water 500", "I drank my bottle of water" to "water 500", "I finished my water bottle" to "water 500",
    )

    @Test
    fun `a weight in any unit`() {
        check(
            "I weigh 78.4 kilos" to "weight 78.4", "my weight is 78.4" to "weight 78.4", "log my weight as 78.4 kg" to "weight 78.4", "weight 78 point 4" to "weight 78.4", "I weighed 12 stone 4 this morning" to "weight 78.0 0 ago",
            "weigh in 172 pounds" to "weight 78.0", "I'm 78.4 kilos" to "weight 78.4", "twelve and a half stone" to "weight 79.4", "I weigh twelve and a half stone" to "weight 79.4", "I weighed in at seventy eight point four kilograms" to "weight 78.4",
            "yesterday I weighed 79" to "weight 79.0 1 ago", "I weighed 78.4 on Sunday" to "weight 78.4 2 ago", "I weigh 12 st 4 lb" to "weight 78.0", "I weigh 500" to "food", "weigh 200 grams of chicken" to "food", "I weigh 12 stone 18" to "food",
            "78.4 kg" to "weight 78.4", "12 stone 4" to "weight 78.0", "set my weight to 78 kg" to "weight 78.0", "the scales said 78.4" to "weight 78.4", "70 g" to "food", "600 kg" to "food",
        )
        check("I weigh 12 4" to "weight 78.0", "my weight is 12 stone 4 and a half" to "weight 78.2", "weight 12" to "weight 76.2", "weight 172" to "weight 78.0", unit = WeightUnit.Stones)
        check("weight 172" to "weight 78.0", unit = WeightUnit.Pounds)
    }

    @Test
    fun `exercise with its time`() = check(
        "a 30 minute run" to "Running 30", "I went for a run for half an hour" to "Running 30", "ran 5k in 28 minutes" to "Running 28 5 km", "log 45 minutes of swimming" to "Swimming 45", "walked the dog for an hour" to "Walking 60",
        "an hour and a half of football" to "Football 90", "1 hour 20 bike ride" to "Cycling 80", "one and a half hours of tennis" to "Tennis 90", "forty five minutes at the gym" to "Strength 45", "yoga for 20 mins yesterday" to "Yoga 20 1 ago",
        "I did weights for an hour and 10 minutes" to "Strength 70", "three quarters of an hour on the cross trainer" to "CrossTrainer 45", "played squash for 40 minutes" to "Squash 40", "a 30-minute walk" to "Walking 30",
        "burned 300 calories running for 25 minutes" to "Running 25 300 kcal", "a brisk walk of 20 minutes" to "BriskWalking 20", "an hour's hike" to "Hiking 60", "30 minutes of high intensity interval training" to "Hiit 30",
        "worked out for 50 minutes" to "Other 50", "2 hours of housework" to "Housework 120", "5 a side for an hour" to "Football 60",
    )

    @Test
    fun `exercise without its time`() =
        check("I went for a run" to "Running ?", "add a swim" to "Swimming ?", "played squash" to "Squash ?", "squash" to "food", "I went to the gym this morning" to "Strength ? 0 ago")

    @Test
    fun `exercise by its distance`() = check(
        "I ran 5k" to "Running ? 5 km", "I went for a 3 mile walk" to "Walking ? 3 miles", "I swam a mile" to "Swimming ? 1 mile", "walked half a mile" to "Walking ? 0.5 miles", "ran one and a half miles" to "Running ? 1.5 miles",
        "I swam 40 lengths" to "Swimming ? 40 lengths", "I did 8,000 steps" to "Walking ? 8,000 steps", "I ran a half marathon on Sunday" to "Running ? 21.1 km 2 ago", "did parkrun" to "Running ? 5 km", "row 2000 m in 9 minutes" to "RowingMachine 9 2,000 m",
        "I cycled 20 km" to "Cycling ? 20 km", "swam 20 laps" to "Swimming ?", "tennis 5 km" to "Tennis ?", "I did couch to 5k" to "Running ?", "marathon bar" to "food", "5 steps" to "food", "I walked a mile and a half" to "Walking ? 1.5 miles", "did a 5k" to "Running ? 5 km", "ran 5000 km" to "Running ?",
    )

    @Test
    fun `exercise with somebody, somewhere, or only its energy`() = check(
        "played badminton with Tom for an hour" to "Badminton 60", "took the dog for a walk for 40 minutes" to "Walking 40", "tennis with Sam at the club for an hour" to "Tennis 60", "went to the gym with my brother for an hour" to "Strength 60",
        "a couple of hours of gardening" to "Gardening 120", "leg day at the gym, 1 hour" to "Strength 60", "I walked to work" to "Walking ?", "I burned 300 calories" to "Other ? 300 kcal", "burnt ends" to "food", "squash with water" to "food",
    )

    @Test
    fun `taking a food out`() = check(
        "remove the banana" to "remove banana", "delete yesterday's pizza" to "remove pizza 1 ago", "take the chips out" to "remove chips", "take off the chips" to "remove chips", "remove the coffee from breakfast" to "remove coffee in Breakfast",
        "remove the cup of tea" to "remove tea", "remove two eggs and the toast" to "remove eggs and toast", "I didn't have the banana" to "remove banana", "delete the last banana from my diary" to "remove banana", "take away curry" to "food",
        "takeaway pizza" to "food", "delete everything" to "food",
    )

    @Test
    fun `the same again`() = check(
        "my usual breakfast" to "repeat Breakfast", "add the usual for lunch" to "repeat Lunch", "the usual" to "repeat null", "same as yesterday" to "repeat null from 1 ago", "the same breakfast as yesterday" to "repeat Breakfast from 1 ago",
        "same as yesterday's lunch" to "repeat Lunch from 1 ago", "yesterday's dinner again" to "repeat Dinner from 1 ago", "same as last night" to "repeat dinner from 1 ago", "same lunch as on Friday" to "repeat Lunch from 4 ago",
        "my usual snack" to "repeat Snacks", "usual breakfast for yesterday" to "repeat Breakfast to 1 ago", "my usual lunch for today" to "repeat Lunch to 0 ago", "my usual post-gym" to "repeat Post-gym", "same as usual" to "repeat null",
        "same lunch as Monday" to "repeat Lunch from 1 ago", "repeat yesterday's lunch" to "repeat Lunch from 1 ago", "copy breakfast from Sunday" to "repeat Breakfast from 2 ago", "breakfast as usual" to "repeat Breakfast",
    )

    @Test
    fun `numbers in words`() = assertEquals(
        listOf("250 grams of steak", "100 grams", "78.4", "five guys", "35 g of oats", "1 hour 45", "hundreds and thousands", "120.55 kg"),
        listOf(
            SpokenNumbers.toDigits("two hundred and fifty grams of steak", 13), SpokenNumbers.toDigits("a hundred grams", 13), SpokenNumbers.toDigits("seventy eight point four"), SpokenNumbers.toDigits("five guys", 13),
            SpokenNumbers.toDigits("thirty-five g of oats", 13), SpokenNumbers.toDigits("one hour forty five"), SpokenNumbers.toDigits("hundreds and thousands"), SpokenNumbers.toDigits("one hundred and twenty point five five kg"),
        ),
    )
}
