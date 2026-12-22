package app.calcounter.domain

import kotlin.math.pow

/** What an addition is there for. Butter can be the cooking fat and the basting butter in the same dish. */
enum class AdditionRole { Fat, Baste, Salt, Pepper, Sauce }

/** Something that went on a food while it was cooked or served, such as 7 g of olive oil. */
data class Addition(val role: AdditionRole, val key: String, val name: String, val per100: Nutrients, val grams: Double) {
    val nutrients: Nutrients get() = per100.forGrams(grams)
}

/**
 * A way of cooking.
 *
 * @property fatPer150 grams of fat a 150 g portion usually needs.
 * @property fat the food key of the fat that suits it: olive oil, unless the heat is high enough to burn it.
 * @property soaksUp the fat is drawn into the food, so it grows in step with the weight. Otherwise it only has to coat
 *   the pan, and a bigger portion needs less for each gram.
 */
enum class CookingMethod(
    val id: String,
    val label: String,
    internal val fatPer150: Double,
    val how: String,
    val isPan: Boolean = false,
    internal val soaksUp: Boolean = false,
    val fat: String = "cofid:olive-oil",
) {
    StainlessSteel(
        "stainless", "Stainless steel pan", 6.0,
        "Heat the empty pan until a drop of water rolls around it like a bead. Add the fat, then the food, dried well. It lets go by itself when it is ready to turn.",
        isPan = true,
    ),
    NonStick("non-stick", "Non-stick pan", 3.0, "Medium heat with just enough fat to shine. Never heat the pan empty.", isPan = true),
    CastIron("cast-iron", "Cast iron or griddle", 5.0, "Get it properly hot first. Oil the food rather than the pan, so it smokes less.", isPan = true, fat = "cofid:rapeseed-oil"),
    StirFry("stir-fry", "Stir-fry", 7.0, "Highest heat, small pieces, not too many at once. Keep them moving.", fat = "cofid:rapeseed-oil"),
    Oven("oven", "Oven", 4.0, "Toss in the oil and spread out in one layer at 200 °C, or 180 °C fan. Crowding makes it steam.", soaksUp = true),
    AirFryer("air-fryer", "Air fryer", 2.0, "190 °C in one layer with a light coat of oil. Turn or shake halfway.", soaksUp = true),
    Grill("grill", "Grill", 2.0, "Preheat until it is very hot. Brush with a little oil and turn once."),
    Barbecue("barbecue", "Barbecue", 2.0, "Wait until the coals are grey. Oil the food, not the grate."),
    DeepFry("deep-fry", "Deep fry", 12.0, "175 °C, in small batches, then drain on paper. The oil here is an estimate of what soaks in.", soaksUp = true, fat = "cofid:sunflower-oil"),
    Boil("boil", "Boil", 0.0, "Plenty of boiling water. The salt here is what the food takes in, not what goes in the pan."),
    Steam("steam", "Steam", 0.0, "Over simmering water with the lid on. Nothing is added, and little is lost."),
    Poach("poach", "Poach", 0.0, "Barely simmering water or stock, with only the odd bubble."),
    SlowCook("slow-cook", "Slow cook or stew", 3.0, "Brown it in the fat first for flavour, then cover with liquid and cook gently until tender."),
    SousVide("sous-vide", "Sous vide", 3.0, "Cook it sealed in the water bath, dry it well, then sear for a minute a side."),
    Microwave("microwave", "Microwave", 0.0, "Cover it with a splash of water and leave to stand for a minute."),
    Scramble("scramble", "Scramble", 5.0, "Low heat, stirring all the time. Take it off just before it looks done.", fat = "cofid:butter"),
    ;

    val usesFat: Boolean get() = fatPer150 > 0

    companion object {
        fun of(id: String?): CookingMethod? = entries.find { it.id == id }
    }
}

/**
 * How a food was cooked and everything added to it. A food served with only a sauce has no [method].
 *
 * @property splash a splash of water went into the pan at the end, with the lid on, to steam it through.
 */
data class Cooking(val method: CookingMethod? = null, val splash: Boolean = false, val additions: List<Addition> = emptyList()) {
    val nutrients: Nutrients get() = additions.map { it.nutrients }.total()
    val isEmpty: Boolean get() = method == null && additions.isEmpty()

    fun find(role: AdditionRole): Addition? = additions.find { it.role == role }

