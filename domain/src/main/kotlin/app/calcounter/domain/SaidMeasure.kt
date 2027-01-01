package app.calcounter.domain

data class Counted(val measure: Measure, val quantity: Double) {
    val grams: Double get() = measure.grams * quantity
}

object SaidMeasure {
    private val wordsForTheSame = mapOf(
        "tin" to setOf("tin", "can"), "pack" to setOf("pack", "bag", "packet", "sachet", "box", "carton", "tube", "block", "punnet", "pouch"), "pot" to setOf("pot", "tub", "punnet"),
        "slice" to setOf("slice", "rasher"), "rasher" to setOf("rasher", "slice"), "stick" to setOf("stick", "bar"), "bar" to setOf("bar", "stick"),
        "bottle" to setOf("bottle"), "jar" to setOf("jar"), "carton" to setOf("carton", "pack"), "measure" to setOf("measure", "single", "shot"),
        "shot" to setOf("single", "measure", "espresso", "shot"), "portion" to setOf("portion", "serving"), "cup" to setOf("cup"), "mug" to setOf("mug", "cup"),
        "square" to setOf("square"), "chunk" to setOf("chunk", "piece", "matchbox"), "glass" to setOf("glass", "flute"), "sprinkle" to setOf("pinch"),
        "head" to setOf("head", "bulb", "whole"), "bulb" to setOf("bulb", "head"), "block" to setOf("block", "pack"),
    )

    private val buttered = setOf("slice", "roll", "bagel", "crumpet", "muffin", "scone", "teacake", "bun", "croissant", "pancake")
    private val butteredThinly = setOf("cracker", "oatcake", "crispbread")

    private val unitsForCookedFood = setOf("spoon", "ladle", "bowl", "cup", "portion", "tablespoon")
    private val servedBySpoon = setOf(FoodForm.DryGrain, FoodForm.DryPasta, FoodForm.Vegetables, FoodForm.Mince, FoodForm.Beans)
    private val carved = setOf(FoodKind.Chicken, FoodKind.Steak)

    /** Whatever is carved into slices or served with a spoon was cooked before. */
    fun stateWhenServed(unit: String?, food: Food): FoodState? {
        if (!food.hasCookingChoice) return null
        val cooked = food.states.filter { it.kind == StateKind.Cooked }
        return when (unit) {
            "slice" -> (cooked.firstOrNull { "roast" in it.label.orEmpty().lowercase() } ?: cooked.first()).takeIf { FoodKind.of(food.name, food.category) in carved }
            in soldIn -> food.states.firstOrNull { it.kind == StateKind.Uncooked }?.takeIf { WholePacks.grams(food) != null || WholePacks.pieces(food) != null }
            in unitsForCookedFood -> cooked.first().takeIf { FoodForm.of(food, food.states.first { it.kind == StateKind.Uncooked }) in servedBySpoon }
            else -> null
        }
    }

    private val slices = setOf("slice", "rasher")
    private val containers = setOf("tin", "pack", "pot", "bottle", "jar", "carton", "bar")
    private val servings = setOf("portion", "bowl", "scoop")
    private val soldIn = containers + setOf("loaf", "block")

    private val helpingsBySize = mapOf("small" to 0.7, "large" to 1.5, EXTRA_LARGE to 1.8)
    private val fractions = Regex("^(half|quarter|small half) \\w", RegexOption.IGNORE_CASE)
    /** A finger of a Kit Kat isn't "Four fingers". */
    private val startsWithNumber = Regex("^(two|three|four) ", RegexOption.IGNORE_CASE)
    private val severalPieces = Regex("^portion of \\d", RegexOption.IGNORE_CASE)
    private val sizeWords = setOf("small", "medium", "large", "mini", "thin", "thick", "whole", "single", "double", SHARING)

    fun helpingsIn(said: SaidAmount): Double = (if (said.isFew) A_FEW else said.number ?: 1.0) * (helpingsBySize[said.size] ?: 1.0)

