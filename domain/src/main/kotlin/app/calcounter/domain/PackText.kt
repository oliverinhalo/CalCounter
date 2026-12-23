package app.calcounter.domain

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln

/** Recognises brands in any spelling of capitals, accents and apostrophes. */
class Brands(names: Collection<String>) {
    private val byWords: Map<String, String> = names.filter { name -> name.count(Char::isLetter) >= SHORTEST_NAME }
        .associateBy { SearchText.words(it).joinToString(" ") }.minus(NO_BRANDS)
    private val mostWords: Int = byWords.keys.maxOfOrNull { words -> words.count { it == ' ' } + 1 } ?: 0

    operator fun contains(name: String): Boolean = SearchText.words(name).joinToString(" ") in byWords

    /** "Wholemeal bread" for "Jacksons wholemeal bread", or null if it doesn't begin with a brand. */
    fun withoutBrandInFront(text: String): String? {
        val words = SearchText.words(text)
        val length = (minOf(mostWords, words.size - 1) downTo 1).firstOrNull { words.take(it).joinToString(" ") in byWords } ?: return null
        return words.drop(length).joinToString(" ")
    }

    /** Prefers the longer name where one brand begins like another. */
    fun findIn(text: String): List<String> {
        val words = SearchText.words(text)
        val found = mutableListOf<String>()
        var from = 0
        while (from < words.size) {
            val length = (minOf(mostWords, words.size - from) downTo 1).firstOrNull { words.subList(from, from + it).joinToString(" ") in byWords }
            if (length != null) found += byWords.getValue(words.subList(from, from + length).joinToString(" "))
            from += length ?: 1
        }
        return found
    }

    private companion object {
        const val SHORTEST_NAME = 2

        /** Printed on packs or said of food far more often than meant as the brand of that name. */
        val NO_BRANDS = listOf(
            "alfredo|arabica|asia|authentic|bake at home|bakery|bell|best|big|bio|bistro|british|bull|butchers|buttermilk|cake|cheese|chef|chocolate|classic",
            "coastal|coco|collection|cook|cool|crisps|crown|crush|crystal|days|deli|dragon|drumstick|eastern|easy cook|epic|essential|everyday|exceptional",
            "extra special|fairtrade|farmhouse|finest|fit|free from|fresh|gastro|gold standard|golden|greens|health|heritage|high protein|higher welfare|hill|ice",
            "impact|island|jack|jumbo|just add|korean|lean|luxury|mighty|milk|mushroom|natural|new|nice|no 1|none|nourish|on the go|organic|original|other foods",
            "parmentier|pick|pip|plants|plus|press|protein|pure|rainbow|raw|ready|real|reformed|rocks|rose|royal|savers|select|shell|sides|signature|skyr|snap",
            "sponge|spoon|spring|sprouts|squares|sub roll|sun|supreme|takeaway|taste|taste of|tasty|tenderstem|the best|this|tiger|toss|vintage|whites|wonky|zero",
        ).flatMap { it.split('|') }.toSet()
    }
}

data class PrintedBrand(val name: String, val box: TextBox?)

/** What the phone could read on the packs in a photo. */
class PackText(private val lines: List<TextBox>) {
    private class Weight(val grams: Double, val box: TextBox)

    val largestFirst: List<String> get() = lines.sortedByDescending { it.height }.map { it.text.trim() }.filter { text -> text.count(Char::isLetterOrDigit) >= 3 }.distinct()

    val words: Set<String> by lazy { lines.flatMap { SearchText.words(it.text) }.toSet() }

    private val weights: List<Weight> by lazy {
        lines.filter { !NUTRITION.containsMatchIn(it.text) }.mapNotNull { line -> weightIn(line.text)?.let { Weight(it, line) } }
    }

    fun brands(known: Brands): List<PrintedBrand> = lines.sortedByDescending { it.height }.flatMap { line -> known.findIn(line.text).map { PrintedBrand(it, line) } }

