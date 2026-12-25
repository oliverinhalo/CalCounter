package app.calcounter.domain

import kotlin.math.abs

enum class MeasurePrecision { Exact, Typical, Rough }

/** The [id] stays the same between versions, because the last unit and the user's own weights are remembered by it. */
data class Measure(val id: String, val label: String, val grams: Double, val precision: MeasurePrecision) {
    val isWeight: Boolean get() = id == GRAMS || id == MILLILITRES
    val isPiece: Boolean get() = id.startsWith(PIECE) || id == SERVING && label != SERVING_LABEL || id == PACK && label != PACK_LABEL

    companion object {
        const val GRAMS = "g"
        const val MILLILITRES = "ml"
        const val PIECE = "piece:"
        const val SERVING = "serving"
        const val SERVING_LABEL = "Serving"
        const val PACK = "pack"
        const val PACK_LABEL = "Whole pack"
    }
}

/** A weight says nothing about a food that can only be counted, so that is one helping. */
fun List<Measure>.weighing(grams: Double): Counted = first().let { if (it.isWeight) Counted(it, grams) else Counted(it, 1.0) }

/** Nobody eats 180 breasts or 60 spoons, so those are grams. 60 almonds may well be almonds. */
fun List<Measure>.meantBy(typed: Double, chosen: Measure): Measure {
    val isSurelyWeight = !chosen.isWeight && typed >= 50 && (!chosen.isPiece || typed * chosen.grams > 500)
    return firstOrNull { isSurelyWeight && it.isWeight } ?: chosen
}

/** Decides how much of a food fits on a spoon, and which measures make sense for it. */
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
            NameRule(words("flour", "(?<!baking )powder", "whey", "cinnamon", "paprika", "turmeric", "cumin", "cayenne", "nutmeg", "allspice", "garam masala", "mixed spice", "five spice"), Flour),
            NameRule(words("mash", "mashed"), Mash),
            NameRule(words("houmous", "hummus", "yogurt", "yoghurt", "ketchup", "mayonnaise", "sauce", "custard", "cream", "soup", "pesto", "dip", "puree", "paste", "passata"), Thick),
            NameRule(words("oats", "granola", "muesli", "bran flakes", "corn ?flakes", "cereal", "nutritional yeast"), Flakes),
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
                category == "AD" || words("pasta", "spaghetti", "penne", "fusilli", "noodles").containsMatchIn(name) && category != "MR" && !words("sauce").containsMatchIn(name) ->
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

/** Volumes are what a utensil holds in normal use, not level ones: a "large spoon" of rice is heaped. */
object MeasureCatalog {
    private enum class Utensil(val id: String, val label: String, val millilitres: Double) {
        Teaspoon("tsp", "Teaspoon", 5.0),
        HeapedTeaspoon("tsp-heaped", "Heaped teaspoon", 9.0),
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
    private const val CUP_OF_PIECES = 150.0

    private val chunkable = setOf(FoodForm.Solid, FoodForm.Cheese, FoodForm.Vegetables)
    private val rawPiece = Regex("\\braw\\b", RegexOption.IGNORE_CASE)
    private val cookedPiece = Regex("\\b(cooked|pouch|tin)\\b", RegexOption.IGNORE_CASE)
    private val dryPiece = Regex("\\bdry\\b", RegexOption.IGNORE_CASE)
    private val roastPiece = Regex("\\broast\\b", RegexOption.IGNORE_CASE)

