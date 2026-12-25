package app.calcounter.domain

import kotlin.math.pow
import kotlin.math.roundToInt

enum class AdditionRole { Fat, Baste, Salt, Pepper, Sauce }

data class Addition(val role: AdditionRole, val key: String, val name: String, val per100: Nutrients, val grams: Double) {
    val nutrients: Nutrients get() = per100.forGrams(grams)
    val isSprayed: Boolean get() = key == CookingGuide.SPRAY
    val sprays: Int get() = (grams / CookingGuide.GRAMS_OF_A_SPRAY).roundToInt()
    val amount: String
        get() = when {
            !isSprayed -> "${Amounts.format(grams)} g"
            sprays == 1 -> "1 spray"
            else -> "$sprays sprays"
        }
}

enum class CookingMethod(
    val id: String,
    val label: String,
    internal val fatGramsPer150g: Double,
    val how: String,
    val isPan: Boolean = false,
    internal val fatSoaksIn: Boolean = false,
    val usualFat: String = "cofid:olive-oil",
) {
    StainlessSteel(
        "stainless", "Stainless steel pan", 6.0,
        "Heat the empty pan until a drop of water rolls around it like a bead. Add the fat, then the food, dried well. It lets go by itself when it is ready to turn.",
        isPan = true,
    ),
    NonStick("non-stick", "Non-stick pan", 3.0, "Medium heat with just enough fat to shine. Never heat the pan empty.", isPan = true),
    CastIron("cast-iron", "Cast iron or griddle", 5.0, "Get it properly hot first. Oil the food rather than the pan, so it smokes less.", isPan = true, usualFat = "cofid:rapeseed-oil"),
    StirFry("stir-fry", "Stir-fry", 7.0, "Highest heat, small pieces, not too many at once. Keep them moving.", usualFat = "cofid:rapeseed-oil"),
    Oven("oven", "Oven", 4.0, "Toss in the oil and spread out in one layer at 200 °C, or 180 °C fan. Crowding makes it steam.", fatSoaksIn = true),
    AirFryer("air-fryer", "Air fryer", 2.0, "190 °C in one layer with a light coat of oil. Turn or shake halfway.", fatSoaksIn = true),
    Grill("grill", "Grill", 2.0, "Preheat until it is very hot. Brush with a little oil and turn once."),
    Barbecue("barbecue", "Barbecue", 2.0, "Wait until the coals are grey. Oil the food, not the grate."),
    DeepFry("deep-fry", "Deep fry", 12.0, "175 °C, in small batches, then drain on paper. The oil here is an estimate of what soaks in.", fatSoaksIn = true, usualFat = "cofid:sunflower-oil"),
    Boil("boil", "Boil", 0.0, "Plenty of boiling water. The salt here is what the food takes in, not what goes in the pan."),
    Steam("steam", "Steam", 0.0, "Over simmering water with the lid on. Nothing is added, and little is lost."),
    Poach("poach", "Poach", 0.0, "Barely simmering water or stock, with only the odd bubble."),
    SlowCook("slow-cook", "Slow cook or stew", 3.0, "Brown it in the fat first for flavour, then cover with liquid and cook gently until tender."),
    SousVide("sous-vide", "Sous vide", 3.0, "Cook it sealed in the water bath, dry it well, then sear for a minute a side."),
    Microwave("microwave", "Microwave", 0.0, "Cover it with a splash of water and leave to stand for a minute."),
    Scramble("scramble", "Scramble", 5.0, "Low heat, stirring all the time. Take it off just before it looks done.", usualFat = "cofid:butter"),
    ;

    val usesFat: Boolean get() = fatGramsPer150g > 0

    companion object {
        fun of(id: String?): CookingMethod? = entries.find { it.id == id }
    }
}

data class Cooking(val method: CookingMethod? = null, val splash: Boolean = false, val additions: List<Addition> = emptyList()) {
    val nutrients: Nutrients get() = additions.map { it.nutrients }.total()
    val isEmpty: Boolean get() = method == null && additions.isEmpty()

    fun find(role: AdditionRole): Addition? = additions.find { it.role == role }

