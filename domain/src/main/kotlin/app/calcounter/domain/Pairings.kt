package app.calcounter.domain

import kotlin.math.max
import kotlin.math.pow

/** A food as part of a meal. */
data class PlateItem(val key: String, val name: String)

/** One meal from the diary. [slot] tells breakfast from dinner. */
data class PastMeal(val day: Long, val slot: Long, val items: List<PlateItem>)

/** How often a suggestion was on screen when something else was added, and how often it was taken. */
data class SuggestionRecord(val shown: Int, val taken: Int)

/**
 * A food likely to be added next.
 *
 * @property score the estimated chance, from 0 to 1.
 * @property timesTogether meals in the recent diary that had it with something on the plate.
 */
data class Prediction(val key: String, val score: Double, val timesTogether: Int)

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

    /** The starting guess weighs as much as this many meals. */
    private const val PRIOR_MEALS = 4.0
    private const val SIMILAR_WEIGHT = 0.5
    private const val EARLIER_ITEM_WEIGHT = 0.6

    /** How far simply being a regular part of this meal counts for a food with no known link to the plate. */
    private const val HABIT_WEIGHT = 0.5
    private const val MIN_SCORE = 0.12

    /** Pairs seen this often are real, even when the foods are of the same kind, such as two sorts of vegetable. */
    private const val PROVEN = 0.5

    private const val PATIENCE = 3.0
    private const val LEAST_TRUST = 0.25

    /**
     * @param plate what is already there, oldest first, including sauces and fats added while cooking.
     * @param feedback how earlier suggestions fared after the last food on the plate, by candidate key.
     */
    fun predict(
        plate: List<PlateItem>, slot: Long, today: Long, history: List<PastMeal>,
        feedback: Map<String, SuggestionRecord> = emptyMap(), limit: Int = 4,
    ): List<Prediction> {
        if (plate.isEmpty()) return emptyList()
        val past = history.map { Weighed(it, 0.5.pow(max(0L, today - it.day) / HALF_LIFE_DAYS)) }
        val onPlate = plate.map { it.key }.toSet()
        val groupsOnPlate = plate.mapNotNull { FoodGroup.of(it.name) }.toSet()

        val habit = habits(past, slot)
        // Newest name wins, so a renamed food is still recognised.
        val names = history.sortedBy { it.day }.flatMap { it.items }.associate { it.key to it.name }
        val sides = groupsOnPlate.flatMap { it.sides.keys }.associate { FoodGroup.key(it) to it.replace('-', ' ') }
        val candidates = (sides + names).filterKeys { it !in onPlate }

        val links = plate.distinctBy { it.key }.map { item ->
            Link(item, past, weight = if (item.key == plate.last().key) 1.0 else EARLIER_ITEM_WEIGHT)
        }
        return candidates.mapNotNull { (key, name) ->
            val group = FoodGroup.of(name)
            // A second food of a kind already on the plate needs proof that the two are eaten together.
            if (links.any { it.group != null && it.group == group && it.together(key) < PROVEN }) return@mapNotNull null
            val trust = feedback[key]?.let { ((it.taken + PATIENCE) / (it.shown + PATIENCE)).coerceIn(LEAST_TRUST, 1.0) } ?: 1.0
            val miss = links.fold(1.0) { product, link ->
                val guess = max(link.group?.likelihoodOf(key, group) ?: 0.0, HABIT_WEIGHT * (habit[key] ?: 0.0))
                product * (1 - link.weight * link.probability(key, guess * trust))
            }
            Candidate(Prediction(key, 1 - miss, links.maxOf { it.mealsWith(key) }), group)
        }
            .filter { it.prediction.score >= MIN_SCORE }
            .sortedWith(compareByDescending<Candidate> { it.prediction.score }.thenByDescending { it.prediction.timesTogether }.thenBy { it.prediction.key })
            // One sort of chips is enough; the likeliest is usually the user's own brand.
            .distinctBy { it.group ?: it.prediction.key }
            .take(limit)
            .map { it.prediction }
    }

    private class Candidate(val prediction: Prediction, val group: FoodGroup?)

    private class Weighed(meal: PastMeal, val weight: Double) {
        val slot = meal.slot
        val keys: List<String> = meal.items.map { it.key }.distinct()
        private val groups = keys.map { key -> FoodGroup.of(meal.items.first { it.key == key }.name) }

        /** The foods of one kind. Most meals have none, which costs nothing. */
        fun ofKind(group: FoodGroup): List<String> = if (group in groups) keys.filterIndexed { i, _ -> groups[i] == group } else emptyList()
    }

    /** The share of recent meals of this kind that had each food. */
    private fun habits(past: List<Weighed>, slot: Long): Map<String, Double> {
        val sameSlot = past.filter { it.slot == slot }
        val total = sameSlot.sumOf { it.weight } + PRIOR_MEALS
        return buildMap { sameSlot.forEach { meal -> meal.keys.forEach { merge(it, meal.weight / total, Double::plus) } } }
    }

    /** What the diary says about the company one food keeps. */
    private class Link(item: PlateItem, past: List<Weighed>, val weight: Double) {
        val group = FoodGroup.of(item.name)
        private var meals = 0.0
        private val with = HashMap<String, Double>()
        private val count = HashMap<String, Int>()

        init {
            past.forEach { meal ->
                val same = item.key in meal.keys
                val similar = if (same || group == null) emptyList() else meal.ofKind(group)
                if (!same && similar.isEmpty()) return@forEach
                val share = if (same) meal.weight else meal.weight * SIMILAR_WEIGHT
                meals += share
                meal.keys.forEach { key ->
                    // A food doesn't keep itself company: nuggets standing in for breaded chicken say nothing about nuggets.
                    if (similar.singleOrNull() == key) return@forEach
                    with.merge(key, share, Double::plus)
                    if (same) count.merge(key, 1, Int::plus)
                }
            }
        }

        fun together(key: String) = with[key] ?: 0.0
        fun mealsWith(key: String) = count[key] ?: 0
        fun probability(key: String, guess: Double) = (together(key) + PRIOR_MEALS * guess) / (meals + PRIOR_MEALS)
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
            "white-rice-basmati" to .4, "broccoli" to .35, "tortilla-wrap" to .22, "sweet-potato" to .2, "red-pepper" to .2, "new-potatoes" to .18, "green-beans" to .15,
            "lettuce" to .15, "mayonnaise" to .13,
        ),
    ),
    Fish(
        "salmon fillets?|cod|haddock|sea ?bass|trout|plaice|pollock|basa|tuna steaks?|mackerel fillets?", except = "smoked",
        sides = mapOf("broccoli" to .35, "new-potatoes" to .33, "white-rice-basmati" to .3, "asparagus" to .22, "green-beans" to .22, "peas-frozen" to .2, "spinach" to .13),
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
        sides = mapOf("white-bread-sliced" to .42, "butter" to .3, "back-bacon" to .27, "avocado" to .2, "baked-beans" to .18, "mushrooms" to .15, "cheddar-cheese" to .15, "tomatoes" to .13),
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
        "bread|toast|baguettes?|ciabatta|sourdough|rolls?|baps?|loaf", except = "crumbs?|sausage|spring|swiss|egg|garlic|fig|ginger|crisp",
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
    HotDrink("tea|coffee|latte|cappuccino|flat white|americano", except = "cakes?|bread|ice cream", sides = mapOf("digestive-biscuits" to .24, "white-sugar" to .16, "banana" to .12)),
    Cheese("cheddar|edam|gouda|red leicester|cheese", except = "cake|sauce|pizza|cream|soft|cottage|macaroni|parmesan", sides = mapOf("white-bread-sliced" to .32, "ham" to .22, "butter" to .2, "apple" to .15, "tomatoes" to .14)),
    // Without sides of their own: these only stop two of a kind being suggested together.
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

    /** The best guess for a candidate, whether it is the usual staple or another food of the same kind. */
    internal fun likelihoodOf(key: String, group: FoodGroup?): Double = sides[key.removePrefix(PREFIX)] ?: sidesByKind[group] ?: 0.0

    companion object {
        private const val PREFIX = "cofid:"
        private val known = HashMap<String, FoodGroup?>()

        fun key(slug: String) = PREFIX + slug

        fun of(name: String): FoodGroup? = synchronized(known) {
            // Not getOrPut, which would work out a food without a group again each time.
            if (name !in known) known[name] = match(name.lowercase())
            known[name]
        }

        private fun match(text: String): FoodGroup? =
            entries.firstOrNull { it.pattern.containsMatchIn(text) && it.exception?.containsMatchIn(text) != true }
    }
}

