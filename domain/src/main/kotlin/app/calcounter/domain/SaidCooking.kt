package app.calcounter.domain

/**
 * How a food was cooked, as far as that was said: "in a frying pan", "in the oven", "fried in a knob of butter".
 *
 * @property method null when nothing more than a pan or a fat was named.
 * @property isPan for "a pan", which is the one usually taken for this kind of food.
 * @property fat what it was cooked in, with the amount if there was one.
 * @property withoutFat for "no oil".
 */
data class SaidCooking(val method: CookingMethod? = null, val isPan: Boolean = false, val fat: SaidFood? = null, val withoutFat: Boolean = false) {
    /** The food that the fat goes by, or null when the way of cooking decides, as for plain "oil". */
    val fatKey: String? get() = fat?.let { CookingWords.fatKey(it.name) }

    /** The way of cooking that is meant, or null if none was. */
    fun methodFor(type: CookedAs, past: List<CookingPlan>): CookingMethod? {
        if (method != null) return method
        if (!isPan && fat == null) return null
        val usual = past.mapNotNull { it.cooking.method }.filter { it.isPan }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val pans = type.methods.filter { it.isPan }
        // Whoever has a cast iron pan or a griddle says so.
        return usual ?: pans.firstOrNull { it != CookingMethod.CastIron } ?: pans.firstOrNull() ?: CookingMethod.Boil.takeIf { it in type.methods }
    }

    /** Takes in what was mentioned right after the food: "steak in a pan, with butter and salt". Null if that's a food by itself. */
    fun with(next: SaidFood): SaidCooking? = when {
        next.kcal != null || next.cooking != null || method == null && !isPan -> null
        CookingWords.isFat(next.name) -> copy(fat = next, withoutFat = false).takeIf { fat == null }
        // Every way of cooking comes with seasoning already.
        next.amount.isEmpty && next.name in CookingWords.seasoning -> this
        else -> null
    }
}

/** Finds the words about cooking among those that name a food. */
internal object CookingWords {
    private class Way(words: String, val method: CookingMethod?) {
        val pattern = Regex(words)
    }

    val seasoning = setOf("salt", "pepper", "black pepper", "seasoning", "salt and pepper")

    /** Where food is cooked. Without a method it's any pan. */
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

    /** Ways of cooking that are never the name of a state that food is weighed in, as "grilled" is. */
    private val waysOnly = listOf(
        Way("pan[- ]?(?:fried|seared|roasted)|shallow[- ]?fried|saut[eé]ed|seared", null),
        Way("stir[- ]?fried", CookingMethod.StirFry),
        Way("deep[- ]?fried", CookingMethod.DeepFry),
        Way("air[- ]?fried", CookingMethod.AirFryer),
        Way("oven[- ]?(?:baked|roasted|roast|cooked)", CookingMethod.Oven),
        Way("slow[- ]?cooked", CookingMethod.SlowCook),
        Way("microwaved", CookingMethod.Microwave),
    )

    /** Words that say how, unless the place says it better: boiled in a pan, but roasted in the air fryer. */
    private val ways = waysOnly + listOf(
        Way("fried|browned|cooked|done|made|prepared|heated(?: up)?|warmed(?: up)?", null),
        Way("baked|roasted|roast", CookingMethod.Oven),
        Way("grilled", CookingMethod.Grill),
        Way("barbecued", CookingMethod.Barbecue),
        Way("boiled|simmered", CookingMethod.Boil),
        Way("steamed", CookingMethod.Steam),
        Way("poached", CookingMethod.Poach),
        Way("scrambled", CookingMethod.Scramble),
        Way("stewed|braised", CookingMethod.SlowCook),
    )