    /** Swaps whatever has the role of [addition] for it. Sauces can be combined, so those only replace themselves. */
    fun with(addition: Addition): Cooking {
        val same = { it: Addition -> it.role == addition.role && (it.role != AdditionRole.Sauce || it.key == addition.key) }
        val index = additions.indexOfFirst(same)
        val changed = if (index < 0) additions + addition else additions.toMutableList().also { it[index] = addition }
        return copy(additions = changed.filter { it.grams > 0 }.sortedBy { it.role })
    }

    fun without(role: AdditionRole, key: String? = null): Cooking = copy(additions = additions.filterNot { it.role == role && (key == null || it.key == key) })
}

/** Cooking chosen for [raw] grams of uncooked food. Amounts for any other weight follow from it. */
data class CookingPlan(val cooking: Cooking, val raw: Double) {
    /** Always worked out from the original choice, so typing a weight digit by digit never piles up rounding. */
    fun at(raw: Double): Cooking = cooking.copy(
        additions = cooking.additions.map { it.copy(grams = CookingGuide.rescale(it.role, cooking.method, it.grams, this.raw, raw)) }.filter { it.grams > 0 },
    )
}

/** Kinds of food that are cooked alike. The first method is the one that suits it best. */
enum class CookedAs(
    val methods: List<CookingMethod>,
    /** Thick or wet enough to finish in a pan with a splash of water and the lid on. */
    val steams: Boolean = false,
    /** Good with butter spooned over it at the end. */
    val bastes: Boolean = false,
    /** 1 for food that needs the usual amount of fat, 0 for food that cooks in its own. */
    internal val fat: Double = 1.0,
    /** Percent of the uncooked weight. */
    internal val salt: Double = 0.5,
    internal val pepper: Double = 0.1,
    /** How to tell that it is ready. */
    val done: String? = null,
    val sauces: List<String> = emptyList(),
) {
    Poultry(
        listOf(CookingMethod.StainlessSteel, CookingMethod.NonStick, CookingMethod.AirFryer, CookingMethod.Oven, CookingMethod.Grill, CookingMethod.StirFry, CookingMethod.CastIron, CookingMethod.Barbecue, CookingMethod.Poach, CookingMethod.SlowCook, CookingMethod.SousVide),
        steams = true, bastes = true, done = "Ready at 75 °C in the thickest part, when the juices run clear.",
        sauces = listOf("mayonnaise", "barbecue-sauce", "gravy", "chilli-sauce", "pesto-green", "curry-sauce", "soy-sauce"),
    ),
    Steak(
        listOf(CookingMethod.CastIron, CookingMethod.StainlessSteel, CookingMethod.Barbecue, CookingMethod.Grill, CookingMethod.NonStick, CookingMethod.StirFry, CookingMethod.SousVide, CookingMethod.AirFryer),
        bastes = true, done = "About 55 °C in the middle is medium-rare, 60 °C medium and 70 °C well done. Rest it for 5 minutes.",
        sauces = listOf("mustard", "horseradish-sauce", "gravy", "barbecue-sauce", "mayonnaise"),
    ),
    PorkOrLamb(
        listOf(CookingMethod.StainlessSteel, CookingMethod.CastIron, CookingMethod.Grill, CookingMethod.Oven, CookingMethod.AirFryer, CookingMethod.NonStick, CookingMethod.Barbecue, CookingMethod.StirFry, CookingMethod.SlowCook, CookingMethod.SousVide),
        bastes = true, done = "Ready at 70 °C in the thickest part. Rest it for 5 minutes.",
        sauces = listOf("gravy", "mint-sauce", "mustard", "barbecue-sauce", "soy-sauce"),
    ),
    Stewing(listOf(CookingMethod.SlowCook, CookingMethod.Oven), done = "Ready when it pulls apart with a fork.", sauces = listOf("gravy", "horseradish-sauce")),
    Joint(
        listOf(CookingMethod.Oven, CookingMethod.SlowCook, CookingMethod.AirFryer, CookingMethod.Barbecue), fat = 0.5,
        done = "Poultry and pork need 75 °C in the thickest part. Beef and lamb can stop at 55 °C for pink.",
        sauces = listOf("gravy", "horseradish-sauce", "mint-sauce", "mustard"),
    ),
    Mince(
        listOf(CookingMethod.StainlessSteel, CookingMethod.NonStick, CookingMethod.SlowCook, CookingMethod.CastIron), fat = 0.0,
        done = "It cooks in its own fat. Leave it alone at first so it browns, then break it up.",
        sauces = listOf("tomato-pasta-sauce", "chilli-sauce", "gravy"),
    ),
    Burger(
        listOf(CookingMethod.CastIron, CookingMethod.Grill, CookingMethod.Barbecue, CookingMethod.NonStick, CookingMethod.StainlessSteel, CookingMethod.AirFryer, CookingMethod.Oven), fat = 0.0,
        done = "Ready at 75 °C in the middle, with no pink left.",
        sauces = listOf("tomato-ketchup", "mayonnaise", "barbecue-sauce", "mustard"),
    ),
    Sausage(
        listOf(CookingMethod.Oven, CookingMethod.AirFryer, CookingMethod.Grill, CookingMethod.NonStick, CookingMethod.Barbecue, CookingMethod.StainlessSteel), fat = 0.0, salt = 0.0, pepper = 0.0,
        done = "Ready at 75 °C in the middle, with no pink left. They cook in their own fat.",
        sauces = listOf("tomato-ketchup", "brown-sauce", "mustard", "gravy"),
    ),
    Bacon(
        listOf(CookingMethod.NonStick, CookingMethod.Grill, CookingMethod.Oven, CookingMethod.AirFryer, CookingMethod.CastIron), fat = 0.0, salt = 0.0, pepper = 0.0,
        done = "Start it in a cold pan, so its own fat melts out and crisps it.",
        sauces = listOf("tomato-ketchup", "brown-sauce"),
    ),
    Fish(
        listOf(CookingMethod.NonStick, CookingMethod.StainlessSteel, CookingMethod.Oven, CookingMethod.AirFryer, CookingMethod.Steam, CookingMethod.Poach, CookingMethod.Grill, CookingMethod.Barbecue, CookingMethod.Microwave),
        steams = true, bastes = true, done = "Ready when it turns opaque and flakes easily. Cook it mostly on the skin side.",
        sauces = listOf("tartare-sauce", "mayonnaise", "butter", "pesto-green", "soy-sauce"),
    ),
    Shellfish(
        listOf(CookingMethod.NonStick, CookingMethod.StirFry, CookingMethod.StainlessSteel, CookingMethod.Grill, CookingMethod.Barbecue, CookingMethod.Boil),
        bastes = true, done = "Ready as soon as they turn pink and firm. A minute more makes them tough.",
        sauces = listOf("mayonnaise", "chilli-sauce", "butter", "soy-sauce"),
    ),
    Egg(
        listOf(CookingMethod.NonStick, CookingMethod.Scramble, CookingMethod.Poach, CookingMethod.Boil, CookingMethod.StainlessSteel, CookingMethod.Microwave), steams = true, bastes = true, salt = 0.3,
        sauces = listOf("tomato-ketchup", "brown-sauce", "chilli-sauce", "mayonnaise"),
    ),
    Vegetable(
        listOf(CookingMethod.StainlessSteel, CookingMethod.Steam, CookingMethod.StirFry, CookingMethod.Oven, CookingMethod.Boil, CookingMethod.AirFryer, CookingMethod.NonStick, CookingMethod.Microwave, CookingMethod.Grill),
        steams = true, salt = 0.3, done = "Ready when a knife goes in with a little resistance.",
        sauces = listOf("butter", "gravy", "soy-sauce", "pesto-green"),
    ),
    Potato(
        listOf(CookingMethod.Oven, CookingMethod.AirFryer, CookingMethod.Boil, CookingMethod.Steam, CookingMethod.NonStick, CookingMethod.Microwave, CookingMethod.DeepFry), fat = 2.0, salt = 0.4,
        done = "For roast potatoes, boil them for 8 minutes and rough up the edges first.",
        sauces = listOf("butter", "gravy", "mayonnaise", "tomato-ketchup", "salad-cream"),
    ),
    Chips(
        listOf(CookingMethod.AirFryer, CookingMethod.Oven, CookingMethod.DeepFry), fat = 0.0, salt = 0.3, pepper = 0.0,
        done = "Already oiled at the factory, so they need no more.",
        sauces = listOf("tomato-ketchup", "mayonnaise", "gravy", "curry-sauce", "salad-cream"),
    ),
    Breaded(
        listOf(CookingMethod.AirFryer, CookingMethod.Oven, CookingMethod.Grill, CookingMethod.NonStick, CookingMethod.DeepFry), fat = 0.0, salt = 0.0, pepper = 0.0,
        done = "The coating already holds oil, so an air fryer or oven needs no more. Ready when it is piping hot in the middle.",
        sauces = listOf("tomato-ketchup", "mayonnaise", "barbecue-sauce", "chilli-sauce", "curry-sauce", "tartare-sauce"),
    ),
    Grain(
        listOf(CookingMethod.Boil, CookingMethod.Microwave, CookingMethod.StirFry), pepper = 0.0,
        sauces = listOf("soy-sauce", "tomato-pasta-sauce", "pesto-green", "korma-or-tikka-masala-sauce", "butter", "chilli-sauce"),
    ),
    Pulse(listOf(CookingMethod.Boil, CookingMethod.SlowCook, CookingMethod.Microwave), salt = 0.3, sauces = listOf("korma-or-tikka-masala-sauce", "chilli-sauce")),
    MeatFree(
        listOf(CookingMethod.NonStick, CookingMethod.StainlessSteel, CookingMethod.AirFryer, CookingMethod.Oven, CookingMethod.Grill, CookingMethod.StirFry, CookingMethod.Barbecue), salt = 0.3,
        done = "Press or pat it dry first, or it won't brown.",
        sauces = listOf("soy-sauce", "chilli-sauce", "barbecue-sauce", "mayonnaise"),
    ),
    ;

    companion object {
        private class Rule(val type: CookedAs, words: String, except: String? = null) {
            private val pattern = Regex("\\b($words)\\b")
            private val exception = except?.let { Regex("\\b($it)\\b") }
            fun matches(name: String) = pattern.containsMatchIn(name) && exception?.containsMatchIn(name) != true
        }

        /** Sold ready to eat, or a dish rather than an ingredient. */
        private val finished = Regex(
            "\\b(soups?|salad|sandwich|wafer|sliced|slices|deli|smoothie|yogh?urt|ice cream|cakes?|biscuits?|crisps?|crackers?|pies?|pasty|pizza|" +
                "lasagne|curry|stew(?!ing)|casserole|p[aâ]t[eé]|houmous|hummus|canned|tinned|in brine|in oil|smoked|cooked|sushi|pot|jerky|stock|gravy|" +
                "sauces?|paste|spread|dips?|pudding|takeaway|chip shop|fast food|mashed|mushy|crispbreads?|flavou?r(ed)?|seasoning|powder|fried rice|pilau|baked beans|" +
                "scrambled egg|chocolate|easter|creme|scotch|mayo(nnaise)?|juice|milk|butter|with rice|with sauce|filled|tortellini|ravioli)\\b",
        )

        private val rules = listOf(
            Rule(Breaded, "breaded|bread ?crumbs?|battered|batter|nuggets?|goujons?|dippers|kievs?|schnitzel|escalopes?|fish fingers?|scampi|fish ?cakes?|coated|tempura|southern fried|crispy chicken"),
            Rule(Chips, "chips|fries|wedges|waffles|hash browns?|croquettes?|roast potatoes", except = "tortilla|chocolate|banana"),
            Rule(Egg, "eggs?", except = "noodles?|pasta|tagliatelle|plant"),
            Rule(Bacon, "bacon|pancetta|lardons|gammon"),
            Rule(Sausage, "sausages?|chipolatas?|frankfurters?|hot ?dogs?|chorizo|black pudding", except = "meat"),
            Rule(Burger, "burgers?|quarter ?pounders?|meatballs?|koftas?"),
            Rule(Mince, "mince|minced"),
            Rule(Shellfish, "prawns?|shrimps?|scallops?|squid|calamari|mussels|lobster|crayfish"),
            Rule(Fish, "salmon|cod|haddock|sea ?bass|bream|tuna|mackerel|trout|plaice|sole|pollock|basa|halibut|monkfish|sardines|fish"),
            Rule(Joint, "whole roast chicken|whole chicken|joint|topside|silverside|leg of lamb|lamb shoulder|pork shoulder|roast beef|brisket"),
            Rule(Stewing, "stewing|braising|casserole steak|shin|oxtail|ribs"),
            Rule(PorkOrLamb, "pork|lamb|venison"),
            Rule(Poultry, "chicken|turkey|duck"),
            Rule(Steak, "steaks?|beef|sirloin|rump|ribeye|rib eye"),
            Rule(MeatFree, "tofu|tempeh|quorn|halloumi|paneer|seitan"),
            Rule(Pulse, "lentils?|chick ?peas|kidney beans|butter beans|black beans|split peas"),
            Rule(Grain, "rice|pasta|spaghetti|penne|fusilli|macaroni|linguine|tagliatelle|noodles|cous ?cous|quinoa|bulgh?ur"),
            Rule(Potato, "potato(es)?"),
            Rule(
                Vegetable,
                "broccoli|cauliflower|carrots?|peas|green beans|runner beans|spinach|cabbage|sprouts|courgettes?|aubergines?|mushrooms?|onions?|leeks?|" +
                    "peppers?|tomato(es)?|sweetcorn|corn on the cob|baby corn|asparagus|squash|parsnips?|kale|mange ?tout|pak choi|swede|turnips?|vegetables|stir fry",
            ),
        )

        /** Drinks, dairy, sweets, sauces, fats, fruit, herbs and nuts, by the first letter of their food table group. */
        private const val NEVER_COOKED = "PQSWOFHG"

        /** For food known to have been cooked, such as a diary entry that says how. */
        fun byName(name: String): CookedAs? = name.lowercase().let { text -> rules.firstOrNull { it.matches(text) }?.type }

        /** @return null for food that isn't cooked at home, or whose own values already include how it was cooked. */
        fun of(food: Food): CookedAs? {
            if (food.isLiquid || food.key.startsWith("meal:") || food.key.startsWith("photo:")) return null
            val name = food.name.lowercase()
            val type = byName(name)
            // Halloumi is filed under dairy and frozen chips under snacks.
            val group = food.category.first()
            if (group in NEVER_COOKED && !food.category.startsWith("SN") || group == 'B' && type != MeatFree) return null
            val uncooked = food.states.any { it.kind == StateKind.Uncooked }
            return type?.takeIf { uncooked || !finished.containsMatchIn(name) }
        }
    }
}

