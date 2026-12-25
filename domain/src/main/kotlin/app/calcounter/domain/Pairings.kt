package app.calcounter.domain

import kotlin.math.max
import kotlin.math.pow

data class PlateItem(val key: String, val name: String)

data class PastMeal(val day: Long, val mealId: Long, val items: List<PlateItem>)

data class SuggestionRecord(val timesShown: Int, val timesTaken: Int)

data class Prediction(val key: String, val chance: Double, val timesTogether: Int)

/**
 * Predicts what goes with the food already in a meal.
 *
 * Each food on the plate gives every candidate a probability: how often the two were eaten together, blended with a
 * starting guess from [FoodGroup] that a few real meals soon outweigh. Recent meals count for more. Meals with a
 * similar food (another cut of chicken, a different brand of chips) count for half, so a new food starts with a good
 * guess. A guess that keeps being passed over loses its weight, while a pair that is really eaten never does.
 * Probabilities from the whole plate are then combined, the food added last counting most.
 */
object Pairings {
    private const val HALF_LIFE_DAYS = 45.0

    private const val MEALS_THE_STARTING_GUESS_IS_WORTH = 4.0
    private const val WEIGHT_OF_A_SIMILAR_FOOD = 0.5
    private const val WEIGHT_OF_EARLIER_ITEMS = 0.6

    private const val WEIGHT_OF_HABIT_ALONE = 0.5
    private const val LEAST_CHANCE = 0.12
    private const val LESS_PER_PLACE = 0.1
    private const val SHARE_OF_A_LESS_USUAL_KIND = 0.5

    private const val ENOUGH_MEALS_FOR_TWO_OF_A_KIND = 0.5

    private const val FREE_PASSES = 3.0
    private const val LEAST_TRUST = 0.25

    /** @param feedback how earlier suggestions fared after the last food on the plate, by the suggested food's key. */
    fun predict(
        plateOldestFirst: List<PlateItem>, mealId: Long, today: Long, history: List<PastMeal>,
        feedback: Map<String, SuggestionRecord> = emptyMap(), limit: Int = 4,
    ): List<Prediction> {
        if (plateOldestFirst.isEmpty()) return emptyList()
        val past = weighed(history, today)
        val plate = Plate(plateOldestFirst, past, WEIGHT_OF_EARLIER_ITEMS)

        val habit = habits(past, mealId)
        val newestNames = history.sortedBy { it.day }.flatMap { it.items }.associate { it.key to it.name }
        val candidates = plate.usualSides + newestNames

        return candidates.mapNotNull { (key, name) ->
            val trust = feedback[key]?.let { ((it.timesTaken + FREE_PASSES) / (it.timesShown + FREE_PASSES)).coerceIn(LEAST_TRUST, 1.0) } ?: 1.0
            plate.chanceOf(PlateItem(key, name), habit[key] ?: 0.0, trust)?.let { Candidate(Prediction(key, it, plate.mealsWith(key)), FoodGroup.of(name)) }
        }
            .sortedWith(compareByDescending<Candidate> { it.prediction.chance }.thenByDescending { it.prediction.timesTogether }.thenBy { it.prediction.key })
            .likeliestOfEachKind()
            .take(limit)
            .map { it.prediction }
    }

    /**
     * @param candidatesMostEatenFirst which settles what the plate leaves open: couscous goes with chicken as well as chips do, but is eaten less.
     * @return the one that goes best with the food on the plate, or null when none of them usually does.
     */
    fun likeliest(candidatesMostEatenFirst: List<PlateItem>, plateOldestFirst: List<PlateItem>, today: Long, history: List<PastMeal>): PlateItem? {
        val plate = Plate(plateOldestFirst, weighed(history, today), weightOfEarlierItems = 1.0)
        val likely = candidatesMostEatenFirst.mapNotNull { item -> plate.chanceOf(item, shareOfALessUsualKind = SHARE_OF_A_LESS_USUAL_KIND)?.let { item to it } }
        return likely.withIndex().maxByOrNull { (place, found) -> found.second / (1 + place * LESS_PER_PLACE) }?.value?.first
    }

    private fun weighed(history: List<PastMeal>, today: Long) = history.map { Weighed(it, 0.5.pow(max(0L, today - it.day) / HALF_LIFE_DAYS)) }

    private class Plate(itemsOldestFirst: List<PlateItem>, past: List<Weighed>, weightOfEarlierItems: Double) {
        private val links = itemsOldestFirst.distinctBy { it.key }.map { item -> Link(item, past, weight = if (item.key == itemsOldestFirst.last().key) 1.0 else weightOfEarlierItems) }
        private val keys = links.map { it.key }.toSet()