    /**
     * @param usualId the measure the user counted this food in last time.
     * @return null when nothing was said that fits a measure, so that the usual portion is the best answer.
     */
    fun find(food: Food, state: FoodState, saidInWords: SaidAmount, name: String, weightsFirst: List<Measure>, usualId: String? = null): Counted? {
        val isSpirit = food.isLiquid && state.per100.kcal > WEAKEST_SPIRIT && FoodKind.of(food.name, food.category) == FoodKind.Spirits
        val said = if (isSpirit && weightsFirst.none { it.isPiece && "glass" in it.words }) saidInWords.asPouredAtABar() else saidInWords
        val serving = weightsFirst.find { it.id == Measure.SERVING }
        val number = said.number ?: 1.0
        val unit = said.unit
        val isCounted = said.number != null && unit == null
        val pieces = weightsFirst.filter { it.isPiece && !(isCounted && severalPieces.containsMatchIn(it.label)) }
        if (unit == null && said.grams != null) return weightsFirst.weighing(said.grams)
        if (said.isEmpty) return null

        val nameWords = SearchText.words(name).map(FoodRanker::singular).toSet()
        val size = sizeAmong(pieces, said.size)
        fun List<Measure>.best() = maxByOrNull { score(it, size, nameWords, usualId, serving, UsualHelping.labelOfOne(food)) }
        val piece = pieces.filter { unit == null || !startsWithNumber.containsMatchIn(it.label) && it.words.any { word -> word in wordsForTheSame.getOrDefault(unit, setOf(unit)) } }.best()
        if (size == SHARING && piece?.ownSize != SHARING) {
            return weightsFirst.find { it.id == Measure.PACK && it.grams >= SMALLEST_SHARING_BAG }?.let { Counted(it, number) } ?: weightsFirst.weighing(number * SHARING_BAG)
        }
        if (said.grams == null) {
            wholePack(food, state, unit, size, piece)?.let { return weightsFirst.weighing(number * it) }
            WholePacks.pieces(food)?.takeIf { unit in soldIn && piece == null }?.let { count -> pieces.best()?.let { return Counted(it, number * count) } }
            if (size == "whole" || unit == null && number < 1) WholePacks.gramsOfAllOfIt(food)?.let { return weightsFirst.weighing(number * it) }
        }
        if (piece != null && unit != null) return if (unit in setOf("half", "quarter")) Counted(piece, number) else weightsFirst.countingWholes(piece, number * said.copy(size = size).timesOf(piece))
        if (said.grams != null) return weightsFirst.weighing(said.grams)
        if (unit != null) {
            utensil(unit, size, food, state, weightsFirst)?.let { return Counted(it, number) }
            val pack = weightsFirst.find { it.id == Measure.PACK }
            val isTubOfIceCream = unit == "pot" && FoodKind.of(food.name, food.category) == FoodKind.IceCream
            return when {
                isTubOfIceCream -> pack?.let { Counted(it, number) } ?: weightsFirst.weighing(number * TUB_OF_ICE_CREAM)
                unit in containers && food.isLiquid && pack?.let { it.grams in sizesOfDrinks.getOrDefault(unit, ANY_SIZE) } != true -> roughly(unit, food)?.let { weightsFirst.weighing(number * it) } ?: pack?.let { Counted(it, number) }
                unit in containers -> (pack ?: serving)?.let { Counted(it, number) } ?: roughly(unit, food)?.let { weightsFirst.weighing(number * it) }
                unit in servings -> serving?.let { Counted(it, helpingsIn(said)) }
                else -> {
                    val asEaten = MeasureCatalog.naturalPiece(food, weightsFirst)
                    val roughly = roughly(unit, food)
                    if (asEaten != null && (roughly == null || asEaten.grams in roughly / 3..roughly * 3 && asEaten.grams != MANUFACTURERS_DEFAULT)) Counted(asEaten, number)
                    else roughly?.let { weightsFirst.weighing(number * it) }
                }
            }
        }
        val isPartOfAPizza = number < 1 && FoodKind.of(food.name, food.category) == FoodKind.Pizza
        if (isPartOfAPizza && pieces.isEmpty()) weightsFirst.find { it.id == Measure.PACK }?.let { return Counted(it, number) }
        val whole = if (number < 1) pieces.filterNot { piece -> piece.words.any { it in slices } } else pieces
        val itself = (if (serving == null || serving in pieces) whole else listOf(serving) + whole).best()
            ?.let { best -> if (best == serving && !best.isPiece && !isBelievable(best.grams, number, state)) piece ?: best else best }
        val looksLikeGrams = number >= 10 && (number >= 50 || itself == null || number * itself.grams > 2_500)
        return if (looksLikeGrams) weightsFirst.weighing(number) else itself?.let { counting(it, food, state, said, SearchText.words(name), weightsFirst) }
    }

