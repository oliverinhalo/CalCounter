package app.calcounter.domain

/** How sure we are of a measure's weight. */
enum class MeasurePrecision { Exact, Typical, Rough }

/**
 * A unit the user can count in.
 *
 * @property id stable identity used to remember the last unit and personal calibrations.
 */
data class Measure(val id: String, val label: String, val grams: Double, val precision: MeasurePrecision) {
    val isWeight: Boolean get() = id == GRAMS || id == MILLILITRES

    companion object {
        const val GRAMS = "g"
        const val MILLILITRES = "ml"
    }
}

/** Physical form of a food, which decides how much of it fits on a spoon and which measures make sense. */
enum class FoodForm(internal val density: Double) {
    Liquid(1.0),
    Oil(0.91),
    Thick(1.03),
    Syrup(1.4),
    Spread(1.0),
    Sugar(0.85),
    Flour(0.55),
    DryGrain(0.82),
    DryPasta(0.38),
    Flakes(0.38),
    CookedGrain(0.68),
    CookedPasta(0.55),
    Beans(0.75),
    Mash(1.0),
    Dish(0.95),
    Mince(0.7),
    Vegetables(0.6),
    Leaves(0.1),
    Berries(0.62),
    Nuts(0.6),
    Crisps(0.12),
    Cheese(0.42),
    Solid(1.0),
    ;

    companion object {
        private class NameRule(val pattern: Regex, val form: FoodForm)

        private fun words(vararg words: String) = Regex("\\b(${words.joinToString("|")})\\b")

        private val dry = setOf(StateKind.Uncooked, StateKind.AsEaten)

        private val byName = listOf(
            NameRule(words("oil", "ghee"), Oil),
            NameRule(words("honey", "syrup", "treacle", "molasses"), Syrup),
            NameRule(words("peanut butter", "almond butter", "nutella", "jam", "marmalade", "spread", "butter", "margarine", "lurpak"), Spread),
            NameRule(words("sugar", "salt"), Sugar),
            NameRule(words("flour", "cocoa powder", "protein powder", "whey", "custard powder"), Flour),
            NameRule(words("mash", "mashed"), Mash),
            NameRule(words("houmous", "hummus", "yogurt", "yoghurt", "ketchup", "mayonnaise", "sauce", "custard", "cream", "soup", "pesto", "dip"), Thick),
            NameRule(words("oats", "granola", "muesli", "bran flakes", "corn ?flakes", "cereal"), Flakes),
            NameRule(words("porridge"), Thick),
            NameRule(words("crisps", "popcorn", "tortilla chips"), Crisps),
            NameRule(words("mince", "quorn pieces"), Mince),
            NameRule(words("lettuce", "spinach", "rocket", "watercress", "salad leaves", "kale"), Leaves),
            NameRule(words("lentils?", "beans?", "peas", "chick ?peas", "sweetcorn"), Beans),
            NameRule(words("blueberr(y|ies)", "raspberr(y|ies)", "strawberr(y|ies)", "blackberr(y|ies)", "grapes", "raisins", "sultanas"), Berries),
            NameRule(words("nuts?", "almonds?", "cashews?", "peanuts?", "walnuts?", "pistachios?", "seeds"), Nuts),
        )

        fun of(food: Food, state: FoodState): FoodForm {
            val name = food.name.lowercase()
            val category = food.category
            val isDry = state.kind in dry && state.per100.kcal > 280
            when {
                food.isLiquid && category != "OC" && !words("yogurt", "yoghurt", "sauce", "soup", "oil").containsMatchIn(name) -> return Liquid
                category == "AC" || words("rice", "couscous", "cous cous", "quinoa", "bulgur").containsMatchIn(name) && category !in setOf("AM", "SN", "MR", "AI") ->
                    return if (isDry) DryGrain else CookedGrain
                category == "AD" || words("pasta", "spaghetti", "penne", "fusilli", "noodles").containsMatchIn(name) && category != "MR" ->
                    return if (isDry) DryPasta else CookedPasta
                category.startsWith("BL") -> return if (words("soft", "cottage", "spread").containsMatchIn(name)) Thick else Cheese
            }
            byName.firstOrNull { it.pattern.containsMatchIn(name) }?.let { return it.form }
            return when {
                category == "MR" || category == "DR" -> Dish
                category.startsWith("W") || category.startsWith("BN") -> Thick
                category.startsWith("BA") -> Liquid
                category == "OC" -> Oil
                category.startsWith("DB") || category.startsWith("DF") -> Beans
                category.startsWith("DA") -> Solid
                category.startsWith("D") -> Vegetables
                category.startsWith("G") -> Nuts
                category.startsWith("AI") -> Flakes
                category.startsWith("SN") -> Crisps
                else -> Solid
            }
        }
    }
}