    fun with(addition: Addition): Cooking {
        val canBeCombined = addition.role == AdditionRole.Sauce
        val index = additions.indexOfFirst { it.role == addition.role && (!canBeCombined || it.key == addition.key) }
        val changed = if (index < 0) additions + addition else additions.toMutableList().also { it[index] = addition }
        return copy(additions = changed.filter { it.grams > 0 }.sortedBy { it.role })
    }

    fun without(role: AdditionRole, key: String? = null): Cooking = copy(additions = additions.filterNot { it.role == role && (key == null || it.key == key) })
}

data class CookingPlan(val cooking: Cooking, val rawGrams: Double) {
    fun at(newRawGrams: Double): Cooking = cooking.copy(
        additions = cooking.additions.map { it.copy(grams = CookingGuide.rescale(it, cooking.method, from = rawGrams, to = newRawGrams)) }.filter { it.grams > 0 },
    )
}

enum class CookedAs(
    val methods: List<CookingMethod>,
    val finishesWithSplash: Boolean = false,
    val suitsBasting: Boolean = false,
    internal val shareOfUsualFat: Double = 1.0,
    internal val saltPercent: Double = 0.5,
    internal val pepperPercent: Double = 0.1,
    val whenReady: String? = null,
    val sauces: List<String> = emptyList(),
) {
    Poultry(
        listOf(CookingMethod.StainlessSteel, CookingMethod.NonStick, CookingMethod.AirFryer, CookingMethod.Oven, CookingMethod.Grill, CookingMethod.StirFry, CookingMethod.CastIron, CookingMethod.Barbecue, CookingMethod.Poach, CookingMethod.SlowCook, CookingMethod.SousVide),
        finishesWithSplash = true, suitsBasting = true, whenReady = "Ready at 75 °C in the thickest part, when the juices run clear.",
        sauces = listOf("mayonnaise", "barbecue-sauce", "gravy", "chilli-sauce", "pesto-green", "curry-sauce", "soy-sauce"),
    ),
    Steak(
        listOf(CookingMethod.CastIron, CookingMethod.StainlessSteel, CookingMethod.Barbecue, CookingMethod.Grill, CookingMethod.NonStick, CookingMethod.StirFry, CookingMethod.SousVide, CookingMethod.AirFryer),
        suitsBasting = true, whenReady = "About 55 °C in the middle is medium-rare, 60 °C medium and 70 °C well done. Rest it for 5 minutes.",
        sauces = listOf("mustard", "horseradish-sauce", "gravy", "barbecue-sauce", "mayonnaise"),
    ),
    PorkOrLamb(
        listOf(CookingMethod.StainlessSteel, CookingMethod.CastIron, CookingMethod.Grill, CookingMethod.Oven, CookingMethod.AirFryer, CookingMethod.NonStick, CookingMethod.Barbecue, CookingMethod.StirFry, CookingMethod.SlowCook, CookingMethod.SousVide),
        suitsBasting = true, whenReady = "Ready at 70 °C in the thickest part. Rest it for 5 minutes.",
        sauces = listOf("gravy", "mint-sauce", "mustard", "barbecue-sauce", "soy-sauce"),
    ),
    Stewing(listOf(CookingMethod.SlowCook, CookingMethod.Oven), whenReady = "Ready when it pulls apart with a fork.", sauces = listOf("gravy", "horseradish-sauce")),
    Joint(
        listOf(CookingMethod.Oven, CookingMethod.SlowCook, CookingMethod.AirFryer, CookingMethod.Barbecue), shareOfUsualFat = 0.5,
        whenReady = "Poultry and pork need 75 °C in the thickest part. Beef and lamb can stop at 55 °C for pink.",
        sauces = listOf("gravy", "horseradish-sauce", "mint-sauce", "mustard"),
    ),
    Mince(
        listOf(CookingMethod.StainlessSteel, CookingMethod.NonStick, CookingMethod.SlowCook, CookingMethod.CastIron), shareOfUsualFat = 0.0,
        whenReady = "It cooks in its own fat. Leave it alone at first so it browns, then break it up.",
        sauces = listOf("tomato-pasta-sauce", "chilli-sauce", "gravy"),
    ),
    Burger(
        listOf(CookingMethod.CastIron, CookingMethod.Grill, CookingMethod.Barbecue, CookingMethod.NonStick, CookingMethod.StainlessSteel, CookingMethod.AirFryer, CookingMethod.Oven), shareOfUsualFat = 0.0,
        whenReady = "Ready at 75 °C in the middle, with no pink left.",
        sauces = listOf("tomato-ketchup", "mayonnaise", "barbecue-sauce", "mustard"),
    ),
    Sausage(
        listOf(CookingMethod.Oven, CookingMethod.AirFryer, CookingMethod.Grill, CookingMethod.NonStick, CookingMethod.Barbecue, CookingMethod.StainlessSteel), shareOfUsualFat = 0.0, saltPercent = 0.0, pepperPercent = 0.0,
        whenReady = "Ready at 75 °C in the middle, with no pink left. They cook in their own fat.",
        sauces = listOf("tomato-ketchup", "brown-sauce", "mustard", "gravy"),
    ),
    Bacon(
        listOf(CookingMethod.NonStick, CookingMethod.Grill, CookingMethod.Oven, CookingMethod.AirFryer, CookingMethod.CastIron), shareOfUsualFat = 0.0, saltPercent = 0.0, pepperPercent = 0.0,
        whenReady = "Start it in a cold pan, so its own fat melts out and crisps it.",
        sauces = listOf("tomato-ketchup", "brown-sauce"),
    ),
    Fish(
        listOf(CookingMethod.NonStick, CookingMethod.StainlessSteel, CookingMethod.Oven, CookingMethod.AirFryer, CookingMethod.Steam, CookingMethod.Poach, CookingMethod.Grill, CookingMethod.Barbecue, CookingMethod.Microwave),
        finishesWithSplash = true, suitsBasting = true, whenReady = "Ready when it turns opaque and flakes easily. Cook it mostly on the skin side.",
        sauces = listOf("tartare-sauce", "mayonnaise", "butter", "pesto-green", "soy-sauce"),
    ),
    Shellfish(
        listOf(CookingMethod.NonStick, CookingMethod.StirFry, CookingMethod.StainlessSteel, CookingMethod.Grill, CookingMethod.Barbecue, CookingMethod.Boil),
        suitsBasting = true, whenReady = "Ready as soon as they turn pink and firm. A minute more makes them tough.",
        sauces = listOf("mayonnaise", "chilli-sauce", "butter", "soy-sauce"),
    ),
    Egg(
        listOf(CookingMethod.NonStick, CookingMethod.Scramble, CookingMethod.Poach, CookingMethod.Boil, CookingMethod.StainlessSteel, CookingMethod.Microwave), finishesWithSplash = true, suitsBasting = true, saltPercent = 0.3,
        sauces = listOf("tomato-ketchup", "brown-sauce", "chilli-sauce", "mayonnaise"),
    ),
    Vegetable(
        listOf(CookingMethod.StainlessSteel, CookingMethod.Steam, CookingMethod.StirFry, CookingMethod.Oven, CookingMethod.Boil, CookingMethod.AirFryer, CookingMethod.NonStick, CookingMethod.Microwave, CookingMethod.Grill),
        finishesWithSplash = true, saltPercent = 0.3, whenReady = "Ready when a knife goes in with a little resistance.",
        sauces = listOf("butter", "gravy", "soy-sauce", "pesto-green"),
    ),
    Potato(
        listOf(CookingMethod.Oven, CookingMethod.AirFryer, CookingMethod.Boil, CookingMethod.Steam, CookingMethod.NonStick, CookingMethod.Microwave, CookingMethod.DeepFry), shareOfUsualFat = 2.0, saltPercent = 0.4,
        whenReady = "For roast potatoes, boil them for 8 minutes and rough up the edges first.",
        sauces = listOf("butter", "gravy", "mayonnaise", "tomato-ketchup", "salad-cream"),
    ),
    Chips(
        listOf(CookingMethod.AirFryer, CookingMethod.Oven, CookingMethod.DeepFry), shareOfUsualFat = 0.0, saltPercent = 0.3, pepperPercent = 0.0,
        whenReady = "Already oiled at the factory, so they need no more.",
        sauces = listOf("tomato-ketchup", "mayonnaise", "gravy", "curry-sauce", "salad-cream"),
    ),
    Breaded(
        listOf(CookingMethod.AirFryer, CookingMethod.Oven, CookingMethod.Grill, CookingMethod.NonStick, CookingMethod.DeepFry), shareOfUsualFat = 0.0, saltPercent = 0.0, pepperPercent = 0.0,
        whenReady = "The coating already holds oil, so an air fryer or oven needs no more. Ready when it is piping hot in the middle.",
        sauces = listOf("tomato-ketchup", "mayonnaise", "barbecue-sauce", "chilli-sauce", "curry-sauce", "tartare-sauce"),
    ),
    Grain(
        listOf(CookingMethod.Boil, CookingMethod.Microwave, CookingMethod.StirFry), pepperPercent = 0.0,
        sauces = listOf("soy-sauce", "tomato-pasta-sauce", "pesto-green", "korma-or-tikka-masala-sauce", "butter", "chilli-sauce"),
    ),
    Pulse(listOf(CookingMethod.Boil, CookingMethod.SlowCook, CookingMethod.Microwave), saltPercent = 0.3, sauces = listOf("korma-or-tikka-masala-sauce", "chilli-sauce")),
    MeatFree(
        listOf(CookingMethod.NonStick, CookingMethod.StainlessSteel, CookingMethod.AirFryer, CookingMethod.Oven, CookingMethod.Grill, CookingMethod.StirFry, CookingMethod.Barbecue), saltPercent = 0.3,
        whenReady = "Press or pat it dry first, or it won't brown.",
        sauces = listOf("soy-sauce", "chilli-sauce", "barbecue-sauce", "mayonnaise"),
    ),
    ;

    companion object {
        private class Rule(val type: CookedAs, words: String, except: String? = null) {
            private val pattern = Regex("\\b($words)\\b")
            private val exception = except?.let { Regex("\\b($it)\\b") }
            fun matches(name: String) = pattern.containsMatchIn(name) && exception?.containsMatchIn(name) != true
        }

        private val readyToEatOrDish = Regex(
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
            Rule(Fish, "salmon|cod|haddock|sea ?bass|bream|tuna|mackerel|trout|plaice|sole|pollock|basa|halibut|monkfish|hake|coley|whiting|skate|swordfish|sardines|fish"),
            Rule(Joint, "whole roast chicken|whole chicken|joint|topside|silverside|leg of lamb|lamb shoulder|pork shoulder|roast beef|brisket"),
            Rule(Stewing, "stewing|braising|casserole steak|shin|oxtail|ribs"),
            Rule(PorkOrLamb, "pork|lamb|venison"),
            Rule(Poultry, "chicken|turkey|duck"),
            Rule(Steak, "steaks?|beef|sirloin|rump|ribeye|rib eye"),
            Rule(MeatFree, "tofu|tempeh|quorn|halloumi|paneer|seitan"),
            Rule(Pulse, "lentils?|chick ?peas|kidney beans|butter beans|black beans|split peas"),
            Rule(Grain, "rice|pasta|spaghetti|penne|fusilli|macaroni|linguine|tagliatelle|gnocchi|noodles|cous ?cous|quinoa|bulgh?ur"),
            Rule(Potato, "potato(es)?"),
            Rule(
                Vegetable,
                "broccoli|cauliflower|carrots?|peas|green beans|runner beans|spinach|cabbage|sprouts|courgettes?|aubergines?|mushrooms?|onions?|leeks?|" +
                    "peppers?|tomato(es)?|sweetcorn|corn on the cob|baby corn|asparagus|squash|pumpkin|parsnips?|kale|greens|mange ?tout|sugar snap peas|pak choi|fennel|celeriac|beetroot|okra|artichokes?|swede|turnips?|vegetables|stir fry",
            ),
        )

        /** First letters of McCance and Widdowson's groups: drinks, dairy, sweets, sauces, fats, fruit, herbs and nuts. */
        private const val NEVER_COOKED = "PQSWOFHG"

        fun byName(name: String): CookedAs? = name.lowercase().let { text -> rules.firstOrNull { it.matches(text) }?.type }

        fun of(food: Food): CookedAs? {
            if (food.isLiquid || food.isFromMenu || food.defaultState.provenance == Provenance.TypicalRecipe || food.key.startsWith("meal:") || food.key.startsWith("photo:")) return null
            val name = food.name.lowercase()
            val type = byName(name)
            // Halloumi is filed under dairy and frozen chips under snacks.
            val group = food.category.first()
            if (group in NEVER_COOKED && !food.category.startsWith("SN") || group == 'B' && type != MeatFree) return null
            val uncooked = food.states.any { it.kind == StateKind.Uncooked }
            return type?.takeIf { uncooked || !readyToEatOrDish.containsMatchIn(name) }
        }
    }
}

