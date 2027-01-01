package app.calcounter.domain

/** A meal that is still being typed ends in half a word: "porridge wi" is on its way to "with", and "steak in the ov" to the oven. */
object HalfTyped {
    class Ending(val before: String, val begun: String)

    private val joiningWords = listOf("and", "with", "on", "in")
    private val lastWord = Regex("^(.*[\\p{L}\\d%)]) ([a-z]+)$")

    /** @return the last word, if it could be the beginning of one that stands between two foods. */
    fun joinAtEnd(typed: String): Ending? =
        lastWord.matchEntire(typed.trim().lowercase())?.destructured?.let { (before, begun) -> Ending(before, begun) }?.takeIf { end -> joiningWords.any { it.startsWith(end.begun) } }

    private val places = listOf(
        "oven", "air fryer", "airfryer", "frying pan", "pan", "saucepan", "non stick pan", "stainless steel pan", "cast iron pan", "griddle pan", "wok", "grill", "barbecue", "bbq",
        "microwave", "slow cooker", "steamer", "deep fat fryer", "chip pan",
    )
    private val articles = listOf("the ", "a ", "an ", "my ")
    private val placesWithArticle = articles.flatMap { article -> places.map { article + it } }
    private val fats = listOf("butter", "garlic butter", "olive oil", "extra virgin olive oil", "vegetable oil", "sunflower oil", "rapeseed oil", "coconut oil", "oil", "ghee", "lard", "beef dripping", "goose fat", "duck fat", "frylight")
    private val cookedIn = placesWithArticle + places + fats
    private val placeAtEnd = Regex("^(.+) (in|on) (.+)$")

    /** @return [typed] without the beginning of what a food was cooked in. "On t" is on its way to toast, but "on the" isn't. */
    fun withoutCookingBegun(typed: String): String {
        val (before, joinedBy, begun) = placeAtEnd.matchEntire(typed.trim().lowercase())?.destructured ?: return typed
        val name = MealText.withoutAmount(begun)
        val isBegun = if (joinedBy == "on") begun.startsWith("the") && placesWithArticle.any { it.isLongerThan(begun) } else name == null || cookedIn.any { it.isLongerThan(name) }
        return if (isBegun && cookedIn.none { it == name } && MealText.lastFood(before)?.let(CookedAs::byName) != null) before else typed
    }

    private fun String.isLongerThan(beginning: String) = length > beginning.length && startsWith(beginning)

    /** @return how much of something [typed] says before it says of what, also in the middle of a sum. A bare 150 is on its way to 150 g, as nobody counts that many. */
    fun amountAlone(typed: String): SaidAmount? {
        val said = SaidSums.withoutSignAtEnd(typed.trim().lowercase())
        val amount = MealText.amountAlone(said) ?: withOfBegun(said) ?: unitBegun(said)?.let(MealText::amountAlone) ?: return null
        val isBareWeight = amount.unit == null && amount.grams == null && (amount.number ?: 0.0) > MOST_COUNTED
        return if (isBareWeight) SaidAmount(grams = amount.number) else amount
    }

    private val numbers = SaidSums.numberWords.keys
    private val sharing = listOf("between", "among", "amongst", "shared between", "shared by", "split between", "divided between", "divided by")
        .flatMap { join -> numbers.flatMap { listOf("$join $it", "$join the $it") } }

    /** "500 g mince betw" and "500 g mince between 4 pe" are on their way to "500 g mince between 4 people". A banana split isn't shared. */
    fun withoutSharersBegun(typed: String): String {
        val said = typed.trim().lowercase()
        val withoutCompany = SaidSums.withoutCompanyBegun(said)
        if (withoutCompany != said) return withoutCompany
        val words = said.split(' ')
        for (count in 4 downTo 1) {
            val begun = words.takeLast(count).joinToString(" ")
            val before = words.dropLast(count).joinToString(" ")
            val beginsToShare = begun.length >= SHORTEST_BEGUN_JOIN && !"split".startsWith(begun) && sharing.any { it.isLongerThan(begun) }
            val beginsToSayWho = SaidSums.sharers.any { it.isLongerThan(begun) } && SaidSums.endsWithSharers(before)
            if (beginsToShare && MealText.lastFood(before) != null || beginsToSayWho) return before
        }
        return typed
    }

    private val lastPart = Regex("^(.+)(,| and| with| on) *(.+)$")

    /** "Eggs and 2 sl" are eggs, so far. After a comma, "200g" can be how much the eggs weigh. */
    fun withoutAmountBegun(typed: String): String {
        val (before, joinedBy, last) = lastPart.matchEntire(typed.trim().lowercase())?.destructured ?: return typed
        val isWeightOfTheFoodBefore = joinedBy == "," && MealText.amountAlone(last) != null
        return if (amountAlone(last) != null && !isWeightOfTheFoodBefore && !CommonNames.isOnlyPints(last)) before else typed
    }

    fun endsWithAmount(typed: String): Boolean = MealText.amountAlone(lastPart.matchEntire(typed.trim().lowercase())?.groupValues?.last() ?: typed) != null

    private fun withOfBegun(typed: String): SaidAmount? = if (typed.endsWith(" o")) MealText.amountAlone(typed.removeSuffix(" o"))?.takeIf { it.unit != null } else null

    /** "2 sl" can only be slices, while "2 sc" could be scones. */
    private fun unitBegun(typed: String): String? = MealText.withUnitInFull(typed)?.takeIf { it.endsWith(" ml") || MostEaten.beginningWith(listOf(typed.substringAfterLast(' '))).isEmpty() }

    private const val MOST_COUNTED = 12
    private const val SHORTEST_BEGUN_JOIN = 4
}
