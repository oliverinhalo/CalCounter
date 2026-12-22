package app.calcounter.domain

/** How many of which measure. */
data class Counted(val measure: Measure, val quantity: Double) {
    val grams: Double get() = measure.grams * quantity
}

/** Turns "2 large" or "a tin" into one of a food's own measures. */
object SaidMeasure {
    /** Words for the same container or cut: a "tin" may be stored as a pack, and a "slice" of bacon as a rasher. */
    private val sameThing = mapOf(
        "tin" to setOf("tin", "can"), "pack" to setOf("pack", "bag", "packet", "sachet", "box", "carton"), "pot" to setOf("pot", "tub", "punnet"),
        "slice" to setOf("slice", "rasher"), "rasher" to setOf("rasher", "slice"), "stick" to setOf("stick", "bar"), "bar" to setOf("bar", "stick"),
        "bottle" to setOf("bottle"), "jar" to setOf("jar"), "carton" to setOf("carton", "pack"), "measure" to setOf("measure", "single", "shot"),
        "shot" to setOf("single", "measure", "espresso", "shot"), "portion" to setOf("portion", "serving"), "cup" to setOf("cup"), "mug" to setOf("mug", "cup"),
        "square" to setOf("square"), "chunk" to setOf("chunk", "piece", "matchbox"), "glass" to setOf("glass", "flute"),
    )

    private val buttered = setOf("slice", "roll", "bagel", "crumpet", "muffin", "scone", "teacake", "bun", "croissant", "pancake", "cracker", "oatcake", "crispbread")

    /** What food is served with: rice on a spoon or in a bowl has been cooked. */
    private val served = setOf("spoon", "ladle", "bowl", "portion", "tablespoon")

    /** Whether [unit] tells that a food was weighed cooked. Oats are measured dry even when it's called a bowl of porridge. */
    fun meansCooked(unit: String?, food: Food): Boolean = unit in served && food.hasCookingChoice &&
        food.states.first { it.kind == StateKind.Uncooked }.let { FoodForm.of(food, it) } in setOf(FoodForm.DryGrain, FoodForm.DryPasta, FoodForm.Vegetables, FoodForm.Mince, FoodForm.Beans)

    /** Containers whose contents are a packet's worth when nothing better is known. */
    private val packs = setOf("tin", "pack", "pot", "bottle", "jar", "carton", "bar")
    private val servings = setOf("portion", "bowl", "scoop")

    /** A small or large helping, next to a normal one. */
    private val helpings = mapOf("small" to 0.7, "large" to 1.5)
    private val fractions = Regex("^(half|quarter|small half)\\b", RegexOption.IGNORE_CASE)
    private val sizeWords = setOf("small", "medium", "large", "mini", "thin", "thick", "whole", "single", "double")

    /** How many normal helpings a "large plate" is, for food that has no portions of its own in that size. */
    fun helping(said: SaidAmount): Double = helpings[said.size] ?: 1.0

    /**
     * @param measures everything the food can be counted in, weights first.
     * @param usual the measure the user counted this food in last time.
     * @return null when nothing was said, or what was said fits no measure: the usual portion is then the best answer.
     */
    fun find(food: Food, state: FoodState, said: SaidAmount, name: String, measures: List<Measure>, usual: String? = null): Counted? {
        val weight = measures.first()
        val pieces = measures.filter { it.isPiece }
        val number = said.number ?: 1.0
        val unit = said.unit
        if (unit == null && said.grams != null) return Counted(weight, said.grams)
        if (said.isEmpty) return null

        val nameWords = SearchText.words(name).map(FoodRanker::singular).toSet()
        val piece = pieces.filter { unit == null || it.words.any { word -> word in sameThing.getOrDefault(unit, setOf(unit)) } }
            .maxByOrNull { score(it, said.size, nameWords, usual) }
        if (piece != null && unit != null) return Counted(piece, number)
        if (said.grams != null) return Counted(weight, said.grams)
        if (unit != null) {
            utensil(unit, said.size, food, state, measures)?.let { return Counted(it, number) }
            val pack = measures.find { it.id == "pack" }
            val serving = measures.find { it.id == "serving" }
            return when {
                unit in packs -> (pack ?: serving)?.let { Counted(it, number) }
                unit in servings -> serving?.let { Counted(it, number * helping(said)) }
                // "2 fillets of plaice", when no fillet is known.
                else -> (piece ?: MeasureCatalog.naturalPiece(measures))?.let { Counted(it, number) }
            }
        }
        // Counted by itself: "2 eggs", "a large banana", "200 chicken".
        val counted = piece ?: measures.find { it.id == "serving" }
        val looksLikeGrams = number >= 10 && (number >= 50 || counted == null || number * counted.grams > 2_500)
        return when {
            looksLikeGrams -> Counted(weight, number)
            counted != null -> Counted(counted, number)
            else -> null
        }
    }