/** Suggests amounts from ordinary home cooking. Once the user corrects one, that is used for every food of the same kind cooked the same way. */
object CookingGuide {
    const val SALT = "cofid:salt"
    const val PEPPER = "cofid:black-pepper"
    const val BUTTER = "cofid:butter"
    const val SPRAY = "cofid:cooking-spray-1-cal"
    const val GRAMS_OF_A_SPRAY = 0.2

    const val SPLASH = "Once it has browned, add about 3 tablespoons of water, put the lid on and let the steam finish it on a medium-low heat."
    const val BASTE = "For the last 2 minutes, melt the butter in the pan, tilt it and keep spooning the butter over."

    val fats = listOf("cofid:olive-oil", BUTTER, SPRAY, "cofid:rapeseed-oil", "cofid:sunflower-oil", "cofid:vegetable-oil", "cofid:coconut-oil", "cofid:ghee-butter", "cofid:lard")

    const val BASTING_BUTTER_GRAMS = 15.0

    val sauces: List<String> = CookedAs.entries.flatMap { it.sauces }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { sauceKey(it.key) }

    fun sauceKey(slug: String) = "cofid:$slug"

    private const val REFERENCE_PORTION = 150.0
    private const val SPOONFUL_OF_SAUCE = 15.0
    private const val TEASPOON_OF_FAT = 4.5
    private const val FIVE_SPRAYS = 5 * GRAMS_OF_A_SPRAY