/**
 * Builds the list of sensible measures for a food.
 *
 * Volumes are what the utensil holds in normal use, not level laboratory volumes: a "large spoon" of rice is heaped.
 * Every weight can be overridden by the user's own calibration.
 */
object MeasureCatalog {
    private enum class Utensil(val id: String, val label: String, val millilitres: Double) {
        Teaspoon("tsp", "Teaspoon", 5.0),
        Dessertspoon("dsp", "Dessert spoon", 10.0),
        Tablespoon("tbsp", "Tablespoon", 15.0),
        HeapedTablespoon("tbsp-heaped", "Heaped tablespoon", 28.0),
        LargeSpoon("spoon-large", "Large serving spoon", 58.0),
        Ladle("ladle", "Ladle", 120.0),
        Cup("cup", "Cup", 250.0),
        Mug("mug", "Mug", 300.0),
        Glass("glass", "Glass", 250.0),
        Splash("splash", "Splash", 20.0),
        Drizzle("drizzle", "Drizzle", 8.0),
        SmallBowl("bowl-small", "Small bowl", 250.0),
        LargeBowl("bowl-large", "Large bowl", 450.0),
        Handful("handful", "Handful", 65.0),
        Scoop("scoop", "Scoop", 55.0),
    }

    private val chunks = listOf(
        Measure("chunk-small", "Small chunk", 12.0, MeasurePrecision.Rough),
        Measure("chunk", "Chunk", 25.0, MeasurePrecision.Rough),
        Measure("chunk-large", "Large chunk", 50.0, MeasurePrecision.Rough),
    )

    private val spoons = listOf(Utensil.Teaspoon, Utensil.Dessertspoon, Utensil.Tablespoon)
    private val served = listOf(Utensil.LargeSpoon, Utensil.HeapedTablespoon, Utensil.SmallBowl, Utensil.LargeBowl)

    private val utensils: Map<FoodForm, List<Utensil>> = mapOf(
        FoodForm.Liquid to listOf(Utensil.Glass, Utensil.Mug, Utensil.Cup, Utensil.Splash) + spoons,
        FoodForm.Oil to listOf(Utensil.Teaspoon, Utensil.Tablespoon, Utensil.Drizzle),
        FoodForm.Thick to listOf(Utensil.Tablespoon, Utensil.HeapedTablespoon, Utensil.Teaspoon, Utensil.LargeSpoon, Utensil.Ladle, Utensil.SmallBowl, Utensil.LargeBowl),
        FoodForm.Syrup to spoons + Utensil.Drizzle,
        FoodForm.Spread to spoons,
        FoodForm.Sugar to spoons,
        FoodForm.Flour to listOf(Utensil.Tablespoon, Utensil.HeapedTablespoon, Utensil.Teaspoon, Utensil.Scoop, Utensil.Cup),
        FoodForm.DryGrain to listOf(Utensil.Handful, Utensil.HeapedTablespoon, Utensil.Cup, Utensil.Mug),
        FoodForm.DryPasta to listOf(Utensil.Handful, Utensil.Cup, Utensil.Mug),
        FoodForm.Flakes to listOf(Utensil.HeapedTablespoon, Utensil.Handful, Utensil.Cup, Utensil.SmallBowl),
        FoodForm.CookedGrain to served + Utensil.Cup,
        FoodForm.CookedPasta to served + Utensil.Cup,
        FoodForm.Beans to served + Utensil.Handful,
        FoodForm.Mash to listOf(Utensil.LargeSpoon, Utensil.HeapedTablespoon, Utensil.SmallBowl),
        FoodForm.Dish to listOf(Utensil.LargeSpoon, Utensil.Ladle, Utensil.SmallBowl, Utensil.LargeBowl),
        FoodForm.Mince to listOf(Utensil.LargeSpoon, Utensil.HeapedTablespoon, Utensil.Handful),
        FoodForm.Vegetables to listOf(Utensil.LargeSpoon, Utensil.Handful, Utensil.HeapedTablespoon, Utensil.SmallBowl),
        FoodForm.Leaves to listOf(Utensil.Handful, Utensil.SmallBowl),
        FoodForm.Berries to listOf(Utensil.Handful, Utensil.HeapedTablespoon, Utensil.SmallBowl),
        FoodForm.Nuts to listOf(Utensil.Handful, Utensil.HeapedTablespoon, Utensil.Teaspoon),
        FoodForm.Crisps to listOf(Utensil.Handful, Utensil.SmallBowl),
        FoodForm.Cheese to listOf(Utensil.Handful, Utensil.HeapedTablespoon),
        FoodForm.Solid to emptyList(),
    )

