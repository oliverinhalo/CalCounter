package app.calcounter.domain

data class Counted(val measure: Measure, val quantity: Double) {
    val grams: Double get() = measure.grams * quantity
}

object SaidMeasure {
    private val wordsForTheSame = mapOf(
        "tin" to setOf("tin", "can"), "pack" to setOf("pack", "bag", "packet", "sachet", "box", "carton"), "pot" to setOf("pot", "tub", "punnet"),
        "slice" to setOf("slice", "rasher"), "rasher" to setOf("rasher", "slice"), "stick" to setOf("stick", "bar"), "bar" to setOf("bar", "stick"),
        "bottle" to setOf("bottle"), "jar" to setOf("jar"), "carton" to setOf("carton", "pack"), "measure" to setOf("measure", "single", "shot"),
        "shot" to setOf("single", "measure", "espresso", "shot"), "portion" to setOf("portion", "serving"), "cup" to setOf("cup"), "mug" to setOf("mug", "cup"),
        "square" to setOf("square"), "chunk" to setOf("chunk", "piece", "matchbox"), "glass" to setOf("glass", "flute"),
    )

    private val buttered = setOf("slice", "roll", "bagel", "crumpet", "muffin", "scone", "teacake", "bun", "croissant", "pancake", "cracker", "oatcake", "crispbread")

    private val unitsForCookedFood = setOf("spoon", "ladle", "bowl", "portion", "tablespoon")

    fun meansCooked(unit: String?, food: Food): Boolean = unit in unitsForCookedFood && food.hasCookingChoice &&
        food.states.first { it.kind == StateKind.Uncooked }.let { FoodForm.of(food, it) } in setOf(FoodForm.DryGrain, FoodForm.DryPasta, FoodForm.Vegetables, FoodForm.Mince, FoodForm.Beans)

    private val slices = setOf("slice", "rasher")
    private val containers = setOf("tin", "pack", "pot", "bottle", "jar", "carton", "bar")
    private val servings = setOf("portion", "bowl", "scoop")

    private val helpingsBySize = mapOf("small" to 0.7, "large" to 1.5)
    private val fractions = Regex("^(half|quarter|small half) \\w", RegexOption.IGNORE_CASE)
    private val sizeWords = setOf("small", "medium", "large", "mini", "thin", "thick", "whole", "single", "double")

    fun helpingsIn(said: SaidAmount): Double = helpingsBySize[said.size] ?: 1.0

    /**
     * @param usualId the measure the user counted this food in last time.
     * @return null when nothing was said that fits a measure, so that the usual portion is the best answer.
     */
    fun find(food: Food, state: FoodState, said: SaidAmount, name: String, weightsFirst: List<Measure>, usualId: String? = null): Counted? {
        val serving = weightsFirst.find { it.id == Measure.SERVING }
        val pieces = weightsFirst.filter { it.isPiece }
        val number = said.number ?: 1.0
        val unit = said.unit
        if (unit == null && said.grams != null) return weightsFirst.weighing(said.grams)
        if (said.isEmpty) return null

        val nameWords = SearchText.words(name).map(FoodRanker::singular).toSet()
        fun List<Measure>.best() = maxByOrNull { score(it, said.size, nameWords, usualId, serving) }
        val piece = pieces.filter { unit == null || it.words.any { word -> word in wordsForTheSame.getOrDefault(unit, setOf(unit)) } }.best()
        if (piece != null && unit != null) return Counted(piece, number)
        if (said.grams != null) return weightsFirst.weighing(said.grams)
        if (unit != null) {
            utensil(unit, said.size, food, state, weightsFirst)?.let { return Counted(it, number) }
            val pack = weightsFirst.find { it.id == Measure.PACK }
            return when {
                unit in containers -> (pack ?: serving)?.let { Counted(it, number) } ?: roughly(unit, food)?.let { weightsFirst.weighing(number * it) }
                unit in servings -> serving?.let { Counted(it, number * helpingsIn(said)) }
                else -> {
                    val asEaten = MeasureCatalog.naturalPiece(food, weightsFirst)
                    val roughly = roughly(unit, food)
                    if (asEaten != null && (roughly == null || asEaten.grams in roughly / 3..roughly * 3 && asEaten.grams != MANUFACTURERS_DEFAULT)) Counted(asEaten, number)
                    else roughly?.let { weightsFirst.weighing(number * it) }
                }
            }
        }
        val whole = if (number < 1) pieces.filterNot { piece -> piece.words.any { it in slices } } else pieces
        val itself = (if (serving == null || serving in pieces) whole else listOf(serving) + whole).best()
            ?.let { best -> if (best == serving && !best.isPiece && !isBelievable(best.grams, number, state)) piece ?: best else best }
        val looksLikeGrams = number >= 10 && (number >= 50 || itself == null || number * itself.grams > 2_500)
        return when {
            looksLikeGrams -> weightsFirst.weighing(number)
            itself != null -> Counted(itself, number)
            else -> null
        }
    }