    /** Twice the food needs less than twice the fat, because most of that only coats the pan. */
    private const val PAN_COATING_EXPONENT = 0.7

    private val wholeFatWords = Regex("\\b(oil|oils|fried|butter|lard|dripping)\\b")

    private val methodSaidByState = mapOf(
        "grilled" to CookingMethod.Grill, "boiled" to CookingMethod.Boil, "steamed" to CookingMethod.Steam, "poached" to CookingMethod.Poach,
        "microwaved" to CookingMethod.Microwave, "baked" to CookingMethod.Oven, "roast" to CookingMethod.Oven, "roasted" to CookingMethod.Oven,
        "scrambled" to CookingMethod.Scramble, "stir-fried" to CookingMethod.StirFry, "deep-fried" to CookingMethod.DeepFry, "stewed" to CookingMethod.SlowCook,
        "casseroled" to CookingMethod.SlowCook, "barbecued" to CookingMethod.Barbecue,
    )

    fun uncookedGrams(state: FoodState, grams: Double): Double =
        if (state.kind == StateKind.Cooked) grams / (state.yieldFactor ?: 1.0) else grams

    fun includesFat(state: FoodState): Boolean {
        val label = state.label?.lowercase() ?: return false
        return state.kind == StateKind.Cooked && !label.startsWith("dry-fried") && wholeFatWords.containsMatchIn(label)
    }