    private val Measure.isPiece: Boolean get() = id.startsWith("piece:")
    private val Measure.words: List<String> get() = SearchText.words(label).map(FoodRanker::singular)

    private fun score(piece: Measure, size: String?, nameWords: Set<String>, usual: String?): Int {
        val words = piece.words
        val its = words.firstOrNull { it in sizeWords }
        return listOf(
            if (size != null && size in words) 16 else 0,
            if (size != null && its != null && its != size) -8 else 0,
            // "3 goujons" means that piece of breaded chicken, not a whole breast.
            if (words.any { it in nameWords }) 4 else 0,
            if (piece.id == usual) 3 else 0,
            when (its) { "medium", "whole", "single" -> 2; null -> 1; else -> 0 },
            // Half an avocado is half of a whole one, not half of a half.
            if (fractions.containsMatchIn(piece.label)) -6 else 0,
        ).sum()
    }

    private fun utensil(unit: String, size: String?, food: Food, state: FoodState, measures: List<Measure>): Measure? {
        val id = when (unit) {
            "teaspoon" -> "tsp"
            "dessertspoon" -> "dsp"
            "tablespoon" -> if (size == "heaped" || size == "large") "tbsp-heaped" else "tbsp"
            "spoon" -> when (size) { "large", "heaped" -> "spoon-large"; "small" -> "tsp"; else -> "tbsp" }
            "bowl" -> when {
                size == null || size == "medium" -> return measures.find { it.id == "serving" }
                // A bowl of porridge isn't a bowlful of dry oats.
                state.kind == StateKind.Uncooked && FoodForm.of(food, state) == FoodForm.Flakes -> return null
                else -> if (size == "large") "bowl-large" else "bowl-small"
            }
            "chunk", "piece" -> when (size) { "small", "mini" -> "chunk-small"; "large" -> "chunk-large"; else -> "chunk" }.takeIf { unit == "chunk" || measures.none { it.isPiece } } ?: return null
            "scoop" -> "scoop".takeIf { measures.any { it.id == "scoop" } } ?: return null
            "handful", "ladle", "cup", "mug", "glass", "splash", "drizzle" -> unit
            else -> return null
        }
        return measures.find { it.id == id } ?: MeasureCatalog.anyUtensil(id, food, state)
    }

    /** What one food brings to another when no amount is given: butter for each slice of toast, milk for a bowl of cereal. */
    fun alongside(food: Food, state: FoodState, measures: List<Measure>, before: Food, beforeCounted: Counted): Counted? {
        val slices = beforeCounted.quantity.takeIf { beforeCounted.measure.words.any { it in buttered } }
        val perSlice = measures.firstOrNull { it.isPiece && "per slice" in it.label.lowercase() }
        if (slices != null && perSlice != null) return Counted(perSlice, slices)
        val isCereal = before.category == "AI"
        if (isCereal && food.isLiquid && "milk" in SearchText.words(food.name) && FoodForm.of(food, state) == FoodForm.Liquid) return Counted(measures.first(), CEREAL_MILK)
        return null
    }

    private const val CEREAL_MILK = 125.0
}
