package app.calcounter.domain

import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ln

object SearchText {
    private val marks = Regex("\\p{Mn}+")
    private val apostrophes = Regex("['‘’]")
    private val word = Regex("[a-z0-9]+%?")

    /** Written in every way on packs, and typed in every way too. tools/add_menus.py stores them just as they're read here. */
    private val shops = Regex("(?:\\bco[- ]?op(?:erative)?|\\b(?:m ?(?:&|and|n) ?s|marks ?(?:&|and) ?spencers?))\\b(?: food\\b)?")

    private val homeMade = Regex("\\bhome[- ]made\\b")

    /** Every letter that is typed compares the names of the same few hundred foods again. */
    private val wordsRead = ConcurrentHashMap<String, List<String>>()

    fun words(text: String): List<String> = wordsRead[text] ?: read(text).also {
        if (wordsRead.size >= MOST_TEXTS_KEPT) wordsRead.clear()
        wordsRead[text] = it
    }

    private fun read(text: String): List<String> =
        Normalizer.normalize(text.lowercase().replace(apostrophes, ""), Normalizer.Form.NFD)
            .replace(marks, "").replace(homeMade, HOMEMADE).replace(shops) { if (it.value.startsWith("co")) "coop" else "marks spencer" }
            .replace("&", " and ").let { plain -> word.findAll(plain).map { it.value }.toList() }

    /** Pret A Manger's food is found by "Pret". */
    private val wordsWithoutMeaning = setOf(
        "a", "an", "the", "of", "with", "and", "in", "some", "my", "for", "by", "manger", "leftover", "leftovers", "yesterdays",
    )
    private val initials = mapOf("bk" to listOf("burger", "king"))
    private const val MOST_TEXTS_KEPT = 4000

    /** Only the first word of what's typed can do without it. Some everyday foods end with it, such as "Banana bread, homemade". */
    private const val HOMEMADE = "homemade"

    fun queryWords(query: String): List<String> {
        val all = words(query).flatMap { initials[it] ?: listOf(it) }
        return all.filterNot { it in wordsWithoutMeaning }.dropWhile { it == HOMEMADE }.ifEmpty { all }
    }
}

/** @property isBehindFoodsOfThatName "tart" may become "tartare sauce", but it's also a food by itself. */
data class Expectation(val place: Int, val isBehindFoodsOfThatName: Boolean)

data class SearchCandidate(
    val name: String,
    val brand: String?,
    val likelihood: Double,
    val timesUsed: Int = 0,
    val placeInCommonNames: Int? = null,
    val expected: Expectation? = null,
) {
    val isEveryday: Boolean get() = likelihood >= 1.0
}

object FoodRanker {
    /**
     * An exact name beats a partial one however popular that is: typing a product's full name and not finding it on top is
     * what this app exists to avoid. An everyday food that covers the whole query, such as "milk", counts as exact too,
     * but a chicken salad sandwich is no "chicken salad".
     */
    fun score(queryWords: List<String>, candidate: SearchCandidate): Double {
        if (queryWords.isEmpty()) return candidate.likelihood
        val name = SearchText.words(candidate.name)
        val brand = SearchText.words(candidate.brand.orEmpty())
        val all = name + brand

        var matched = 0.0
        var isNamed = true
        for (word in queryWords) {
            matched += when {
                word in name -> 1.0
                word in brand -> 0.95
                all.any { Synonyms.canonical(it) == Synonyms.canonical(word) } || word == "milk" && all.any { it in milkOfPlants } -> 0.95
                else -> {
                    isNamed = false
                    when {
                        name.any { it.startsWith(word) } -> 0.75
                        all.any { it.startsWith(word) } -> 0.65
                        // Staples are also indexed under other names ("zucchini"), which aren't part of the candidate.
                        candidate.isEveryday -> 0.6
                        else -> 0.0
                    }
                }
            }
        }
        val coverage = matched / queryWords.size

        val query = queryWords.map(Synonyms::canonical).toSet()
        val nameSet = SearchText.queryWords(candidate.name).dropWhile { it !in queryWords && it.all(Char::isDigit) }.map(Synonyms::canonical).toSet()
        val fullSet = nameSet + brand.map(Synonyms::canonical)
        val mainName = SearchText.queryWords(candidate.name.substringBefore(',')).map(Synonyms::canonical).toSet()
        val exact = when {
            nameSet == query || fullSet == query || candidate.isEveryday && mainName == query -> 3.0
            candidate.isEveryday -> if (isNamed && !isOtherDish(queryWords, candidate.name)) 3.0 else 1.5
            else -> 0.0
        }
        val wantsBrand = if (brand.isNotEmpty() && query.containsAll(brand.map(Synonyms::canonical))) 1.0 else 0.0
        val kind = kindOf(candidate.name.substringBefore(" with ").substringBefore(" in "))
        val isKind = if (candidate.isEveryday && kind != null && query.any { kind.startsWith(it) }) 0.9 else 0.0
        val isOnlyNamedAfterIt = !candidate.isEveryday && exact == 0.0 && isOnlyNamedAfterIt(queryWords, candidate.name, kind)
        val significant = name.filterNot { it.length <= 1 }
        val shareOfNameAskedFor = if (significant.isEmpty()) 0.0 else significant.count { Synonyms.canonical(it) in query }.toDouble() / significant.size
        val startsRight = if (name.firstOrNull()?.startsWith(queryWords.first()) == true) 0.4 else 0.0
        val habit = 0.9 * (1 - 1.0 / (1 + candidate.timesUsed))
        val nameScore = candidate.placeInCommonNames?.let { ABOVE_ANY_NAME_SCORE - 0.3 * it } ?: (4 * coverage + exact + isKind + wantsBrand + 1.4 * shareOfNameAskedFor + startsRight)
        val score = nameScore + 1.8 * candidate.likelihood + habit - if (isOnlyNamedAfterIt) LESS_FOR_ANOTHER_DISH else 0.0
        val scoreIfExpected = candidate.expected?.run { (if (isBehindFoodsOfThatName) BELOW_FOODS_OF_THAT_NAME else BELOW_AN_EXACT_NAME) - LESS_PER_PLACE * place }
        return maxOf(score, scoreIfExpected ?: 0.0)
    }

