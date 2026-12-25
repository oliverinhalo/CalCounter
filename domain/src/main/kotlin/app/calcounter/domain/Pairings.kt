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
 * A meal usually has one main and one kind of bread, rice or potatoes, so no second one is guessed.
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
    private const val ROOM_WHERE_ONE_IS_ALREADY = 0.35
    private const val ROOM_BESIDE_THE_MAIN = 0.45

    private const val FREE_PASSES = 3.0
    private const val LEAST_TRUST = 0.25

    /**
     * @param feedback how earlier suggestions fared after the last food on the plate, by the suggested food's key.
     * @param isOneMeal all of the plate is being added at once, so no food of it was added last.
     */
    fun predict(
        plateOldestFirst: List<PlateItem>, mealId: Long, today: Long, history: List<PastMeal>,
        feedback: Map<String, SuggestionRecord> = emptyMap(), limit: Int = 4, isOneMeal: Boolean = false,
    ): List<Prediction> {
        if (plateOldestFirst.isEmpty()) return emptyList()
        val past = weighed(history, today)
        val plate = Plate(plateOldestFirst, past, if (isOneMeal) 1.0 else WEIGHT_OF_EARLIER_ITEMS)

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
                val usual = link.group?.likelihoodOf(food.key, group, shareOfALessUsualKind) ?: 0.0
                val guess = max(usual * roomFor(group, link), WEIGHT_OF_HABIT_ALONE * habit)
                product * (1 - link.weight * link.probability(food.key, guess * trust))
            }
            return (1 - chanceOfNone).takeIf { it >= LEAST_CHANCE }
        }

        /** Rice goes with chicken, but a curry with rice needs no chicken. And who has soup with bread won't have the jam that goes with bread. */
        private fun roomFor(group: FoodGroup?, link: Link): Double {
            val takenByOthers = links.filter { it !== link }.flatMap { it.group?.parts.orEmpty() }.toSet()
            val isTaken = group?.parts.orEmpty().any { it in takenByOthers }
            val isBesideTheMain = Part.Main in takenByOthers && Part.Main !in link.group?.parts.orEmpty()
            return (if (isTaken) ROOM_WHERE_ONE_IS_ALREADY else 1.0) * (if (isBesideTheMain) ROOM_BESIDE_THE_MAIN else 1.0)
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

/** What a meal usually has one of. */
enum class Part { Main, Starch, Topping, Milky }

private val WHOLE_MEAL = setOf(Part.Main, Part.Starch)

/**
 * Foods that play the same part in a meal, with how likely each usual side is before anything is known about the user.
 * The likelihoods are judgements about British meals; they only have to be right enough to start from.
 */
enum class FoodGroup(words: String, except: String? = null, val parts: Set<Part> = emptySet(), val sides: Map<String, Double> = emptyMap()) {
    // The first match wins, so dishes and coatings come before the ingredients they are named after.
    Crisps("crisps|tortilla chips|popcorn|prawn crackers", except = "sandwich"),
    Sandwich(
        "sandwich|toastie|panini|blt|tuna melt|cheesesteak|butty|(bacon|cheese) bagel|in a wrap|(chicken|caesar|falafel|duck|salad|ham|turkey|prawn|vegetable|veggie|bean) wraps?",
        except = "biscuits?|thins?|fajitas?", parts = WHOLE_MEAL,
        sides = mapOf("potato-crisps" to .4, "apple" to .16, "cola" to .15, "banana" to .13),
    ),
    OnToast("on toast|eggs benedict", parts = setOf(Part.Starch, Part.Topping), sides = mapOf("egg" to .25, "tomatoes" to .15, "coffee-with-semi-skimmed-milk" to .13)),
    Mexican(
        "fajitas?|burritos?|tacos?|enchiladas?|quesadillas?|chimichangas?|nachos", except = "filling|kit|seasoning|spice|mix|sauce", parts = WHOLE_MEAL,
        sides = mapOf("guacamole" to .35, "tortilla-chips" to .3, "cr-me-fra-che" to .2, "cheddar-cheese" to .2, "white-rice-basmati" to .15),
    ),
    Chilli(
        "chilli (con|sin|non) carne|(beef|bean|veggie|vegetable) chilli", except = "kit|seasoning|spice|mix", parts = setOf(Part.Main),
        sides = mapOf("white-rice-basmati" to .5, "tortilla-chips" to .25, "cheddar-cheese" to .24, "jacket-potato" to .22, "guacamole" to .2, "cr-me-fra-che" to .18),
    ),
    PastaDish(
        "lasagnes?|spaghetti bolognese|spag bol|carbonara|mac(aroni)? (and |n |& )?cheese|pasta (with|bake)|(tuna|chicken) pasta|ravioli|tortellini|cannelloni|moussaka",
        except = "(pasta|carbonara|lasagne|cheese) sauce|sheets|salad", parts = WHOLE_MEAL,
        sides = mapOf("garlic-bread" to .4, "parmesan" to .26, "mixed-side-salad-no-dressing" to .24),
    ),
    NoodleDish(
        "chow mein|pad thai|singapore noodles|ramen|pho|pot noodle|instant noodles|noodle soup", parts = WHOLE_MEAL,
        sides = mapOf("prawn-crackers" to .24, "spring-roll" to .2, "soy-sauce" to .16),
    ),
    RiceDish("biryani|(chicken|special|prawn|beef) fried rice|risotto|paella|jambalaya|burrito bowl|bibimbap|poke bowl", parts = WHOLE_MEAL),
    Sushi("sushi|nigiri|maki|sashimi", parts = WHOLE_MEAL, sides = mapOf("soy-sauce" to .4, "miso-soup" to .15, "gyoza" to .15)),
    StirFry(
        "stir.?fry|in black bean|sweet and sour|kung pao|satay|teriyaki|crispy chilli|salt and pepper chicken|foo yung|chicken balls", except = "(fry|sour|satay|teriyaki) sauce|kit|mix", parts = setOf(Part.Main),
        sides = mapOf("white-rice-basmati" to .35, "egg-noodles" to .3, "prawn-crackers" to .18, "spring-roll" to .15, "soy-sauce" to .15),
    ),
    PotatoToppedPie(
        "(shepherd'?s|cottage|fish|fisherman'?s|cumberland) pies?|hot ?pot", parts = WHOLE_MEAL,
        sides = mapOf("peas-frozen" to .42, "carrots" to .3, "broccoli" to .28, "green-beans" to .16, "baked-beans" to .13, "gravy" to .13),
    ),
    Pie(
        "(steak|chicken|beef|meat|turkey|balti|mince|cheese and onion)\\b.*\\bpies?|toad in the hole|faggots?", except = "mince pies?|pork pies?", parts = setOf(Part.Main),
        sides = mapOf("gravy" to .36, "mashed-potato" to .34, "peas-frozen" to .32, "oven-chips" to .27, "carrots" to .2, "broccoli" to .16),
    ),
    ColdPastry("sausage rolls?|past(y|ies)|pork pies?|scotch eggs?", sides = mapOf("potato-crisps" to .18, "tomato-ketchup" to .15, "baked-beans" to .14)),
    Quiche(
        "quiches?|frittatas?", parts = setOf(Part.Main),
        sides = mapOf("mixed-side-salad-no-dressing" to .35, "new-potatoes" to .24, "coleslaw" to .24, "oven-chips" to .17, "cherry-tomatoes" to .15),
    ),
    Omelette(
        "omelettes?", parts = setOf(Part.Main),
        sides = mapOf("mixed-side-salad-no-dressing" to .24, "cheddar-cheese" to .2, "oven-chips" to .19, "mushrooms" to .18, "white-bread-sliced" to .17, "ham" to .15, "baked-beans" to .14),
    ),
    Stew(
        "stews?|casseroles?|tagines?|goulash|stroganoff|hunter'?s chicken|bourguignon", except = "mix|sauce", parts = setOf(Part.Main),
        sides = mapOf("mashed-potato" to .35, "peas-frozen" to .2, "broccoli" to .2, "carrots" to .18, "white-bread-sliced" to .18, "white-rice-basmati" to .15),
    ),
    MealSalad(
        "(chicken|caesar|tuna|prawn|salmon|mackerel|ham|egg|halloumi|greek|niçoise|nicoise)\\b.*\\bsalad", except = "sandwich|dressing|cream", parts = setOf(Part.Main),
        sides = mapOf("avocado" to .16, "olive-oil" to .16, "new-potatoes" to .15, "white-bread-sliced" to .14, "feta" to .13),
    ),
    SideSalad("side salad"),
    BurgerInBun(
        "burgers? in a bun|burger, takeaway|cheeseburgers?|hamburgers?|big mac|whopper|pounder with cheese|(fish|halloumi) burger", except = "patt(y|ies)|crisps", parts = WHOLE_MEAL,
        sides = mapOf("oven-chips" to .45, "cola" to .24, "tomato-ketchup" to .2, "coleslaw" to .16, "onion-rings" to .15, "mayonnaise" to .13),
    ),
    Kebab("kebabs?|gyros|shawarma", except = "meat|seekh", parts = WHOLE_MEAL, sides = mapOf("oven-chips" to .32, "chilli-sauce" to .26, "mayonnaise" to .13)),
    Dessert(
        "crumbles?|apple pies?|mince pies?|cobbler|strudel|(sponge|christmas|toffee|treacle|steamed) puddings?",
        sides = mapOf("custard" to .4, "vanilla-ice-cream" to .3, "double-cream" to .2),
    ),
    Pancake(
        "pancakes?|waffles?|crepes?|french toast", except = "duck|roll|mix|potato",
        sides = mapOf(
            "maple-syrup" to .35, "strawberries" to .22, "banana" to .21, "chocolate-hazelnut-spread-nutella-type" to .2, "blueberries" to .19, "white-sugar" to .18, "back-bacon" to .13,
        ),
    ),
    Chips(
        "chips|fries|wedges|hash browns?", except = "chocolate|banana|chicken", parts = setOf(Part.Starch),
        sides = mapOf("tomato-ketchup" to .35, "breaded-chicken" to .2, "beef-burger" to .2, "peas-frozen" to .2, "baked-beans" to .2, "mayonnaise" to .2, "egg" to .15),
    ),
    Kiev(
        "kievs?|cordon bleu", parts = setOf(Part.Main),
        sides = mapOf("oven-chips" to .35, "peas-frozen" to .32, "broccoli" to .3, "new-potatoes" to .28, "mashed-potato" to .2, "green-beans" to .2),
    ),
    BreadedChicken(
        "breaded chicken|chicken nuggets?|chicken goujons?|chicken dippers|chicken strips|chicken tenders|coated chicken|fried chicken|crispy chicken|" +
            "chicken.*(breaded|coated|breadcrumbs?|goujons?|nuggets?|crispy|southern fried)|(breaded|coated|crispy|southern fried).*chicken|schnitzel|escalope",
        parts = setOf(Part.Main),
        sides = mapOf(
            "oven-chips" to .55, "tortilla-wrap" to .38, "mayonnaise" to .3, "lettuce" to .28, "tomato-ketchup" to .27, "baked-beans" to .2, "peas-frozen" to .2,
            "coleslaw" to .2, "barbecue-sauce" to .18, "white-roll-soft" to .15, "sweetcorn-canned" to .15,
        ),
    ),
    BreadedFish(
        "fish fingers?|breaded (cod|haddock|fish)|battered|cod in batter|scampi|fish ?cakes?", parts = setOf(Part.Main),
        sides = mapOf("oven-chips" to .55, "peas-frozen" to .45, "tartare-sauce" to .3, "mushy-peas" to .25, "baked-beans" to .25, "tomato-ketchup" to .22, "white-bread-sliced" to .2),
    ),
    AsianCurry(
        "(thai|chinese|katsu|massaman|japanese)\\b.*\\bcurry|katsu", except = "sauce|paste", parts = setOf(Part.Main),
        sides = mapOf("white-rice-basmati" to .5, "prawn-crackers" to .2, "spring-roll" to .16, "gyoza" to .13),
    ),
    CurrySauce("(curry|tikka|korma|masala|jalfrezi|madras|balti|katsu)\\b.*\\b(sauce|paste)", sides = mapOf("white-rice-basmati" to .45, "chicken-breast-skinless" to .45, "naan" to .3, "onions" to .2)),
    Curry(
        "curry|tikka|korma|masala|jalfrezi|bhuna|madras|balti|dhansak|rogan josh|butter chicken|pasanda|dopiaza|vindaloo|saag|paneer|dh?al|aloo gobi", except = "powder|leaves|crisps|naan|dosa",
        parts = setOf(Part.Main),
        sides = mapOf("white-rice-basmati" to .5, "naan" to .42, "poppadom-fried" to .24, "pakora-bhajia-onion-homemade" to .18, "chutney-mango-sweet" to .17, "raita-homemade" to .13),
    ),
    Pizza("pizzas?", parts = WHOLE_MEAL, sides = mapOf("garlic-bread" to .35, "coleslaw" to .22, "mixed-side-salad-no-dressing" to .2, "cola" to .2)),
    Soup("soups?|broth", except = "miso|hot and sour|wonton", parts = setOf(Part.Main), sides = mapOf("wholemeal-bread-sliced" to .45, "butter" to .4, "ciabatta" to .2, "cheddar-cheese" to .15)),
    Burger(
        "burgers?|quarter ?pounders?", parts = setOf(Part.Main),
        sides = mapOf("white-roll-soft" to .55, "oven-chips" to .45, "cheddar-cheese" to .35, "lettuce" to .3, "tomato-ketchup" to .3, "onions" to .2, "tomatoes" to .2, "mayonnaise" to .18, "coleslaw" to .15),
    ),
    Sausage(
        "sausages?|chipolatas?|hot ?dogs?|frankfurters?", parts = setOf(Part.Main),
        sides = mapOf("mashed-potato" to .4, "baked-beans" to .33, "egg" to .28, "oven-chips" to .25, "gravy" to .2, "peas-frozen" to .2, "white-bread-sliced" to .2, "tomato-ketchup" to .2, "onions" to .18),
    ),
    Bacon(
        "bacon|pancetta",
        sides = mapOf(
            "egg" to .5, "white-bread-sliced" to .42, "pork-sausages" to .25, "baked-beans" to .25, "brown-sauce" to .2, "tomato-ketchup" to .2, "mushrooms" to .2, "hash-browns" to .16, "avocado" to .12,
        ),
    ),
    Bolognese("bolognese", parts = setOf(Part.Main), sides = mapOf("spaghetti" to .5, "parmesan" to .32, "garlic-bread" to .25, "cheddar-cheese" to .16)),
    Mince(
        "mince", parts = setOf(Part.Main),
        sides = mapOf(
            "spaghetti" to .4, "tomato-pasta-sauce" to .36, "chopped-tomatoes-canned" to .34, "onions" to .34, "kidney-beans" to .2, "white-rice-basmati" to .2,
            "cheddar-cheese" to .16, "parmesan" to .16, "tortilla-wrap" to .15,
        ),
    ),
    SlicedMeat(
        "ham|(chicken|turkey) slices|salami|pastrami|wafer", except = "biscuits?|bars?", parts = setOf(Part.Topping),
        sides = mapOf("wholemeal-bread-sliced" to .5, "butter" to .35, "cheddar-cheese" to .3, "tomatoes" to .2, "lettuce" to .2, "mayonnaise" to .2, "mustard" to .15),
    ),
    Roast(
        "roast (chicken|beef|lamb|pork|turkey)|joint|gammon|nut roast", parts = setOf(Part.Main),
        sides = mapOf(
            "potatoes-white" to .5, "gravy" to .5, "carrots" to .4, "broccoli" to .35, "peas-frozen" to .3, "yorkshire-pudding" to .24, "cauliflower" to .2, "parsnips" to .2, "stuffing" to .18,
        ),
    ),
    Barbecue(
        "pulled (pork|beef|chicken)|ribs|chicken wings|brisket", parts = setOf(Part.Main),
        sides = mapOf("oven-chips" to .32, "coleslaw" to .3, "white-roll-soft" to .22, "barbecue-sauce" to .2, "corn-on-the-cob" to .18),
    ),
    Chicken(
        "chicken|turkey", parts = setOf(Part.Main),
        sides = mapOf(
            "white-rice-basmati" to .4, "broccoli" to .35, "tortilla-wrap" to .22, "sweet-potato" to .2, "red-pepper" to .2, "oven-chips" to .19, "new-potatoes" to .18,
            "green-beans" to .15, "lettuce" to .15, "mayonnaise" to .13,
        ),
    ),
    Fish(
        "salmon fillets?|cod|haddock|sea ?bass|trout|plaice|pollock|basa|tuna steaks?|mackerel fillets?", except = "smoked", parts = setOf(Part.Main),
        sides = mapOf("broccoli" to .35, "new-potatoes" to .33, "white-rice-basmati" to .3, "asparagus" to .22, "green-beans" to .22, "peas-frozen" to .2, "oven-chips" to .19, "tartare-sauce" to .15, "spinach" to .13),
    ),
    SmokedFish("smoked (salmon|trout|mackerel)", sides = mapOf("bagel" to .35, "soft-cheese-full-fat" to .35, "egg" to .35, "wholemeal-bread-sliced" to .2, "avocado" to .15)),
    TunaMayonnaise(
        "tuna mayo(nnaise)?", parts = setOf(Part.Topping),
        sides = mapOf("wholemeal-bread-sliced" to .32, "sweetcorn-canned" to .3, "jacket-potato" to .25, "cucumber" to .2, "lettuce" to .15),
    ),
    Tuna(
        "tuna", parts = setOf(Part.Topping),
        sides = mapOf("mayonnaise" to .42, "sweetcorn-canned" to .3, "wholemeal-bread-sliced" to .3, "jacket-potato" to .22, "cucumber" to .18, "white-pasta" to .15),
    ),
    Prawns(
        "prawns?|shrimps?", except = "toast|cocktail", parts = setOf(Part.Main),
        sides = mapOf("egg-noodles" to .25, "white-rice-basmati" to .25, "garlic" to .2, "red-pepper" to .2, "chilli-sauce" to .18, "mayonnaise" to .15),
    ),
    RedMeat(
        "steaks?|beef|lamb|pork|venison", parts = setOf(Part.Main),
        sides = mapOf("oven-chips" to .38, "mushrooms" to .3, "potatoes-white" to .25, "broccoli" to .22, "onions" to .22, "peas-frozen" to .2, "gravy" to .2, "green-beans" to .15),
    ),
    Noodles(
        "noodles?|udon", parts = setOf(Part.Starch),
        sides = mapOf("soy-sauce" to .4, "chicken-breast-skinless" to .3, "egg" to .25, "red-pepper" to .25, "king-prawns" to .18, "mangetout" to .15),
    ),
    Egg(
        "eggs?", except = "chocolate|easter|creme|mayonnaise|pasta|fried rice", parts = setOf(Part.Topping),
        sides = mapOf(
            "white-bread-sliced" to .42, "butter" to .3, "back-bacon" to .27, "avocado" to .2, "pork-sausages" to .19, "baked-beans" to .18, "mushrooms" to .15, "cheddar-cheese" to .15, "tomatoes" to .13,
        ),
    ),
    PastaSauce("pasta sauce|pesto|napoletana", sides = mapOf("white-pasta" to .55, "parmesan" to .3, "chicken-breast-skinless" to .22, "beef-mince-lean-5-fat" to .2, "garlic-bread" to .2)),
    Pasta(
        "pasta|spaghetti|penne|fusilli|macaroni|linguine|tagliatelle|rigatoni|farfalle|conchiglie|gnocchi", except = "hoops", parts = setOf(Part.Starch),
        sides = mapOf("tomato-pasta-sauce" to .4, "parmesan" to .33, "beef-mince-lean-5-fat" to .28, "garlic-bread" to .24, "pesto-green" to .2, "chicken-breast-skinless" to .2, "cheddar-cheese" to .18),
    ),
    Rice(
        "rice|basmati|cous ?cous|quinoa", except = "crisped|pudding|cakes?|krispies|crackers?|milk|paper", parts = setOf(Part.Starch),
        sides = mapOf("chicken-breast-skinless" to .38, "korma-or-tikka-masala-sauce" to .24, "naan" to .18, "soy-sauce" to .17, "red-pepper" to .15, "salmon-fillet" to .15, "peas-frozen" to .13, "egg" to .13),
    ),
    SweetPotato(
        "sweet potato(es)?", parts = setOf(Part.Starch),
        sides = mapOf("chicken-breast-skinless" to .3, "broccoli" to .25, "feta" to .15, "avocado" to .15, "salmon-fillet" to .15),
    ),
    Mash("mash|mashed", parts = setOf(Part.Starch), sides = mapOf("pork-sausages" to .4, "gravy" to .38, "peas-frozen" to .3, "carrots" to .2)),
    JacketPotato(
        "(jacket|baked) potato(es)?", parts = setOf(Part.Starch),
        sides = mapOf("butter" to .45, "cheddar-cheese" to .35, "baked-beans" to .34, "tuna-mayonnaise" to .2, "coleslaw" to .18, "mixed-side-salad-no-dressing" to .16, "chilli-con-carne" to .14),
    ),
    Potato(
        "potato(es)?", except = "scones?|cakes?", parts = setOf(Part.Starch),
        sides = mapOf("butter" to .4, "baked-beans" to .3, "cheddar-cheese" to .28, "tuna-in-brine-drained" to .16, "gravy" to .16, "coleslaw" to .15, "broccoli" to .15, "salmon-fillet" to .12),
    ),
    Wrap(
        "wraps?|tortillas?|pitt?as?|flatbreads?", parts = setOf(Part.Starch),
        sides = mapOf("lettuce" to .4, "chicken-breast-skinless" to .32, "breaded-chicken" to .22, "cheddar-cheese" to .25, "mayonnaise" to .22, "red-pepper" to .16, "houmous" to .16, "tomatoes" to .15),
    ),
    Oats("oats|porridge|oatmeal", except = "bars?|milk|drink", sides = mapOf("milk-semi-skimmed" to .5, "banana" to .38, "honey" to .33, "blueberries" to .3, "peanut-butter" to .14, "raspberries" to .14, "raisins" to .1)),
    Cereal(
        "cereal|cornflakes|corn flakes|frosted flakes|crisped rice|shredded wheat|weetabix|shreddies|muesli|granola|bran flakes|cheerios|krispies|special k", except = "bars?",
        sides = mapOf("milk-semi-skimmed" to .72, "banana" to .28, "blueberries" to .15, "strawberries" to .15, "greek-yogurt" to .13),
    ),
    Cake(
        "cakes?|mini rolls?|(blueberry|chocolate|carrot|banana) muffins?|brownies?|flapjacks?|dough?nuts?|pastry|cookies?|shortbread|biscuits?|digestives?|hobnobs?", except = "rice cakes?|breakfast|protein", parts = setOf(Part.Starch),
        sides = mapOf("tea-with-semi-skimmed-milk" to .24, "coffee-with-semi-skimmed-milk" to .22),
    ),
    Bagel("bagels?", parts = setOf(Part.Starch), sides = mapOf("soft-cheese-full-fat" to .42, "butter" to .34, "smoked-salmon" to .17, "egg" to .14, "jam" to .13)),
    Croissant("croissants?|brioche|pain au chocolat", parts = setOf(Part.Starch), sides = mapOf("butter" to .3, "jam" to .3, "coffee-with-semi-skimmed-milk" to .22)),
    Spreadable(
        "crumpets?|muffins?|scones?|teacakes?|hot cross buns?|malt loaf|fruit loaf", parts = setOf(Part.Starch),
        sides = mapOf("butter" to .55, "jam" to .3, "tea-with-semi-skimmed-milk" to .16, "peanut-butter" to .13),
    ),
    GarlicBread("garlic bread"),
    Naan("naans?|chapat(i|is)|parathas?|poppadoms?", parts = setOf(Part.Starch), sides = mapOf("korma-or-tikka-masala-sauce" to .25, "white-rice-basmati" to .2, "chutney-mango-sweet" to .16)),
    Bread(
        "bread|toast|baguettes?|ciabatta|sourdough|rolls?|baps?|loaf", except = "crumbs?|sausage|spring|swiss|egg|fig|ginger|crisp|sauce|mini", parts = setOf(Part.Starch),
        sides = mapOf("butter" to .55, "egg" to .25, "jam" to .22, "cheddar-cheese" to .22, "peanut-butter" to .18, "ham" to .18, "baked-beans" to .17, "avocado" to .12),
    ),
    Crackers(
        "crackers?|oatcakes?|rice cakes?|crispbreads?|ryvita", parts = setOf(Part.Starch),
        sides = mapOf("cheddar-cheese" to .35, "soft-cheese-full-fat" to .2, "butter" to .18, "houmous" to .16, "grapes-green" to .15, "peanut-butter" to .13),
    ),
    Yogurt("yogh?urts?|skyr|quark|kefir", parts = setOf(Part.Milky), sides = mapOf("blueberries" to .34, "honey" to .33, "strawberries" to .25, "raspberries" to .24, "banana" to .23, "granola" to .2, "almonds" to .13)),
    BakedBeans(
        "baked beans|beanz", parts = setOf(Part.Topping),
        sides = mapOf("white-bread-sliced" to .48, "butter" to .3, "egg" to .24, "cheddar-cheese" to .24, "jacket-potato" to .2, "pork-sausages" to .2),
    ),
    Houmous("houmous|hummus", parts = setOf(Part.Topping), sides = mapOf("pitta-bread-white" to .42, "carrots" to .35, "cucumber" to .3, "red-pepper" to .2)),
    Dip("guacamole|salsa|tzatziki|sour(ed)? cream", sides = mapOf("tortilla-chips" to .35)),
    Avocado("avocados?", parts = setOf(Part.Topping), sides = mapOf("wholemeal-bread-sliced" to .45, "egg" to .38, "smoked-salmon" to .15, "tomatoes" to .15, "feta" to .13)),
    Salad(
        "lettuce|salad leaves|rocket|watercress|salad", except = "cream|potato|pasta|dressing",
        sides = mapOf("cherry-tomatoes" to .4, "cucumber" to .4, "chicken-breast-skinless" to .2, "olive-oil" to .2, "feta" to .18, "avocado" to .15),
    ),
    Halloumi("halloumi", parts = setOf(Part.Main), sides = mapOf("tortilla-wrap" to .25, "lettuce" to .25, "cherry-tomatoes" to .22, "pitta-bread-white" to .2, "couscous" to .2, "red-pepper" to .16)),
    Falafel("falafels?", parts = setOf(Part.Main), sides = mapOf("pitta-bread-white" to .35, "houmous" to .3, "lettuce" to .25, "cucumber" to .2, "tzatziki" to .18, "couscous" to .15)),
    MeatFree("tofu|tempeh|quorn|seitan", parts = setOf(Part.Main), sides = mapOf("white-rice-basmati" to .35, "egg-noodles" to .25, "broccoli" to .25, "soy-sauce" to .28, "red-pepper" to .22)),
    HotDrink(
        "tea|coffee|latte|cappuccino|flat white|americano|espresso", except = "bread|ice cream|martini",
        sides = mapOf("digestive-biscuits" to .24, "white-sugar" to .16, "croissant" to .16, "banana" to .12),
    ),
    NutButter("(peanut|almond|cashew|nut) butter", parts = setOf(Part.Topping), sides = mapOf("white-bread-sliced" to .4, "banana" to .25, "jam" to .18, "apple" to .14)),
    Cheese(
        "cheddar|edam|gouda|red leicester|brie|stilton|cheese", except = "cake|sauce|cream|soft|cottage|parmesan|straws|twists", parts = setOf(Part.Topping),
        sides = mapOf("white-bread-sliced" to .32, "ham" to .22, "cream-crackers" to .2, "butter" to .2, "apple" to .15, "tomatoes" to .14, "grapes-green" to .13),
    ),
    SoftCheese("(soft|cream|cottage) cheese", parts = setOf(Part.Topping), sides = mapOf("bagel" to .3, "cream-crackers" to .25, "wholemeal-bread-sliced" to .2, "cucumber" to .16, "smoked-salmon" to .15)),
    Alcohol("lager|beer|cider|ale|stout|bitter|wine|prosecco", except = "vinegar|chocolate|lemon|ginger", sides = mapOf("potato-crisps" to .18, "peanuts-roasted-and-salted" to .15)),

    // These have no sides. They let one brand stand in for another, and keep two of a kind from being suggested together.
    Jam("jam|marmalade|honey|hazelnut spread|lemon curd|marmite|syrup", parts = setOf(Part.Topping)),
    Milk("milk", except = "chocolate|shake|powder", parts = setOf(Part.Milky)),
    Butter("butter|spreadable|margarine|spread", except = "beans?|squash"),
    Mayonnaise("mayo|mayonnaise|salad cream"),
    Ketchup("ketchup"),
    OnPudding("custard|ice cream|(double|single|whipping|whipped|clotted) cream", except = "tarts?|slices?|creams|cones?|bars?"),
    Gravy("gravy"),
    Coleslaw("(cole)?slaw"),
    SoySauce("soy sauce"),
    BarbecueSauce("(barbecue|bbq) sauce"),
    Parmesan("parmesan|parmigiano|grana padano|pecorino"),
    Feta("feta"),
    Peas("peas|petits pois", except = "chick|sugar snap|rice"),
    GreenBeans("(green|fine|runner) beans"),
    Carrots("carrots?", except = "juice|swede"),
    Broccoli("broccoli"),
    Mushrooms("mushrooms?", except = "bhaji|sauce"),
    Onions("onions?", except = "rings|bhajis?|pickled|spring|stuffing"),
    Peppers("peppers?", except = "black|white|sauce|chilli"),
    Tomatoes("tomato(es)?", except = "chopped|canned|tinned|pur[eé]e|passata|juice|sauce|sun"),
    Cucumber("cucumbers?"),
    Sweetcorn("sweetcorn|corn on the cob"),
    Banana("bananas?", except = "chips|milkshake|smoothie|dried"),
    Apple("apples?", except = "juice|sauce|dried|rings|braised"),
    Strawberries("strawberr(y|ies)", except = "milkshake|smoothie|jelly|lace"),
    Blueberries("blueberr(y|ies)", except = "smoothie"),
    Raspberries("raspberr(y|ies)", except = "smoothie|jelly"),
    Cola("cola|coke|pepsi", except = "chocolate|bottles"),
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
