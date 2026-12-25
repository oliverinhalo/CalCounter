package app.calcounter.domain

data class SaidCooking(val method: CookingMethod? = null, val isAnyPan: Boolean = false, val fat: SaidFood? = null, val withoutFat: Boolean = false) {
    val fatKey: String? get() = fat?.let { CookingWords.fatKey(it.name) }

    fun methodFor(type: CookedAs, past: List<CookingPlan>): CookingMethod? {
        if (method != null) return method
        if (!isAnyPan && fat == null) return null
        val usual = past.mapNotNull { it.cooking.method }.filter { it.isPan }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val pans = type.methods.filter { it.isPan }
        val ordinaryPan = pans.firstOrNull { it != CookingMethod.CastIron } ?: pans.firstOrNull()
        return usual ?: ordinaryPan ?: CookingMethod.Boil.takeIf { it in type.methods }
    }

    /** Takes in the butter of "steak in a pan, with butter". Null when [next] is a food by itself. */
    fun with(next: SaidFood): SaidCooking? = when {
        next.cooking != null || method == null && !isAnyPan -> null
        CookingWords.isFat(next.name) -> copy(fat = next, withoutFat = false).takeIf { fat == null }
        next.amount.isEmpty && next.name in CookingWords.seasoningAddedAnyway -> this
        else -> null
    }
}

/** @return "grilled liver" as liver from the grill, for foods that nobody has measured like that. */
fun SaidFood.cookedAtHome(): SaidFood? {
    val how = if (cooking == null && ' ' in name) CookingWords.cookingBy(name.substringBefore(' ')) else null
    return how?.let { copy(name = name.substringAfter(' '), cooking = it, nameWithCooking = name) }
}

internal object CookingWords {
    private class Way(words: String, val method: CookingMethod?) {
        val pattern = Regex(words)
    }

    val seasoningAddedAnyway = setOf("salt", "pepper", "black pepper", "seasoning", "salt and pepper")

    private val places = listOf(
        Way("non[- ]?stick(?: frying)?(?: pan)?", CookingMethod.NonStick),
        Way("(?:stainless(?:[- ]steel)?|steel)(?: frying)?(?: pan)?", CookingMethod.StainlessSteel),
        Way("cast[- ]?iron(?: frying)?(?: pan| skillet| griddle)?|griddle(?: pan)?", CookingMethod.CastIron),
        Way("wok", CookingMethod.StirFry),
        Way("deep(?: fat)? fryer|chip pan", CookingMethod.DeepFry),
        Way("air[- ]?fryer", CookingMethod.AirFryer),
        Way("(?:fan )?oven", CookingMethod.Oven),
        Way("(?:george )?foreman(?: grill)?|grill", CookingMethod.Grill),
        Way("barbecue|barbeque|bbq|barbie", CookingMethod.Barbecue),
        Way("slow cooker|crock ?pot|pressure cooker|casserole dish", CookingMethod.SlowCook),
        Way("steamer", CookingMethod.Steam),
        Way("sous[- ]vide|water bath", CookingMethod.SousVide),
        Way("microwave", CookingMethod.Microwave),
        Way("sauce ?pan|pot|(?:boiling |salted )*water", CookingMethod.Boil),
        Way("(?:frying |fry )?pan|skillet|hob|stove", null),
    )

    /** Unlike "grilled", these are never the state that a food was weighed in. */
    private val waysThatAreNoState = listOf(
        Way("pan[- ]?(?:fried|seared|roasted)|shallow[- ]?fried|saut[eé]ed|seared", null),
        Way("stir[- ]?fried", CookingMethod.StirFry),
        Way("deep[- ]?fried", CookingMethod.DeepFry),
        Way("air[- ]?fried", CookingMethod.AirFryer),
        Way("oven[- ]?(?:baked|roasted|roast|cooked)", CookingMethod.Oven),
        Way("slow[- ]?cooked", CookingMethod.SlowCook),
        Way("microwaved", CookingMethod.Microwave),
    )

    /** Words that say how, unless the place says it better: boiled in a pan, but roasted in the air fryer. */
    private val ways = waysThatAreNoState + listOf(
        Way("fried|browned|cooked|done|made|prepared|heated(?: up)?|warmed(?: up)?", null),
        Way("baked|roasted|roast", CookingMethod.Oven),
        Way("grilled|griddled", CookingMethod.Grill),
        Way("barbecued", CookingMethod.Barbecue),
        Way("boiled|simmered", CookingMethod.Boil),
        Way("steamed", CookingMethod.Steam),
        Way("poached", CookingMethod.Poach),
        Way("scrambled", CookingMethod.Scramble),
        Way("stewed|braised", CookingMethod.SlowCook),
    )

    fun cookingBy(word: String): SaidCooking? =
        if (word == "fried") SaidCooking(isAnyPan = true) else ways.firstOrNull { it.pattern.matches(word) }?.method?.let { SaidCooking(it) }

    /** Plain "oil" has no key: that is whichever suits the way of cooking. */
    private val fats: List<Pair<Regex, String?>> = listOf(
        "(?:extra virgin |virgin |light )?olive oil" to "olive-oil",
        "rapeseed oil|canola oil" to "rapeseed-oil",
        "sunflower oil" to "sunflower-oil",
        "vegetable oil" to "vegetable-oil",
        "coconut oil" to "coconut-oil",
        "(?:melted |salted |unsalted |garlic )*butter" to "butter",
        "ghee" to "ghee-butter",
        "lard" to "lard",
        "(?:beef )?dripping|goose fat|duck fat" to "dripping-beef",
        "cooking sprays?|fry ?light" to "cooking-spray-1-cal",
        "(?:cooking )?oil" to null,
    ).map { (words, slug) -> Regex(words) to slug?.let { "cofid:$it" } }