    /**
     * With several packs in one photo, a weight belongs to the brand that it is closest to.
     *
     * @param isOnPackToo whether another name, such as "Dairy Milk" beside "Cadbury", is printed on the pack of [brand] as well.
     */
    fun weightBeside(brand: PrintedBrand, all: List<PrintedBrand>, isOnPackToo: (String) -> Boolean = { false }): Double? {
        val otherPacks = all.filter { it != brand && (it.name == brand.name || !isOnPackToo(it.name)) }
        if (brand.box == null || otherPacks.isEmpty()) return weights.map { it.grams }.distinct().singleOrNull()
        val names = all - otherPacks.toSet()
        return weights.filter { weight -> names.minOf { it.distanceTo(weight.box) } < otherPacks.minOf { it.distanceTo(weight.box) } }.minByOrNull { brand.distanceTo(it.box) }?.grams
    }

    private fun PrintedBrand.distanceTo(other: TextBox): Double =
        if (box == null) Double.MAX_VALUE else hypot((box.centerX - other.centerX).toDouble(), (box.centerY - other.centerY).toDouble())

    companion object {
        private val NUTRITION = Regex("\\b(per|fat|saturates|sugars?|carbs?|carbohydrates?|protein|salt|fibre|energy|kcal|kj|serving|portion|contains|of which)\\b", RegexOption.IGNORE_CASE)

        /** The sign for "estimated" after a weight is read as an "e". */
        private val WEIGHT = Regex("(?<![\\d.,])(\\d{1,4}(?:[.,]\\d{1,2})?) ?(kg|g|ml|cl|l)e?(?![a-z])", RegexOption.IGNORE_CASE)
        private val gramsPerUnit = mapOf("kg" to 1000.0, "g" to 1.0, "ml" to 1.0, "cl" to 10.0, "l" to 1000.0)
        private val POSSIBLE = 7.0..5_000.0

        /** "6 x 25 g" is 25 g, because one of the six is what somebody has. */
        fun weightIn(text: String): Double? = WEIGHT.findAll(text).map { found ->
            found.groupValues[1].replace(',', '.').toDouble() * gramsPerUnit.getValue(found.groupValues[2].lowercase())
        }.filter { it in POSSIBLE }.minOrNull()
    }
}

fun Food.isCalled(words: Collection<String>): Boolean = SearchText.words("${brand.orEmpty()} $name").containsAll(words)

/** Finds the product that somebody named, once its pack has been seen. */
class ProductMatch(name: String, private val usual: Food?, brand: String, seenWords: Set<String>, private val gramsOnPackOf: (Food) -> Double?) {
    private val brandWords = SearchText.words(brand).toSet()
    private val nameWords = SearchText.queryWords(name)
    private val picture = FoodPicture.of(name, usual?.category ?: "X")
    private val seen = seenWords.mapTo(HashSet(), Synonyms::canonical)
    private val saysNothing = (brandWords + nameWords).mapTo(HashSet(), Synonyms::canonical) + COMMON_ON_PACKS

    /** Higher is better. Null for another brand, or another kind of food. */
    fun score(product: Food): Double? {
        if (!product.isCalled(brandWords)) return null
        if (!isSameKind(product)) return null

        val flavour = SearchText.words(product.name).map(Synonyms::canonical).filter { it !in saysNothing && !it.first().isDigit() }.toSet()
        val read = flavour.count { it in seen }
        val flavourScore = if (flavour.isEmpty()) PLAIN else FOR_WHOLE_FLAVOUR * read / flavour.size + FOR_EACH_WORD * minOf(read, 3)
        val grams = gramsOnPackOf(product)
        val sizeScore = if (grams != null && listOf(product.packGrams, product.servingGrams).any { it.isAbout(grams) }) SAME_SIZE else 0.0
        val isWhollyRead = flavour.isNotEmpty() && read == flavour.size
        return flavourScore + sizeScore - if (isWhollyRead || hasUsualEnergy(product)) 0.0 else ODD_ENERGY
    }