    /** For packs that say nothing about it. */
    private fun roughly(unit: String, food: Food): Double? = if (food.comesInOwnSizes) null else when (unit) {
        "slice" -> if ("pizza" in food.wordsOnThePack) 80.0 else 40.0
        "rasher" -> 25.0
        "square" -> 9.0
        "tin" -> if (food.isLiquid) 330.0 else 400.0
        "bottle" -> 500.0.takeIf { food.isLiquid }
        else -> null
    }

    private fun isBelievable(serving: Double, number: Double, state: FoodState) = serving != MANUFACTURERS_DEFAULT && number * serving * state.per100.kcal / 100 <= MOST_KCAL_AT_ONCE

    private val Measure.words: List<String> get() = SearchText.words(label).map(FoodRanker::singular)

    private fun score(piece: Measure, size: String?, nameWords: Set<String>, usualId: String?, serving: Measure?): Int {
        val words = piece.words
        val ownSize = words.firstOrNull { it in sizeWords } ?: "large".takeIf { "grab" in words }
        val hasSaidSize = size != null && (size in words || size == ownSize)
        val hasOtherSize = size != null && ownSize != null && ownSize != size
        val partsOfTheName = words.count { it in nameWords }
        val isFractionOfAWhole = fractions.containsMatchIn(piece.label)
        return listOf(
            if (hasSaidSize) 16 else 0,
            if (hasOtherSize) -8 else 0,
            if (partsOfTheName > 0) 2 + 2 * partsOfTheName else 0,
            if (piece.id == usualId) 3 else 0,
            when (ownSize) { "medium", "whole", "single" -> 2; null -> 1; else -> 0 },
            if (isFractionOfAWhole) -6 else 0,
            if (words == listOf("handful")) -1 else 0,
            // "2 Dolmio" are two servings of it, not two jars.
            if (serving != null && (piece.precision != MeasurePrecision.Exact || piece.grams > serving.grams)) -2 else 0,
        ).sum()
    }

    private fun isBowlOfPorridge(food: Food, state: FoodState) = state.kind == StateKind.Uncooked && FoodForm.of(food, state) == FoodForm.Flakes

    private fun utensil(unit: String, size: String?, food: Food, state: FoodState, measures: List<Measure>): Measure? {
        val id = when (unit) {
            "teaspoon" -> "tsp"
            "dessertspoon" -> "dsp"
            "tablespoon" -> if (size == "heaped" || size == "large") "tbsp-heaped" else "tbsp"
            "spoon" -> when (size) { "large", "heaped" -> "spoon-large"; "small" -> "tsp"; else -> "tbsp" }
            "bowl" -> when {
                size == null || size == "medium" -> return measures.find { it.id == Measure.SERVING }
                isBowlOfPorridge(food, state) -> return null
                else -> if (size == "large") "bowl-large" else "bowl-small"
            }
            "chunk", "piece" -> when (size) { "small", "mini" -> "chunk-small"; "large" -> "chunk-large"; else -> "chunk" }.takeIf { unit == "chunk" || measures.none { it.isPiece } } ?: return null
            "scoop" -> "scoop".takeIf { measures.any { it.id == "scoop" } } ?: return null
            "handful", "ladle", "cup", "mug", "glass", "splash", "drizzle" -> unit
            else -> return null
        }
        return measures.find { it.id == id } ?: MeasureCatalog.utensilOutsideTheUsualOnes(id, food, state)
    }

    /** Butter for each slice of toast, or milk for a bowl of cereal, when no amount is given. */
    fun alongside(food: Food, state: FoodState, measures: List<Measure>, before: Food, beforeCounted: Counted): Counted? {
        val slices = beforeCounted.quantity.takeIf { beforeCounted.measure.words.any { it in buttered } }
        val perSlice = measures.firstOrNull { it.isPiece && "per slice" in it.label.lowercase() }
        if (slices != null && perSlice != null) return Counted(perSlice, slices)
        val isCereal = before.category == "AI"
        if (isCereal && food.isLiquid && "milk" in SearchText.words(food.name) && FoodForm.of(food, state) == FoodForm.Liquid) return measures.weighing(CEREAL_MILK)
        return null
    }

    private const val CEREAL_MILK = 125.0
}