    /** Fats by the names people use, and the food each stands for. Null is whichever suits the way of cooking. */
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
        "(?:cooking )?oil" to null,
    ).map { (words, slug) -> Regex(words) to slug?.let { "cofid:$it" } }

    /** Food that is also sold in oil, which then says nothing about a pan. */
    private val soldInOil = setOf(CookedAs.Fish, CookedAs.Vegetable, CookedAs.Pulse)

    private fun List<Way>.alternatives() = joinToString("|") { it.pattern.pattern }
    private fun List<Way>.of(text: String) = first { it.pattern.matches(text) }

    /** What may follow a place or a fat, so that "oven chips" and "butter chicken" aren't one. */
    private const val END = "(?=$|[,;.)]| (?:with|and|for|at|until|then|plus|on|in|using|without|no|but|followed|as)\\b| \\d)"
    private val place = "(?:(?:a|an|the|my|our) )?((?:hot|dry|big|large|small|little|deep|preheated) )*(${places.alternatives()})$END"
    private val fat = "((?:(?!peanut|almond|nut|cashew|apple|cocoa)[\\p{L}\\d./½¼¾]+ ){0,5}?)(${fats.joinToString("|") { it.first.pattern }})$END"

    private val inPlace = Regex("(?: (${ways.alternatives()}))? in $place")
    private val cookedInFat = Regex(" (${ways.alternatives()}) in $fat")
    private val inFat = Regex(" in $fat")
    private val byItself = Regex("(?<= )(${waysOnly.alternatives()})(?=$| )")
    private val withoutFat = Regex(" (?:no|without(?: any)?) (?:(?:added |cooking |olive )?oil|butter|added fat)(?=$|[,;.]| (?:and|with|in|on)\\b)")
    private val doneness = Regex(" (?:cooked )?(?:medium[- ]rare|medium[- ]well(?: done)?|well[- ]done)(?=$| )| rare$")

    /** "On the grill" and "using the oven" are places, not the next food. */
    private val otherPlace = Regex(" (?:on|with|using|under|over) (?=$place)")
    private val otherFat = Regex(" (${ways.alternatives()}) (?:with|using) (?=$fat)")
    private val otherWithout = Regex(" (?:with|and|but) (?=(?:no|without) )")
    private val howLong = Regex(
        " (?:on|over) (?:a )?(?:very )?(?:high|medium|low|gentle)(?:[- ](?:high|low))? (?:heat|flame)\\b|" +
            " for (?:about |around )?(?:[\\w-]+ ){1,3}?(?:minutes?|mins?|hours?|hrs?)\\b(?: (?:each|a|per) side)?|" +
            " at \\d{2,3}\\b(?: ?(?:degrees|°|celsius|c|fan)(?= |$|,))*(?! ?k?cal)|" +
            " until (?:golden|crispy|crisp|done|cooked|browned|brown|tender)(?: brown)?\\b",
    )

    /** Says all that belongs to cooking with "in", because "on" and "with" stand between two foods, and leaves out how long it took. */
    fun joined(text: String): String =
        text.replace(howLong, "").replace(otherWithout, " ").replace(otherPlace, " in ").replace(otherFat, " $1 in ")

    /** Whether [words] only say how something was cooked. */
    fun isWay(words: String): Boolean = waysOnly.any { it.pattern.matches(words) }

    fun isFat(name: String): Boolean = fats.any { it.first.matches(name) }

    fun fatKey(name: String): String? = fats.firstOrNull { it.first.matches(name) }?.second

    /** Takes out all that is about cooking. @return null when there was nothing, or nothing else. */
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
            said = said.copy(method = method, isPan = method == null, withoutFat = said.withoutFat || looks.trim() == "dry")
            take(match)
        }
        val inThis = cookedInFat.find(text) ?: inFat.find(text)?.takeIf { fat -> isCookedIn(fat, text.removeRange(fat.range)) }
        if (inThis != null) {
            val (amount, name) = inThis.groupValues.takeLast(2)
            val way = inThis.groupValues[1].takeIf { inThis.groupValues.size == 4 }
            said = said.copy(method = said.method ?: way?.let { ways.of(it).method }, fat = MealText.food(amount + name)?.copy(name = name))
            take(inThis)
        }
        byItself.find(text)?.let { match ->
            val method = said.method ?: waysOnly.of(match.groupValues[1]).method
            said = said.copy(method = method, isPan = method == null)
            take(match)
        }
        // Eggs fried in butter were raw before that. "Fried eggs" by themselves are the ones weighed with the oil in them.
        if (said.fat != null) heldFat.find(text)?.let { match ->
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

    private val heldFat = Regex(" (fried|scrambled)(?= (?!rice))")
    private val spaces = Regex("\\s+")
}