    /** Diet cola is no cola unless its pack says so. */
    private fun hasUsualEnergy(product: Food): Boolean {
        val kcal = usual?.takeIf { product.isWeightKnown }?.defaultState?.per100?.kcal ?: return true
        return product.defaultState.per100.kcal in kcal * 0.65..kcal * 1.35
    }

    /** Hot chocolate is no chocolate, and Walkers sausage roll crisps are no sausage roll. Nor is a cheese and onion bake, though both look like pies. */
    private fun isSameKind(product: Food): Boolean {
        if (picture == FoodPicture.Pie) return FoodRanker.hasEveryWord(nameWords, "${product.brand.orEmpty()} ${product.name}") && FoodPicture.of(product.name) == picture
        // "Smooth Milk" is chocolate, which only its category tells.
        val pictures = setOf(FoodPicture.of(product.name, product.category), FoodPicture.of("", product.category)) - FoodPicture.Plate
        return if (picture == FoodPicture.Plate || pictures.isEmpty()) FoodRanker.isThatKind(nameWords, product.name) else picture in pictures
    }

    private companion object {
        const val PLAIN = 1.5
        const val FOR_WHOLE_FLAVOUR = 2.5
        const val FOR_EACH_WORD = 0.4
        const val SAME_SIZE = 0.8
        const val ODD_ENERGY = 3.0
        val COMMON_ON_PACKS = setOf("flavour", "flavoured", "and", "with", "of", "the", "potato", "pack", "pk", "bag", "g", "ml", "uk", "british", "bar", "multipack")

        fun Double?.isAbout(grams: Double) = this != null && this in grams * 0.97..grams * 1.03
    }
}

/** Turns what a photo shows of a food's size into a measure of that food. */
object PhotoSize {
    private const val MOST_AT_ONCE_G = 150.0
    private const val MOST_AT_ONCE_ML = 600.0
    private const val MOST_PIECES = 4
    private const val NEAR_A_TYPICAL_SIZE = 0.2

    /** A bag for sharing says little about how much of it was had. */
    fun ofPack(food: Food, measures: List<Measure>, printedGrams: Double): Counted? {
        if (printedGrams > if (food.isLiquid) MOST_AT_ONCE_ML else MOST_AT_ONCE_G) return null
        return measures.firstOrNull { it.isOnPack && it.grams in printedGrams * 0.97..printedGrams * 1.03 }?.let { Counted(it, 1.0) }
            ?: measures.weighing(printedGrams)
    }

    /** Foods come in sizes, so an estimate near one of them means that one: a sausage roll of "about 95 g" is a large one. */
    fun nearest(measures: List<Measure>, grams: Double, likelyGrams: ClosedFloatingPointRange<Double>): Counted {
        val packs = measures.filter { it.isOnPack }.map { Counted(it, 1.0) }.filter { it.grams in likelyGrams }
        val pieces = measures.filter { it.precision == MeasurePrecision.Typical }.flatMap { piece -> (1..MOST_PIECES).map { Counted(piece, it.toDouble()) } }
            .filter { it.differenceFrom(grams) <= NEAR_A_TYPICAL_SIZE }
        return (packs + pieces).minByOrNull { it.differenceFrom(grams) + 0.43 * ln(it.quantity) }
            ?: measures.weighing(if (grams < 20) Math.round(grams).coerceAtLeast(1).toDouble() else Math.round(grams / 5) * 5.0)
    }

    /** A serving of 100 g mostly means that a database knows no serving. */
    private val Measure.isOnPack: Boolean get() = !isWeight && precision == MeasurePrecision.Exact && grams != 100.0

    private fun Counted.differenceFrom(estimate: Double): Double = abs(ln(grams / estimate))
}