    /** Dried mango and the packet of mix for a casserole are often sold under the name of the food itself. */
    fun usualEnergy(kcalOfProducts: List<Double>): ClosedFloatingPointRange<Double> {
        if (kcalOfProducts.size < FEWEST_TO_COMPARE) return 0.0..Double.MAX_VALUE
        val middle = kcalOfProducts.sorted()[kcalOfProducts.size / 2]
        return middle / 2 - SMALL_DIFFERENCE..middle * 2 + SMALL_DIFFERENCE
    }

    fun hasEveryWord(query: List<String>, name: String): Boolean {
        val words = SearchText.words(name).map(Synonyms::canonical)
        return query.all { word -> Synonyms.canonical(word).let { wanted -> words.any { it == wanted || wanted.length >= SHORTEST_TELLING_BEGINNING && it.startsWith(wanted) } } }
    }

    fun isThatKind(query: List<String>, name: String): Boolean {
        val kind = kindOf(name.substringBefore(" with ").substringBefore(" and ")) ?: return false
        return Synonyms.canonical(query.last()) == kind
    }

    /** Sausage rolls are no sausages. */
    fun isOtherDish(query: List<String>, name: String): Boolean {
        val kind = kindOf(name) ?: return false
        return CommonNames.isDish(kind) && query.none { Synonyms.canonical(it) == kind }
    }

    /** Mince pie whirls are no mince pies, and a sausage roll is no sausage. But a chocolate bar is chocolate, and whoever types "pepperoni passion" means the pizza. */
    private fun isOnlyNamedAfterIt(query: List<String>, name: String, kind: String?): Boolean {
        val wanted = Synonyms.canonical(query.last())
        if (CommonNames.isDish(wanted)) return kind != wanted
        if (wanted == "chocolate" && kind == "bar") return false
        return isOtherDish(query, name) && query.singleOrNull { CommonNames.likeliestKeys(listOf(it)).isNotEmpty() } == query.last()
    }

    /** "Semi-skimmed milk" is milk, and "milk chocolate, plain" is chocolate. */
    private fun kindOf(name: String): String? = SearchText.words(name.substringBefore(',').substringBefore(" (")).lastOrNull { !sizeOfPack.matches(it) }?.let(Synonyms::canonical)

    /** "Apple pies 6pk", "Sausages 8 pack 454g" */
    private val sizeOfPack = Regex("x?\\d+ ?(?:x|pk|packs?|g|kg|ml|cl|l)?|packs?|pk|multipack")

    private val endInIes = setOf("cookies", "brownies", "smoothies", "toasties", "veggies", "calories", "sarnies", "smarties")
    private val endInS = setOf("asparagus", "couscous", "hummus", "houmous", "molasses", "swiss", "haggis")

    /** Their packs may only say "drink". */
    private val milkOfPlants = setOf("soya", "soy", "oat", "oatly", "almond", "coconut", "hazelnut", "cashew", "rice")

    const val SHORTEST_TELLING_BEGINNING = 4

    private const val FEWEST_TO_COMPARE = 8
    private const val SMALL_DIFFERENCE = 20.0