    private val soldInOil = setOf(CookedAs.Fish, CookedAs.Vegetable, CookedAs.Pulse)

    private fun List<Way>.alternatives() = joinToString("|") { it.pattern.pattern }
    private fun List<Way>.of(text: String) = first { it.pattern.matches(text) }

    /** Keeps "oven chips" and "butter chicken" from being a place and a fat. */
    private const val END = "(?=$|[,;.)]| (?:with|and|for|at|until|then|plus|on|in|using|without|no|but|followed|as)\\b| \\d)"
    private val place = "(?:(?:a|an|the|my|our) )?((?:hot|dry|big|large|small|little|deep|preheated) )*(${places.alternatives()})$END"
    private val fat = "((?:(?!peanut|almond|nut|cashew|apple|cocoa)[\\p{L}\\d./½¼¾]+ ){0,5}?)(${fats.joinToString("|") { it.first.pattern }})$END"

    private val inPlace = Regex("(?: (${ways.alternatives()}))? in $place")
    private val cookedInFat = Regex(" (${ways.alternatives()}) in $fat")
    private val inFat = Regex(" in $fat")
    private val byItself = Regex("(?<= )(${waysThatAreNoState.alternatives()})(?=$| )")
    private val withoutFat = Regex(" (?:no|without(?: any)?) (?:(?:added |cooking |olive )?oil|butter|added fat)(?=$|[,;.]| (?:and|with|in|on)\\b)")
    private val doneness = Regex(" (?:cooked )?(?:medium[- ]rare|medium[- ]well(?: done)?|well[- ]done)(?=$| )| rare$")

    private val placeAfterOtherWord = Regex(" (?:on|with|using|under|over) (?=$place)")
    private val fatAfterOtherWord = Regex(" (${ways.alternatives()}) (?:with|using) (?=$fat)")
    private val joinedWithout = Regex(" (?:with|and|but) (?=(?:no|without) )")
    private val howLong = Regex(
        " (?:on|over) (?:a )?(?:very )?(?:high|medium|low|gentle)(?:[- ](?:high|low))? (?:heat|flame)\\b|" +
            " for (?:about |around )?(?:[\\w-]+ ){1,3}?(?:minutes?|mins?|hours?|hrs?)\\b(?: (?:each|a|per) side)?|" +
            " at \\d{2,3}\\b(?: ?(?:degrees|°|celsius|c|fan)(?= |$|,))*(?! ?k?cal)|" +
            " until (?:golden|crispy|crisp|done|cooked|browned|brown|tender)(?: brown)?\\b",
    )

    /** Turns "on the grill" and "with oil" into "in", because "on" and "with" stand between two foods. */
    fun joined(text: String): String =
        text.replace(howLong, "").replace(joinedWithout, " ").replace(placeAfterOtherWord, " in ").replace(fatAfterOtherWord, " $1 in ")

    fun isWay(words: String): Boolean = waysThatAreNoState.any { it.pattern.matches(words) }

    fun isFat(name: String): Boolean = fats.any { it.first.matches(name) }

    fun fatKey(name: String): String? = fats.firstOrNull { it.first.matches(name) }?.second

    /** @return the cooking and the rest of [phrase], or null when it has only one of them. */
    fun split(phrase: String): Pair<SaidCooking, String>? {
        var text = " $phrase"
        var said = SaidCooking()
        fun take(match: MatchResult) {
            text = text.replaceRange(match.range, "")
        }
        withoutFat.find(text)?.let {
            said = said.copy(withoutFat = true)
            take(it)
        }
        doneness.find(text)?.let(::take)
        inPlace.find(text)?.let { match ->
            val (way, looks, where) = match.destructured
            val method = places.of(where).method ?: way.ifEmpty { null }?.let { ways.of(it).method }
            said = said.copy(method = method, isAnyPan = method == null, withoutFat = said.withoutFat || looks.trim() == "dry")
            take(match)
        }
        val fatUsed = cookedInFat.find(text) ?: inFat.find(text)?.takeIf { fat -> isCookedIn(fat, text.removeRange(fat.range)) }
        if (fatUsed != null) {
            val (amount, name) = fatUsed.groupValues.takeLast(2)
            val way = fatUsed.groupValues[1].takeIf { fatUsed.groupValues.size == 4 }
            said = said.copy(method = said.method ?: way?.let { ways.of(it).method }, fat = MealText.food(amount + name)?.copy(name = name))
            take(fatUsed)
        }
        byItself.find(text)?.let { match ->
            val method = said.method ?: waysThatAreNoState.of(match.groupValues[1]).method
            said = said.copy(method = method, isAnyPan = method == null)
            take(match)
        }
        val wasRawBefore = said.fat != null
        if (wasRawBefore) stateWithFat.find(text)?.let { match ->
            said = said.copy(method = said.method ?: ways.of(match.groupValues[1]).method)
            take(match)
        }
        val rest = text.replace(spaces, " ").trim()
        return if (rest == phrase.trim() || rest.none { it.isLetter() }) null else said to rest
    }

    private fun isCookedIn(fat: MatchResult, rest: String): Boolean {
        val type = CookedAs.byName(rest) ?: return false
        return type !in soldInOil || "oil" !in fat.value
    }

    private val stateWithFat = Regex(" (fried|scrambled)(?= (?!rice))")
    private val spaces = Regex("\\s+")
}