    fun forFood(food: Food, state: FoodState, ownGramsById: Map<String, Double> = emptyMap()): List<Measure> {
        if (food.comesInOwnSizes) return ownSizes(food)
        val form = FoodForm.of(food, state)
        val result = mutableListOf(
            if (food.isLiquid) Measure(Measure.MILLILITRES, "ml", 1.0, MeasurePrecision.Exact)
            else Measure(Measure.GRAMS, "g", 1.0, MeasurePrecision.Exact),
        )
        food.pieces.filter { suitsState(it, state) }.mapTo(result) {
            Measure(Measure.PIECE + it.name, it.name, it.grams, MeasurePrecision.Typical)
        }
        val printed = if (food.pieces.isEmpty()) KnownPieces.printedOn(food) else null
        val workedOut = if (food.pieces.isEmpty() && printed == null) KnownPieces.oneOfPack(food) else null
        val servingAndPack = servingAndPack(food, printed ?: workedOut)
        printed?.takeIf { piece -> servingAndPack.none { it.label == piece.name } }?.let { result += Measure(Measure.PIECE + it.name, it.name, it.grams, MeasurePrecision.Exact) }
        val typical = workedOut ?: if (food.pieces.isEmpty()) typicalPiece(food, printed) else null
        typical?.takeIf { piece -> servingAndPack.none { it.label == piece.name } }?.let { result += Measure(Measure.PIECE + it.name, it.name, it.grams, MeasurePrecision.Typical) }
        result += servingAndPack
        utensils.getValue(form).mapTo(result) { utensil ->
            Measure(utensil.id, utensil.label, utensilGrams(utensil, form), MeasurePrecision.Rough)
        }
        if (form in chunkable) result += chunks
        return result.distinctBy { it.label.lowercase() }.map { measure ->
            ownGramsById[measure.id]?.takeUnless { measure.isWeight }
                ?.let { measure.copy(grams = it, precision = MeasurePrecision.Exact) }
                ?: measure
        }
    }

    private fun ownSizes(food: Food): List<Measure> =
        listOf(Measure(Measure.GRAMS, "g", 1.0, MeasurePrecision.Exact)).filter { food.isWeightKnown } + food.pieces.map { Measure(Measure.PIECE + it.name, it.name, it.grams, MeasurePrecision.Exact) }

    /** A yule log of 470 g is a piece on its pack, but it's eaten by the slice. */
    private const val WHOLE_THING = 4

    private fun typicalPiece(food: Food, printed: Piece?): Piece? =
        KnownPieces.typicalOf(food)?.takeIf { printed == null || KnownPieces.isContainer(printed) || printed.grams > WHOLE_THING * it.grams }

    /** "1 bar (42 g)" is shown as a bar, which is clearer than a serving. */
    private fun servingAndPack(food: Food, printed: Piece?): List<Measure> {
        fun measure(id: String, label: String, grams: Double) = Measure(id, printed?.takeIf { abs(it.grams - grams) < 0.5 }?.name ?: label, grams, MeasurePrecision.Exact)
        return listOfNotNull(
            food.servingGrams?.let { measure(Measure.SERVING, Measure.SERVING_LABEL, it) },
            food.packGrams?.takeIf { it <= 1500 && it != food.servingGrams }?.let { measure(Measure.PACK, Measure.PACK_LABEL, it) },
        )
    }

    fun utensilOutsideTheUsualOnes(id: String, food: Food, state: FoodState): Measure? {
        if (food.comesInOwnSizes) return null
        val utensil = Utensil.entries.find { it.id == id } ?: return chunks.find { it.id == id }
        return Measure(id, utensil.label, utensilGrams(utensil, FoodForm.of(food, state)), MeasurePrecision.Rough)
    }

    fun naturalPiece(food: Food, measures: List<Measure>): Measure? {
        val pieces = measures.filter { it.isPiece }
        if (food.comesInOwnSizes) return pieces.firstOrNull()
        return pieces.firstOrNull { it.label.startsWith("Medium") } ?: pieces.firstOrNull() ?: measures.firstOrNull { it.id == Measure.SERVING }
    }

    private fun utensilGrams(utensil: Utensil, form: FoodForm): Double {
        val fixed = when (utensil) {
            Utensil.Handful -> handfulGrams[form]
            Utensil.SmallBowl -> bowlGrams[form]
            Utensil.Cup -> CUP_OF_PIECES.takeIf { form == FoodForm.Solid }
            else -> null
        }
        val grams = fixed ?: (utensil.millilitres * form.density)
        return if (grams < 10) Math.round(grams * 2) / 2.0 else Math.round(grams).toDouble()
    }

    private fun suitsState(piece: Piece, state: FoodState): Boolean = when {
        roastPiece.containsMatchIn(piece.name) -> state.label.orEmpty().contains("roast", ignoreCase = true)
        else -> suits(piece, state.kind)
    }

    private fun suits(piece: Piece, kind: StateKind): Boolean = when (kind) {
        StateKind.Uncooked -> !cookedPiece.containsMatchIn(piece.name)
        StateKind.Cooked -> !rawPiece.containsMatchIn(piece.name) && !dryPiece.containsMatchIn(piece.name)
        StateKind.AsEaten, StateKind.WithMilk -> true
    }
}