    /** A large slice of bread is a thick one, if there is no other. */
    private fun sizeAmong(pieces: List<Measure>, said: String?): String? {
        fun isSold(size: String) = pieces.any { it.ownSize == size }
        val size = if (said == EXTRA_LARGE && !isSold(EXTRA_LARGE)) "large" else said
        return when {
            size == "large" && !isSold("large") && isSold("thick") -> "thick"
            size == "small" && !isSold("small") && isSold("thin") -> "thin"
            else -> size
        }
    }

    /** @return null for "large chips", "a milk" and "a few fries", which are more or less than the usual helping. */
    private fun counting(piece: Measure, food: Food, state: FoodState, said: SaidAmount, nameWords: List<String>, measures: List<Measure>): Counted? {
        val isMiniOfUsual = said.size == "mini" && piece.isPiece && piece.ownSize == null && piece.words.none { it in slices } && "mini" !in food.wordsOnThePack
        val one = if (isMiniOfUsual) piece.copy(grams = piece.grams * KnownPieces.MINI) else piece
        val usual by lazy { UsualHelping.of(food, state, measures, nameWords.joinToString(" ")) }
        val several = UsualHelping.severalOf(one, nameWords)
        val isCounted = said.number != null && said.number != 1.0
        val hasItsOwnSize = said.size != null && (said.size == piece.ownSize || said.size !in helpingsBySize)
        val isHelping = when {
            said.isFew -> !food.isLiquid && !piece.isOneByItself
            isCounted || hasItsOwnSize -> false
            several != null -> usual.grams / one.grams >= MANY_IN_A_HELPING
            said.number != null && usual.measure == piece -> false
            (said.number != null || said.size == "small") && UsualHelping.isNamed(piece, food, nameWords) -> false
            else -> if (said.size == "small") piece.grams > usual.grams else piece.grams < usual.grams
        }
        val count = when {
            isHelping -> return null
            said.isFew && !food.isLiquid -> Math.round(A_FEW_GRAMS / one.grams).toDouble().coerceIn(FEWEST_OF_A_FEW, MOST_OF_A_FEW)
            said.number == null && several != null -> maxOf(several.toDouble(), if (usual.measure == piece) usual.quantity else 0.0)
            else -> (said.number ?: 1.0) * said.timesOf(piece)
        }
        return when {
            isMiniOfUsual -> measures.weighing(one.grams * count)
            count < 1 -> measures.countingWholes(one, count)
            else -> Counted(one, count)
        }
    }

    /** "A large muffin" is more than the medium one, which is the only one it has, and "a small slice of cake" is less than the usual one. */
    private fun SaidAmount.timesOf(piece: Measure): Double {
        val isUsualSize = piece.ownSize == "medium" || piece.ownSize == null && piece.words.any { it in servings || it in slices }
        return if (isUsualSize) helpingsBySize[size] ?: 1.0 else 1.0
    }