/**
 * Suggests how to cook a food and how much of everything goes in, in proportion to its weight.
 *
 * The amounts are starting points from ordinary home cooking, for the user to correct: fat to coat the pan or the food,
 * salt at about half a percent of the uncooked weight, and a grind of pepper. A correction is used from then on for
 * every food of that kind cooked that way.
 */
object CookingGuide {
    const val SALT = "cofid:salt"
    const val PEPPER = "cofid:black-pepper"
    const val BUTTER = "cofid:butter"

    const val SPLASH = "Once it has browned, add about 3 tablespoons of water, put the lid on and let the steam finish it on a medium-low heat."
    const val BASTE = "For the last 2 minutes, melt the butter in the pan, tilt it and keep spooning the butter over."

    /** Offered as the cooking fat, most common first. */
    val fats = listOf("cofid:olive-oil", BUTTER, "cofid:rapeseed-oil", "cofid:sunflower-oil", "cofid:vegetable-oil", "cofid:coconut-oil", "cofid:ghee-butter", "cofid:lard")

    /** Choices for "how much butter?", in grams for one portion. */
    val basting = listOf(10.0, 15.0, 25.0)

    /** Every sauce the guide suggests for something, for when the likely ones don't fit. */
    val sauces: List<String> = CookedAs.entries.flatMap { it.sauces }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { sauceKey(it.key) }