        val usualSides: Map<String, String> = links.mapNotNull { it.group }.toSet().flatMap { it.sides.keys }.associate { FoodGroup.key(it) to it.replace('-', ' ') }

        fun mealsWith(key: String): Int = links.maxOf { it.mealsWith(key) }

        /** @return null when it's unlikely, or there already. */
        fun chanceOf(food: PlateItem, habit: Double = 0.0, trust: Double = 1.0, shareOfALessUsualKind: Double = 1.0): Double? {
            val group = FoodGroup.of(food.name)
            val isSecondOfItsKind = links.any { it.group != null && it.group == group && it.together(food.key) < ENOUGH_MEALS_FOR_TWO_OF_A_KIND }
            if (food.key in keys || isSecondOfItsKind) return null
            val chanceOfNone = links.fold(1.0) { product, link ->
                val guess = max(link.group?.likelihoodOf(food.key, group, shareOfALessUsualKind) ?: 0.0, WEIGHT_OF_HABIT_ALONE * habit)
                product * (1 - link.weight * link.probability(food.key, guess * trust))
            }
            return (1 - chanceOfNone).takeIf { it >= LEAST_CHANCE }
        }
    }

    private class Candidate(val prediction: Prediction, val group: FoodGroup?)

    private fun List<Candidate>.likeliestOfEachKind() = distinctBy { it.group ?: it.prediction.key }

    private class Weighed(meal: PastMeal, val weight: Double) {
        val mealId = meal.mealId
        val keys: List<String> = meal.items.map { it.key }.distinct()
        private val groups = keys.map { key -> FoodGroup.of(meal.items.first { it.key == key }.name) }

        fun ofKind(group: FoodGroup): List<String> = if (group in groups) keys.filterIndexed { i, _ -> groups[i] == group } else emptyList()
    }

    private fun habits(past: List<Weighed>, mealId: Long): Map<String, Double> {
        val sameMeal = past.filter { it.mealId == mealId }
        val total = sameMeal.sumOf { it.weight } + MEALS_THE_STARTING_GUESS_IS_WORTH
        return buildMap { sameMeal.forEach { meal -> meal.keys.forEach { merge(it, meal.weight / total, Double::plus) } } }
    }

    private class Link(item: PlateItem, past: List<Weighed>, val weight: Double) {
        val key = item.key
        val group = FoodGroup.of(item.name)
        private var meals = 0.0
        private val with = HashMap<String, Double>()
        private val count = HashMap<String, Int>()

        init {
            past.forEach { meal ->
                val same = item.key in meal.keys
                val similar = if (same || group == null) emptyList() else meal.ofKind(group)
                if (!same && similar.isEmpty()) return@forEach
                val share = if (same) meal.weight else meal.weight * WEIGHT_OF_A_SIMILAR_FOOD
                meals += share
                meal.keys.forEach { key ->
                    val isItsOnlyStandIn = similar.singleOrNull() == key
                    if (isItsOnlyStandIn) return@forEach
                    with.merge(key, share, Double::plus)
                    if (same) count.merge(key, 1, Int::plus)
                }
            }
        }

        fun together(key: String) = with[key] ?: 0.0
        fun mealsWith(key: String) = count[key] ?: 0
        fun probability(key: String, guess: Double) = (together(key) + MEALS_THE_STARTING_GUESS_IS_WORTH * guess) / (meals + MEALS_THE_STARTING_GUESS_IS_WORTH)
    }
}

/**
 * Foods that play the same part in a meal, with how likely each usual side is before anything is known about the user.
 * The likelihoods are judgements about British meals; they only have to be right enough to start from.
 */