/** What one person usually has, for foods that have no obvious piece to count. */
object TypicalServings {
    /** Weight, and the state it is for when the food has one. */
    data class Serving(val grams: Double, val state: String? = null)

    private val servings = mapOf(
        "oven-chips" to Serving(150.0), "potato-wedges" to Serving(150.0), "white-rice-basmati" to Serving(180.0, "Boiled"),
        "white-rice-long-grain" to Serving(180.0, "Boiled"), "brown-rice" to Serving(180.0, "Boiled"), "white-pasta" to Serving(200.0, "Boiled"), "spaghetti" to Serving(200.0, "Boiled"),
        "wholewheat-pasta" to Serving(200.0, "Boiled"), "couscous" to Serving(150.0, "Cooked"), "potatoes-white" to Serving(200.0, "Boiled"), "new-potatoes" to Serving(180.0, "Boiled"),
        "mashed-potato" to Serving(200.0), "peas-frozen" to Serving(80.0, "Boiled"), "peas-fresh" to Serving(80.0, "Boiled"), "broccoli" to Serving(80.0, "Boiled"), "cauliflower" to Serving(80.0, "Boiled"),
        "carrots" to Serving(80.0, "Raw"), "green-beans" to Serving(80.0, "Boiled"), "mangetout" to Serving(80.0, "Boiled"), "spinach" to Serving(80.0, "Raw"), "mushrooms" to Serving(80.0, "Raw"),
        "asparagus" to Serving(80.0, "Steamed"), "lettuce" to Serving(40.0), "cucumber" to Serving(60.0), "sweetcorn-canned" to Serving(80.0), "red-pepper" to Serving(80.0, "Raw"),
        "onions" to Serving(80.0, "Raw"), "cabbage" to Serving(80.0, "Boiled"), "beef-mince-lean-5-fat" to Serving(125.0, "Raw"), "beef-mince-standard" to Serving(125.0, "Raw"),
        "butter" to Serving(10.0), "mayonnaise" to Serving(15.0), "tomato-ketchup" to Serving(15.0), "soy-sauce" to Serving(10.0), "barbecue-sauce" to Serving(20.0), "brown-sauce" to Serving(15.0),
        "chilli-sauce" to Serving(15.0), "tartare-sauce" to Serving(20.0), "mustard" to Serving(5.0), "gravy" to Serving(70.0), "curry-sauce" to Serving(100.0), "mint-sauce" to Serving(10.0),
        "pesto-green" to Serving(25.0), "salad-cream" to Serving(15.0), "horseradish-sauce" to Serving(10.0), "olive-oil" to Serving(5.0), "honey" to Serving(15.0), "jam" to Serving(15.0),
        "white-sugar" to Serving(4.0), "milk-semi-skimmed" to Serving(150.0), "milk-whole" to Serving(150.0), "milk-skimmed" to Serving(150.0), "greek-yogurt" to Serving(150.0),
        "porridge-oats" to Serving(40.0, "Dry"), "parmesan" to Serving(10.0), "cheddar-cheese" to Serving(30.0), "feta" to Serving(40.0), "soft-cheese-full-fat" to Serving(30.0),
        "korma-or-tikka-masala-sauce" to Serving(125.0), "tomato-pasta-sauce" to Serving(125.0), "kidney-beans" to Serving(80.0), "mushy-peas" to Serving(80.0), "king-prawns" to Serving(100.0, "Raw"),
        "natural-yogurt-low-fat" to Serving(50.0), "egg-noodles" to Serving(150.0, "Boiled"), "garlic-bread" to Serving(60.0), "scrambled-egg-with-milk" to Serving(120.0), "chips-chip-shop" to Serving(240.0),
        "poppadom-fried" to Serving(26.0), "olives-green" to Serving(30.0), "granola" to Serving(45.0), "roast-chicken-meat-only" to Serving(120.0, "Roasted"), "roast-beef-topside-lean" to Serving(90.0),
        "roast-lamb-leg" to Serving(90.0), "roast-pork-leg" to Serving(90.0), "smoked-salmon" to Serving(50.0),
        "strawberries" to Serving(80.0), "blueberries" to Serving(80.0), "raspberries" to Serving(80.0), "grapes-red" to Serving(80.0), "grapes-green" to Serving(80.0), "raisins" to Serving(30.0),
        "almonds" to Serving(25.0), "cashew-nuts" to Serving(25.0), "walnuts" to Serving(25.0), "mixed-nuts" to Serving(25.0), "peanuts-roasted-and-salted" to Serving(25.0), "peanuts-plain" to Serving(25.0),
    )

    /** Dishes that nobody eats 100 g of. Most in the food table, and products without a serving size, say nothing about portions. */
    private val dishes = mapOf(
        Regex("\\b(curry|casserole|stew|stir[- ]?fry)$", RegexOption.IGNORE_CASE) to 300.0,
        Regex("\\b(wrap|burrito|sandwich|baguette|panini)$", RegexOption.IGNORE_CASE) to 200.0,
    )

    val keys: Set<String> get() = servings.keys.map(FoodGroup::key).toSet()

    /** Grams of a normal plate of [food], if it's a dish. */
    fun plateful(food: Food): Double? = dishes.entries.firstOrNull { (name) -> name.containsMatchIn(food.name.substringBefore(',')) }?.value

    fun of(key: String): Serving? = if (key.startsWith("cofid:")) servings[key.removePrefix("cofid:")] else null
}