    fun sauceKey(slug: String) = "cofid:$slug"

    private const val REFERENCE = 150.0
    private const val SAUCE = 15.0
    private const val TEASPOON = 4.5

    /** A pan's coating grows more slowly than the food in it. */
    private const val COATING = 0.7

    // Whole words, or "boiled" would count as oil.
    private val fatWords = Regex("\\b(oil|oils|fried|butter|lard|dripping)\\b")

    /** How a state is described when it can only have been cooked one way. */
    private val saidByState = mapOf(
        "grilled" to CookingMethod.Grill, "boiled" to CookingMethod.Boil, "steamed" to CookingMethod.Steam, "poached" to CookingMethod.Poach,
        "microwaved" to CookingMethod.Microwave, "baked" to CookingMethod.Oven, "roast" to CookingMethod.Oven, "roasted" to CookingMethod.Oven,
        "scrambled" to CookingMethod.Scramble, "stir-fried" to CookingMethod.StirFry, "deep-fried" to CookingMethod.DeepFry, "stewed" to CookingMethod.SlowCook,
        "casseroled" to CookingMethod.SlowCook, "barbecued" to CookingMethod.Barbecue,
    )

    /** The weight before cooking, which is what recipes go by. */
    fun uncookedGrams(state: FoodState, grams: Double): Double =
        if (state.kind == StateKind.Cooked) grams / (state.yieldFactor ?: 1.0) else grams