    /** Light foods are grabbed in bigger fistfuls than their loose volume suggests. */
    private val handfulGrams = mapOf(
        FoodForm.Leaves to 25.0,
        FoodForm.Crisps to 12.0,
        FoodForm.Nuts to 30.0,
        FoodForm.Berries to 50.0,
        FoodForm.Cheese to 28.0,
        FoodForm.DryPasta to 40.0,
        FoodForm.Flakes to 25.0,
    )

    private val bowlGrams = mapOf(FoodForm.Leaves to 40.0, FoodForm.Crisps to 25.0)

    private val chunkable = setOf(FoodForm.Solid, FoodForm.Cheese, FoodForm.Vegetables)
    private val uncookedPiece = Regex("\\braw\\b", RegexOption.IGNORE_CASE)
    /** Rice in a microwave pouch is sold cooked. */
    private val cookedPiece = Regex("\\b(cooked|pouch)\\b", RegexOption.IGNORE_CASE)
    private val dryPiece = Regex("\\bdry\\b", RegexOption.IGNORE_CASE)

    /**
     * @param calibrations personal gram weights keyed by measure id; they replace the typical weight and are exact.
     */
    fun forFood(food: Food, state: FoodState, calibrations: Map<String, Double> = emptyMap()): List<Measure> {
        val form = FoodForm.of(food, state)
        val result = mutableListOf(
            if (food.isLiquid) Measure(Measure.MILLILITRES, "ml", 1.0, MeasurePrecision.Exact)
            else Measure(Measure.GRAMS, "g", 1.0, MeasurePrecision.Exact),
        )
        food.pieces.filter { fits(it, state) }.mapTo(result) {
            Measure("piece:${it.name}", it.name, it.grams, MeasurePrecision.Typical)
        }
        food.servingGrams?.let { result += Measure("serving", "Serving", it, MeasurePrecision.Exact) }
        food.packGrams?.takeIf { it <= 1500 && it != food.servingGrams }?.let {
            result += Measure("pack", "Whole pack", it, MeasurePrecision.Exact)
        }
        utensils.getValue(form).mapTo(result) { utensil ->
            Measure(utensil.id, utensil.label, utensilGrams(utensil, form), MeasurePrecision.Rough)
        }
        if (form in chunkable) result += chunks
        return result.distinctBy { it.label.lowercase() }.map { measure ->
            calibrations[measure.id]?.takeUnless { measure.isWeight }
                ?.let { measure.copy(grams = it, precision = MeasurePrecision.Exact) }
                ?: measure
        }
    }

    /** A utensil that isn't usually offered for the food but was asked for by name, such as a tablespoon of chicken. */
    fun anyUtensil(id: String, food: Food, state: FoodState): Measure? = Utensil.entries.find { it.id == id }
        ?.let { Measure(it.id, it.label, utensilGrams(it, FoodForm.of(food, state)), MeasurePrecision.Rough) } ?: chunks.find { it.id == id }

    /** The piece meant by "an apple": the medium one, or else the first. */
    fun naturalPiece(measures: List<Measure>): Measure? {
        val pieces = measures.filter { it.id.startsWith("piece:") }
        return pieces.firstOrNull { it.label.startsWith("Medium") } ?: pieces.firstOrNull() ?: measures.firstOrNull { it.id == "serving" }
    }

    private fun utensilGrams(utensil: Utensil, form: FoodForm): Double {
        val fixed = when (utensil) {
            Utensil.Handful -> handfulGrams[form]
            Utensil.SmallBowl -> bowlGrams[form]
            else -> null
        }
        val grams = fixed ?: (utensil.millilitres * form.density)
        return if (grams < 10) Math.round(grams * 2) / 2.0 else Math.round(grams).toDouble()
    }

    /** Hides "Rasher, cooked" when the raw state is selected and the other way round. */
    private fun fits(piece: Piece, state: FoodState): Boolean = when (state.kind) {
        StateKind.Uncooked -> !cookedPiece.containsMatchIn(piece.name)
        StateKind.Cooked -> !uncookedPiece.containsMatchIn(piece.name) && !dryPiece.containsMatchIn(piece.name)
        StateKind.AsEaten -> true
    }
}