    private const val ABOVE_ANY_NAME_SCORE = 13.0
    private const val BELOW_AN_EXACT_NAME = 10.7
    private const val BELOW_FOODS_OF_THAT_NAME = 9.2
    private const val LESS_PER_PLACE = 0.04

    private const val LESS_FOR_ANOTHER_DISH = 1.2

    private val irregular = mapOf("chillies" to "chilli", "chilies" to "chili", "loaves" to "loaf", "halves" to "half", "leaves" to "leaf", "quiches" to "quiche", "brioches" to "brioche", "mousses" to "mousse")
    private const val VOWELS = "aeiou"
    private val hissing = listOf("shes", "ches", "sses", "xes")

    private val irregularPlurals = irregular.entries.associate { (many, one) -> one to many }

    /** The plural of a word that a search for its singular wouldn't find: "cherry" is no beginning of "cherries". */
    internal fun pluralSpeltDifferently(singular: String): String? = when {
        singular.length >= SHORTEST_TELLING_BEGINNING && singular.endsWith("y") && singular[singular.lastIndex - 1] !in VOWELS -> singular.dropLast(1) + "ies"
        else -> irregularPlurals[singular]?.takeIf { !it.startsWith(singular) }
    }

    internal fun singular(word: String): String = irregular[word] ?: when {
        word in endInS -> word
        word in endInIes -> word.dropLast(1)
        word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y"
        word.length > 4 && (word.endsWith("oes") || hissing.any(word::endsWith)) -> word.dropLast(2)
        word.length > 3 && word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
        else -> word
    }
}

/** @param trusted words that are spelt right however rare they are, such as brands. */
class SpellingCorrector(private val vocabulary: List<Pair<String, Int>>, private val trusted: Set<String> = emptySet()) {
    private val uses by lazy { vocabulary.toMap() }

    /** Product databases contain misspellings too, and those are rare words close to a very common one. */
    fun correctRare(word: String): String? {
        val known = uses[word] ?: return null
        if (known > RARE || word.length < 5 || word in genuine || word in trusted && word !in misspeltBrands) return null
        return closest(word, limit = if (word.length < 8) 1 else 2, minUses = known * COMMONER) { it[0] == word[0] && Synonyms.canonical(it) != Synonyms.canonical(word) }
    }

    private companion object {
        const val RARE = 60
        const val COMMONER = 25
        const val SHORTEST_PART = 2

        /** Rare in the names of products, but close to a common word. */
        val genuine = (
            "steam crema icelandic smoke tarte baton juiced sheet break canes stripes peppery ireland frites seedy powdered minty tizer spark plate string stacks tortelli " +
                "toasty riced potted nettle daisy crepe crepes baron soothers smores fudgy cinder browne besan smacks popper pastie pasties plait horse heath glass garlicky fudged brookies " +
                "beacon caramilk truffled crackles counters"
            ).split(' ').toSet()

        /** On enough products to pass for brands. */
        val misspeltBrands = "protien proteine morrissons morissons morisons teaco tesck sainburys lindtt quinola slicey delixe properoni".split(' ').toSet()
    }

    /** "Tictac" as "tic tac", likeliest first. */
    fun splitInTwo(word: String): List<List<String>> =
        (SHORTEST_PART..word.length - SHORTEST_PART).map { listOf(word.take(it), word.drop(it)) }.sortedByDescending { parts -> parts.minOf { uses[it] ?: 0 } }

    fun correct(word: String): String? = if (word.length < 4) null else closest(word, limit = if (word.length <= 6) 1 else 2)

    private fun closest(word: String, limit: Int, minUses: Int = 0, isCandidate: (String) -> Boolean = { true }): String? {
        var best: String? = null
        var bestScore = Double.MAX_VALUE
        for ((candidate, uses) in vocabulary) {
            if (uses < minUses || abs(candidate.length - word.length) > limit || !isCandidate(candidate)) continue
            val distance = distance(word, candidate, limit)
            if (distance > limit) continue
            val otherFirstLetter = if (candidate[0] != word[0]) 0.8 else 0.0
            val commonness = 0.06 * ln(uses.toDouble() + 1)
            val score = distance + otherFirstLetter - commonness
            if (score < bestScore) {
                bestScore = score
                best = candidate
            }
        }
        return best
    }

    /** Damerau-Levenshtein (adjacent swaps count once), abandoned as soon as it exceeds [limit]. */
    internal fun distance(a: String, b: String, limit: Int): Int {
        var beforePrevious = IntArray(b.length + 1)
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            var rowBest = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var value = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    value = minOf(value, beforePrevious[j - 2] + 1)
                }
                current[j] = value
                rowBest = minOf(rowBest, value)
            }
            if (rowBest > limit) return limit + 1
            val recycled = beforePrevious
            beforePrevious = previous
            previous = current
            current = recycled
        }
        return previous[b.length]
    }
}