    /** True when the food's own values were measured with the fat already in it. */
    fun includesFat(state: FoodState): Boolean {
        val label = state.label?.lowercase() ?: return false
        return state.kind == StateKind.Cooked && !label.startsWith("dry-fried") && fatWords.containsMatchIn(label)
    }

    /** Ways to cook this, likeliest first: what the weighed state says, then what the user does, then what suits it best. */
    fun methods(type: CookedAs, state: FoodState, past: List<CookingPlan>): List<CookingMethod> {
        val said = state.label?.lowercase()?.let { label -> saidByState.entries.find { label.startsWith(it.key) }?.value }
        val used = past.mapNotNull { it.cooking.method }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        return (listOfNotNull(said) + used + type.methods).distinct()
    }

    /**
     * Everything that goes in when [method] is chosen.
     *
     * @param past what the user did with food of this kind, newest first.
     * @param pantry the fats and seasonings, by key.
     */
    fun plan(type: CookedAs, method: CookingMethod, state: FoodState, raw: Double, past: List<CookingPlan>, pantry: Map<String, Food>): CookingPlan {
        val amount = raw.takeIf { it > 0 } ?: REFERENCE
        val before = past.firstOrNull { it.cooking.method == method }
        if (before != null) {
            val roles = setOf(AdditionRole.Salt, AdditionRole.Pepper) + setOfNotNull(AdditionRole.Fat.takeUnless { includesFat(state) })
            return CookingPlan(before.at(amount).let { it.copy(additions = it.additions.filter { addition -> addition.role in roles }) }, amount)
        }
        val fat = past.firstNotNullOfOrNull { plan -> plan.cooking.find(AdditionRole.Fat)?.key }?.takeIf { it in pantry } ?: method.fat
        val additions = listOf(AdditionRole.Fat to fat, AdditionRole.Salt to SALT, AdditionRole.Pepper to PEPPER).mapNotNull { (role, key) ->
            pantry[key]?.asAddition(role, suggest(role, type, method, state, amount))
        }
        return CookingPlan(Cooking(method, additions = additions), amount)
    }