enum class FoodGroup(words: String, except: String? = null, val sides: Map<String, Double> = emptyMap()) {
    // The first match wins, so dishes and coatings come before the ingredients they are named after.
    Chips(
        "chips|fries|wedges|hash browns?", except = "tortilla|chocolate|banana|chicken",
        sides = mapOf("tomato-ketchup" to .35, "breaded-chicken" to .2, "beef-burger" to .2, "peas-frozen" to .2, "baked-beans" to .2, "mayonnaise" to .2, "egg" to .15),
    ),
    BreadedChicken(
        "breaded chicken|chicken nuggets?|chicken goujons?|chicken dippers|chicken kievs?|chicken strips|chicken tenders|coated chicken|fried chicken|crispy chicken|" +
            "chicken.*(breaded|coated|breadcrumbs?|goujons?|nuggets?|kievs?|crispy|southern fried)|(breaded|coated|crispy|southern fried).*chicken|schnitzel|escalope",
        sides = mapOf(
            "oven-chips" to .55, "tortilla-wrap" to .38, "mayonnaise" to .3, "lettuce" to .28, "tomato-ketchup" to .27, "baked-beans" to .2, "peas-frozen" to .2,
            "coleslaw" to .2, "barbecue-sauce" to .18, "white-roll-soft" to .15, "sweetcorn-canned" to .15,
        ),
    ),
    BreadedFish(
        "fish fingers?|breaded (cod|haddock|fish)|battered|cod in batter|scampi|fish ?cakes?",
        sides = mapOf("oven-chips" to .55, "peas-frozen" to .45, "tartare-sauce" to .3, "mushy-peas" to .25, "baked-beans" to .25, "tomato-ketchup" to .22, "white-bread-sliced" to .2),
    ),
    Curry(
        "curry|tikka|korma|masala|jalfrezi|bhuna|madras|balti|dhansak|rogan josh|katsu",
        sides = mapOf("white-rice-basmati" to .5, "naan" to .4, "chicken-breast-skinless" to .3, "onions" to .15, "natural-yogurt-low-fat" to .1),
    ),
    Pizza("pizza", sides = mapOf("garlic-bread" to .35, "coleslaw" to .22, "lettuce" to .2, "cola" to .2)),
    Soup("soup|broth", sides = mapOf("wholemeal-bread-sliced" to .45, "butter" to .4, "ciabatta" to .2, "cheddar-cheese" to .15)),
    Burger(
        "burgers?|quarter ?pounders?",
        sides = mapOf("white-roll-soft" to .55, "oven-chips" to .45, "cheddar-cheese" to .35, "lettuce" to .3, "tomato-ketchup" to .3, "onions" to .2, "tomatoes" to .2, "mayonnaise" to .18, "coleslaw" to .15),
    ),
    Sausage(
        "sausages?|chipolatas?|hot ?dogs?|frankfurters?",
        sides = mapOf("mashed-potato" to .4, "baked-beans" to .33, "gravy" to .3, "egg" to .28, "oven-chips" to .25, "peas-frozen" to .2, "white-bread-sliced" to .2, "tomato-ketchup" to .2, "onions" to .18),
    ),
    Bacon(
        "bacon|pancetta",
        sides = mapOf("egg" to .5, "white-bread-sliced" to .42, "pork-sausages" to .25, "baked-beans" to .25, "brown-sauce" to .2, "tomato-ketchup" to .2, "mushrooms" to .2, "avocado" to .12),
    ),
    Mince(
        "mince|bolognese",
        sides = mapOf(
            "spaghetti" to .4, "tomato-pasta-sauce" to .36, "chopped-tomatoes-canned" to .34, "onions" to .34, "kidney-beans" to .2, "white-rice-basmati" to .2,
            "cheddar-cheese" to .16, "parmesan" to .16, "tortilla-wrap" to .15,
        ),
    ),
    Roast(
        "roast (chicken|beef|lamb|pork|turkey)|joint|gammon",
        sides = mapOf("potatoes-white" to .5, "gravy" to .5, "carrots" to .4, "broccoli" to .35, "peas-frozen" to .3, "cauliflower" to .2, "parsnips" to .2),
    ),
    SlicedMeat(
        "ham|chicken slices|turkey slices|salami|pastrami|wafer",
        sides = mapOf("wholemeal-bread-sliced" to .5, "butter" to .35, "cheddar-cheese" to .3, "tomatoes" to .2, "lettuce" to .2, "mayonnaise" to .2, "mustard" to .15),
    ),
    Chicken(
        "chicken|turkey",
        sides = mapOf(
            "white-rice-basmati" to .4, "broccoli" to .35, "tortilla-wrap" to .22, "sweet-potato" to .2, "red-pepper" to .2, "oven-chips" to .19, "new-potatoes" to .18,
            "green-beans" to .15, "lettuce" to .15, "mayonnaise" to .13,
        ),
    ),
    Fish(
        "salmon fillets?|cod|haddock|sea ?bass|trout|plaice|pollock|basa|tuna steaks?|mackerel fillets?", except = "smoked",
        sides = mapOf("broccoli" to .35, "new-potatoes" to .33, "white-rice-basmati" to .3, "asparagus" to .22, "green-beans" to .22, "peas-frozen" to .2, "oven-chips" to .19, "spinach" to .13),
    ),
    SmokedFish("smoked (salmon|trout|mackerel)", sides = mapOf("bagel" to .35, "soft-cheese-full-fat" to .35, "egg" to .35, "wholemeal-bread-sliced" to .2, "avocado" to .15)),
    Tuna("tuna", sides = mapOf("mayonnaise" to .42, "sweetcorn-canned" to .3, "wholemeal-bread-sliced" to .3, "jacket-potato" to .22, "cucumber" to .18, "white-pasta" to .15)),
    Prawns("prawns?|shrimps?", sides = mapOf("egg-noodles" to .25, "white-rice-basmati" to .25, "garlic" to .2, "red-pepper" to .2, "chilli-sauce" to .18, "mayonnaise" to .15)),
    RedMeat(
        "steaks?|beef|lamb|pork|venison",
        sides = mapOf("oven-chips" to .38, "mushrooms" to .3, "potatoes-white" to .25, "broccoli" to .22, "onions" to .22, "peas-frozen" to .2, "gravy" to .2, "green-beans" to .15),
    ),
    Noodles("noodles?|ramen|udon", sides = mapOf("soy-sauce" to .4, "chicken-breast-skinless" to .3, "egg" to .25, "red-pepper" to .25, "king-prawns" to .18, "mangetout" to .15)),
    Egg(
        "eggs?", except = "chocolate|easter|creme|scotch|mayonnaise|pasta|fried rice",
        sides = mapOf("white-bread-sliced" to .42, "butter" to .3, "back-bacon" to .27, "avocado" to .2, "pork-sausages" to .19, "baked-beans" to .18, "mushrooms" to .15, "cheddar-cheese" to .15, "tomatoes" to .13),
    ),
    PastaSauce("pasta sauce|pesto|carbonara|napoletana", sides = mapOf("white-pasta" to .55, "parmesan" to .3, "chicken-breast-skinless" to .22, "beef-mince-lean-5-fat" to .2, "garlic-bread" to .2)),
    Pasta(
        "pasta|spaghetti|penne|fusilli|macaroni|linguine|tagliatelle|rigatoni|farfalle|conchiglie",
        sides = mapOf("tomato-pasta-sauce" to .4, "parmesan" to .33, "beef-mince-lean-5-fat" to .28, "garlic-bread" to .24, "pesto-green" to .2, "chicken-breast-skinless" to .2, "cheddar-cheese" to .18),
    ),
    Rice(
        "rice|basmati|cous ?cous|quinoa", except = "pudding|cakes?|krispies|crackers?|milk|paper",
        sides = mapOf("chicken-breast-skinless" to .38, "korma-or-tikka-masala-sauce" to .24, "naan" to .18, "soy-sauce" to .17, "red-pepper" to .15, "salmon-fillet" to .15, "peas-frozen" to .13, "egg" to .13),
    ),
    SweetPotato("sweet potato(es)?", sides = mapOf("chicken-breast-skinless" to .3, "broccoli" to .25, "feta" to .15, "avocado" to .15, "salmon-fillet" to .15)),
    Mash("mash|mashed", sides = mapOf("pork-sausages" to .4, "gravy" to .38, "peas-frozen" to .3, "carrots" to .2)),
    Potato(
        "potato(es)?", except = "crisps",
        sides = mapOf("butter" to .4, "baked-beans" to .3, "cheddar-cheese" to .28, "tuna-in-brine-drained" to .16, "gravy" to .16, "coleslaw" to .15, "broccoli" to .15, "salmon-fillet" to .12),
    ),
    Wrap(
        "wraps?|tortillas?|fajitas?|pitt?as?|flatbreads?", except = "chips",
        sides = mapOf("lettuce" to .4, "chicken-breast-skinless" to .32, "breaded-chicken" to .22, "cheddar-cheese" to .25, "mayonnaise" to .22, "red-pepper" to .16, "houmous" to .16, "tomatoes" to .15),
    ),
    Spreadable("bagels?|crumpets?|muffins?|scones?|croissants?", sides = mapOf("butter" to .5, "soft-cheese-full-fat" to .28, "jam" to .28, "peanut-butter" to .13, "coffee-with-semi-skimmed-milk" to .15)),
    Bread(
        "bread|toast|baguettes?|ciabatta|sourdough|rolls?|baps?|loaf", except = "crumbs?|sausage|spring|swiss|egg|garlic|fig|ginger|crisp|on toast",
        sides = mapOf("butter" to .55, "egg" to .25, "jam" to .22, "cheddar-cheese" to .22, "peanut-butter" to .18, "ham" to .18, "baked-beans" to .17, "avocado" to .12),
    ),
    GarlicBread("garlic bread"),
    Oats("oats|porridge|oatmeal", except = "bars?|biscuits?|cakes?|milk|drink", sides = mapOf("milk-semi-skimmed" to .5, "banana" to .38, "honey" to .33, "blueberries" to .3, "peanut-butter" to .14, "raspberries" to .14, "raisins" to .1)),
    Cereal(
        "cereal|cornflakes|corn flakes|weetabix|shreddies|muesli|granola|bran flakes|cheerios|krispies|special k", except = "bars?",
        sides = mapOf("milk-semi-skimmed" to .72, "banana" to .28, "blueberries" to .15, "strawberries" to .15, "greek-yogurt" to .13),
    ),
    Yogurt("yogh?urts?|skyr|quark|kefir", sides = mapOf("blueberries" to .34, "honey" to .33, "strawberries" to .25, "raspberries" to .24, "banana" to .23, "almonds" to .13)),
    BakedBeans("baked beans|beanz", sides = mapOf("white-bread-sliced" to .48, "butter" to .3, "egg" to .24, "cheddar-cheese" to .24, "jacket-potato" to .2, "pork-sausages" to .2)),
    Houmous("houmous|hummus", sides = mapOf("pitta-bread-white" to .42, "carrots" to .35, "cucumber" to .3, "red-pepper" to .2)),
    Avocado("avocados?|guacamole", sides = mapOf("wholemeal-bread-sliced" to .45, "egg" to .38, "smoked-salmon" to .15, "tomatoes" to .15, "feta" to .13)),
    Salad("lettuce|salad leaves|rocket|watercress|salad", except = "cream|potato|pasta", sides = mapOf("cherry-tomatoes" to .4, "cucumber" to .4, "chicken-breast-skinless" to .2, "olive-oil" to .2, "feta" to .18, "avocado" to .15)),
    Halloumi("halloumi", sides = mapOf("tortilla-wrap" to .25, "lettuce" to .25, "cherry-tomatoes" to .22, "pitta-bread-white" to .2, "couscous" to .2)),
    MeatFree("tofu|tempeh|quorn|seitan", sides = mapOf("white-rice-basmati" to .35, "egg-noodles" to .25, "broccoli" to .25, "soy-sauce" to .28, "red-pepper" to .22)),
    HotDrink("tea|coffee|latte|cappuccino|flat white|americano", except = "cakes?|bread|ice cream", sides = mapOf("digestive-biscuits" to .24, "white-sugar" to .16, "croissant" to .13, "banana" to .12)),
    Cheese("cheddar|edam|gouda|red leicester|cheese", except = "cake|sauce|pizza|cream|soft|cottage|macaroni|parmesan|on toast", sides = mapOf("white-bread-sliced" to .32, "ham" to .22, "butter" to .2, "apple" to .15, "tomatoes" to .14)),