    fun methods(type: CookedAs, state: FoodState, past: List<CookingPlan>): List<CookingMethod> {
        val said = state.label?.lowercase()?.let { label -> methodSaidByState.entries.find { label.startsWith(it.key) }?.value }
        val used = past.mapNotNull { it.cooking.method }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        return (listOfNotNull(said) + used + type.methods).distinct()
    }

    fun plan(type: CookedAs, method: CookingMethod, state: FoodState, rawGrams: Double, past: List<CookingPlan>, pantry: Map<String, Food>): CookingPlan {
        val amount = rawGrams.takeIf { it > 0 } ?: REFERENCE_PORTION
        val lastTime = past.firstOrNull { it.cooking.method == method }
        if (lastTime != null) {
            val roles = setOf(AdditionRole.Salt, AdditionRole.Pepper) + setOfNotNull(AdditionRole.Fat.takeUnless { includesFat(state) })
            return CookingPlan(lastTime.at(amount).let { it.copy(additions = it.additions.filter { addition -> addition.role in roles }) }, amount)
        }
        val fat = past.firstNotNullOfOrNull { plan -> plan.cooking.find(AdditionRole.Fat)?.key }?.takeIf { it in pantry } ?: method.usualFat
        val additions = listOf(AdditionRole.Fat to fat, AdditionRole.Salt to SALT, AdditionRole.Pepper to PEPPER).mapNotNull { (role, key) ->
            val usual = suggest(role, type, method, state, amount)
            pantry[key]?.asAddition(role, if (key == SPRAY && usual > 0) FIVE_SPRAYS else usual)
        }
        return CookingPlan(Cooking(method, additions = additions), amount)
    }