    /** "A few chips" aren't a few helpings, and a few nuts are more than three. */
    private const val A_FEW = 0.5
    private const val A_FEW_GRAMS = 30.0
    private const val FEWEST_OF_A_FEW = 3.0
    private const val MOST_OF_A_FEW = 8.0

    /** "Large chips" are a large helping, but large eggs are eggs of that size. */
    private const val MANY_IN_A_HELPING = 5.0

    private val amounts = setOf("handful", "bag", "box", "punnet", "tin", "pack", "packet", "sachet", "bowl", "portion", "serving", "helping", "cinema", "tub")

    private val Measure.isOneByItself: Boolean get() = isPiece && !UsualHelping.isSeveral(this) && words.none { it in amounts }

    /** Nobody fills "a glass of whisky", and a large one is a double. */
    private fun SaidAmount.asPouredAtABar(): SaidAmount = when {
        unit == "glass" -> copy(unit = null, size = if (size == "small") "single" else "double")
        unit == null && size == "large" -> copy(size = "double")
        else -> this
    }

    private const val WEAKEST_SPIRIT = 150.0

    private fun wholePack(food: Food, state: FoodState, unit: String?, size: String?, piece: Measure?): Double? {
        val isCookedInIt = unit == "pot" && FoodForm.of(food, state) == FoodForm.DryPasta
        return when {
            unit !in soldIn || isCookedInIt -> null
            piece == null -> WholePacks.grams(food)
            size == "large" && piece.ownSize == "small" -> WholePacks.gramsOfLargePot(food)
            else -> null
        }
    }

    private val Measure.shareOfWhole: Double? get() = when (label.lowercase().substringBefore(' ', missingDelimiterValue = "")) {
        "half" -> 0.5
        "quarter" -> 0.25
        else -> null
    }

    /** "Half a tub" is two of a "Quarter tub". */
    private fun List<Measure>.countingWholes(measure: Measure, number: Double): Counted? {
        val share = measure.shareOfWhole ?: return Counted(measure, number)
        return if (number == share) Counted(measure, 1.0) else weighing(measure.grams * number / share)
    }

    /** For packs that say nothing about it. */
    private fun roughly(unit: String, food: Food): Double? = if (food.comesInOwnSizes) null else when (unit) {
        "slice" -> if ("pizza" in food.wordsOnThePack) 80.0 else 40.0
        "rasher" -> 25.0
        "square" -> 9.0
        "loaf" -> 500.0
        "tin" -> if (!food.isLiquid) 400.0 else if (FoodKind.of(food.name, food.category) == FoodKind.Beer) 440.0 else 330.0
        "bottle" -> if (food.isLiquid) bottle(food) else null
        "stick" -> if (FoodKind.of(food.name, food.category) == FoodKind.Butter) AMERICAN_STICK_OF_BUTTER else null
        else -> null
    }

    private const val AMERICAN_STICK_OF_BUTTER = 113.0

    private fun bottle(food: Food): Double = when (FoodKind.of(food.name, food.category)) {
        FoodKind.Wine -> 750.0
        FoodKind.Spirits -> 700.0
        FoodKind.Beer -> if (soldInLargeBottles.containsMatchIn(food.name)) 500.0 else 330.0
        else -> 500.0
    }

    private val soldInLargeBottles = Regex("\\b(ale|bitter|ipa|stout|porter|cider)\\b", RegexOption.IGNORE_CASE)

    /** A pack of eight cans isn't what somebody means by "a can". */
    private val sizesOfDrinks = mapOf("tin" to 150.0..568.0, "bottle" to 180.0..1000.0)
    private val ANY_SIZE = 0.0..Double.MAX_VALUE

    private fun isBelievable(serving: Double, number: Double, state: FoodState) = serving != MANUFACTURERS_DEFAULT && number * serving * state.per100.kcal / 100 <= MOST_KCAL_AT_ONCE