    // These have no sides, and only keep two of a kind from being suggested together.
    Milk("milk", except = "chocolate|shake|tea|coffee|powder"),
    Butter("butter|spreadable|margarine", except = "peanut|almond|nut|beans?|squash|chicken"),
    Mayonnaise("mayo|mayonnaise|salad cream"),
    Ketchup("ketchup"),
    ;

    private val pattern = Regex("\\b($words)\\b")
    private val exception = except?.let { Regex("\\b($it)\\b") }

    private val sidesByKind: Map<FoodGroup, Double> by lazy {
        buildMap { sides.forEach { (slug, chance) -> of(slug.replace('-', ' '))?.let { merge(it, chance, ::maxOf) } } }
    }

    /** @param shareOfALessUsualKind for couscous, which is a grain like rice, but not the one that is named here. */
    internal fun likelihoodOf(key: String, group: FoodGroup?, shareOfALessUsualKind: Double): Double =
        sides[key.removePrefix(PREFIX)] ?: ((sidesByKind[group] ?: 0.0) * shareOfALessUsualKind)

    companion object {
        private const val PREFIX = "cofid:"
        private val known = HashMap<String, FoodGroup?>()

        fun key(slug: String) = PREFIX + slug

        fun of(name: String): FoodGroup? = synchronized(known) {
            if (name !in known) known[name] = match(name.lowercase())
            known[name]
        }

        private fun match(text: String): FoodGroup? =
            entries.firstOrNull { it.pattern.containsMatchIn(text) && it.exception?.containsMatchIn(text) != true }
    }
}