    fun Food.asAddition(role: AdditionRole, grams: Double) = Addition(role, key, name, defaultState.per100, grams)

    /** A usual helping: a spoonful of ketchup, but a good pour of gravy. */
    fun sauceGrams(sauce: Food): Double = TypicalServings.of(sauce.key)?.grams ?: sauce.servingGrams ?: SAUCE

    /** Grams to suggest for [role], or 0 for none. */
    fun suggest(role: AdditionRole, type: CookedAs, method: CookingMethod?, state: FoodState, raw: Double): Double = when (role) {
        AdditionRole.Fat -> when {
            method == null || includesFat(state) -> 0.0
            method == CookingMethod.DeepFry -> method.fatPer150
            else -> method.fatPer150 * type.fat
        } * growth(role, method, raw)
        AdditionRole.Baste -> basting[1] * growth(role, method, raw)
        AdditionRole.Salt -> raw * type.salt / 100
        AdditionRole.Pepper -> raw * type.pepper / 100
        AdditionRole.Sauce -> SAUCE
    }

    /** How much of a fat that was chosen by name: as much as there was of another one, or a teaspoon for food that needs none. */
    fun fatGrams(type: CookedAs, method: CookingMethod?, state: FoodState, raw: Double, cooking: Cooking?): Double =
        cooking?.find(AdditionRole.Fat)?.grams ?: suggest(AdditionRole.Fat, type, method, state, raw).takeIf { it > 0 } ?: TEASPOON

    /** How much [grams], right for [from] grams of food, becomes for [to] grams. Sauce is per plate, so it stays. */
    fun rescale(role: AdditionRole, method: CookingMethod?, grams: Double, from: Double, to: Double): Double =
        round(role, if (from <= 0 || to <= 0 || from == to) grams else grams * growth(role, method, to) / growth(role, method, from))

    private fun growth(role: AdditionRole, method: CookingMethod?, raw: Double): Double = when (role) {
        AdditionRole.Fat -> (raw / REFERENCE).pow(if (method?.soaksUp == true) 1.0 else COATING)
        AdditionRole.Baste -> (raw / REFERENCE).pow(COATING)
        AdditionRole.Salt, AdditionRole.Pepper -> raw / REFERENCE
        AdditionRole.Sauce -> 1.0
    }

    /** Seasoning to a tenth of a gram, the rest as [Amounts.grams] shows it, so what is shown is what is logged. */
    private fun round(role: AdditionRole, grams: Double): Double {
        val perGram = if (role == AdditionRole.Salt || role == AdditionRole.Pepper) 10 else if (grams < 10) 2 else 1
        return Math.round(grams * perGram) / perGram.toDouble()
    }
}