    fun Food.asAddition(role: AdditionRole, grams: Double) = Addition(role, key, name, defaultState.per100, grams)

    fun usualHelping(sauce: Food): Double = UsualHelping.weighed(sauce.key)?.grams ?: sauce.servingGrams ?: SPOONFUL_OF_SAUCE

    fun suggest(role: AdditionRole, type: CookedAs, method: CookingMethod?, state: FoodState, rawGrams: Double): Double = when (role) {
        AdditionRole.Fat -> when {
            method == null || includesFat(state) -> 0.0
            method == CookingMethod.DeepFry -> method.fatGramsPer150g
            else -> method.fatGramsPer150g * type.shareOfUsualFat
        } * growth(role, method, rawGrams)
        AdditionRole.Baste -> BASTING_BUTTER_GRAMS * growth(role, method, rawGrams)
        AdditionRole.Salt -> rawGrams * type.saltPercent / 100
        AdditionRole.Pepper -> rawGrams * type.pepperPercent / 100
        AdditionRole.Sauce -> SPOONFUL_OF_SAUCE
    }

    /** As much as of the fat it replaces, but a spray never replaces a spoonful gram for gram. */
    fun gramsOfChosenFat(key: String, type: CookedAs, method: CookingMethod?, state: FoodState, rawGrams: Double, cooking: Cooking?): Double {
        val replaced = cooking?.find(AdditionRole.Fat)
        return when {
            key == SPRAY -> replaced?.takeIf { it.isSprayed }?.grams ?: FIVE_SPRAYS
            replaced != null && !replaced.isSprayed -> replaced.grams
            else -> suggest(AdditionRole.Fat, type, method, state, rawGrams).takeIf { it > 0 } ?: TEASPOON_OF_FAT
        }
    }

    /** @return the grams that suit [to] grams of food when [addition] suits [from] grams. */
    fun rescale(addition: Addition, method: CookingMethod?, from: Double, to: Double): Double {
        val role = addition.role
        val grams = if (from <= 0 || to <= 0 || from == to) addition.grams else addition.grams * growth(role, method, to) / growth(role, method, from)
        return if (addition.isSprayed) (grams / GRAMS_OF_A_SPRAY).roundToInt().coerceAtLeast(1) * GRAMS_OF_A_SPRAY else round(role, grams)
    }

    private fun growth(role: AdditionRole, method: CookingMethod?, rawGrams: Double): Double {
        val portions = rawGrams / REFERENCE_PORTION
        return when (role) {
            AdditionRole.Fat -> if (method?.fatSoaksIn == true) portions else portions.pow(PAN_COATING_EXPONENT)
            AdditionRole.Baste -> portions.pow(PAN_COATING_EXPONENT)
            AdditionRole.Salt, AdditionRole.Pepper -> portions
            AdditionRole.Sauce -> 1.0
        }
    }

    private fun round(role: AdditionRole, grams: Double): Double {
        val perGram = if (role == AdditionRole.Salt || role == AdditionRole.Pepper) 10 else if (grams < 10) 2 else 1
        return Math.round(grams * perGram) / perGram.toDouble()
    }
}