    private val Measure.words: List<String> get() = SearchText.words(label).map(FoodRanker::singular)

    private val Measure.ownSize: String? get() = words.let { words ->
        when {
            "extra" in words && "large" in words -> EXTRA_LARGE
            "regular" in words -> "medium"
            else -> words.firstOrNull { it in sizeWords } ?: "large".takeIf { "grab" in words }
        }
    }

    private fun score(piece: Measure, size: String?, nameWords: Set<String>, usualId: String?, serving: Measure?, labelOfOne: String?): Int {
        val words = piece.words
        val ownSize = piece.ownSize
        val hasSaidSize = size != null && (size == ownSize || size in words && ownSize != EXTRA_LARGE)
        val hasOtherSize = size != null && ownSize != null && ownSize != size && !(ownSize == "whole" && size == "large")
        val partsOfTheName = words.count { it in nameWords }
        val isFractionOfAWhole = fractions.containsMatchIn(piece.label)
        return listOf(
            if (hasSaidSize) 16 else 0,
            if (hasOtherSize) -8 else 0,
            if (partsOfTheName > 0) 2 + 2 * partsOfTheName else 0,
            if (piece.id == usualId) 3 else 0,
            when (ownSize) { "medium", "whole", "single" -> 2; null -> 1; "large" -> if ("whole" in words) 1 else 0; else -> 0 },
            if (piece.label == labelOfOne) 2 else 0,
            if (isFractionOfAWhole) -6 else 0,
            if (words != listOf("handful")) 0 else if (size == null) -1 else -12,
            // "2 Dolmio" are two servings of it, not two jars.
            if (serving != null && (piece.precision != MeasurePrecision.Exact || piece.grams > serving.grams)) -2 else 0,
        ).sum()
    }

    private fun isBowlOfPorridge(food: Food, state: FoodState) = state.kind == StateKind.Uncooked && FoodForm.of(food, state) == FoodForm.Flakes

    private fun utensil(unit: String, size: String?, food: Food, state: FoodState, measures: List<Measure>): Measure? {
        val id = when (unit) {
            "teaspoon" -> if (size == "heaped" || size == "large") "tsp-heaped" else "tsp"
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
            "sprinkle" -> when (FoodForm.of(food, state)) { FoodForm.Sugar -> "tsp"; FoodForm.Cheese -> "tbsp-heaped"; else -> "tbsp" }
            "handful", "ladle", "cup", "mug", "glass", "splash", "drizzle" -> unit
            else -> return null
        }
        return measures.find { it.id == id } ?: MeasureCatalog.utensilOutsideTheUsualOnes(id, food, state)
    }

    /** Butter for each slice of toast, or milk for a bowl of cereal, when no amount is given. */
    fun alongside(food: Food, state: FoodState, measures: List<Measure>, before: Food, beforeCounted: Counted): Counted? {
        val slices = when {
            beforeCounted.measure.words.any { it in buttered } -> beforeCounted.quantity
            beforeCounted.measure.words.any { it in butteredThinly } -> beforeCounted.quantity / CRACKERS_LIKE_A_SLICE
            else -> null
        }
        val perSlice = measures.firstOrNull { it.isPiece && "per slice" in it.label.lowercase() }
        if (slices != null && perSlice != null) return Counted(perSlice, slices)
        val isCereal = before.category == "AI"
        if (isCereal && food.isLiquid && "milk" in SearchText.words(food.name) && FoodForm.of(food, state) == FoodForm.Liquid) return measures.weighing(CEREAL_MILK)
        return null
    }

    private const val CRACKERS_LIKE_A_SLICE = 2
    private const val CEREAL_MILK = 125.0
    private const val SMALLEST_SHARING_BAG = 80.0
    private const val SHARING_BAG = 150.0
    private const val TUB_OF_ICE_CREAM = 400.0
}
