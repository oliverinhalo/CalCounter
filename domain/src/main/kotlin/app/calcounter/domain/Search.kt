package app.calcounter.domain

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.ln

object SearchText {
    private val marks = Regex("\\p{Mn}+")
    private val separators = Regex("[^a-z0-9%]+")

    fun words(text: String): List<String> =
        Normalizer.normalize(text.lowercase().replace("'", "").replace("’", ""), Normalizer.Form.NFD)
            .replace(marks, "").replace("&", " and ").split(separators).filter { it.isNotEmpty() }

    private val wordsWithoutMeaning = setOf("a", "an", "the", "of", "with", "and", "in", "some", "my", "for")

    fun queryWords(query: String): List<String> {
        val all = words(query)
        return all.filterNot { it in wordsWithoutMeaning }.ifEmpty { all }
    }
}

data class SearchCandidate(
    val name: String,
    val brand: String?,
    val likelihood: Double,
    val timesUsed: Int = 0,
    val placeInCommonNames: Int? = null,
) {
    val isEveryday: Boolean get() = likelihood >= 1.0
}

object FoodRanker {
    /**
     * An exact name beats a partial one however popular that is: typing a product's full name and not finding it on top is
     * what this app exists to avoid. An everyday food that covers the whole query, such as "milk", counts as exact too.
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
                all.any { Synonyms.canonical(it) == Synonyms.canonical(word) } -> 0.95
                name.any { it.startsWith(word) } -> 0.75
                all.any { it.startsWith(word) } -> 0.65
                // Staples are also indexed under other names ("zucchini"), which aren't part of the candidate.
                else -> {
                    isNamed = false
                    if (candidate.isEveryday) 0.6 else 0.0
                }
            }
        }
        val coverage = matched / queryWords.size

        val query = queryWords.map(Synonyms::canonical).toSet()
        val nameSet = name.map(Synonyms::canonical).toSet()
        val fullSet = nameSet + brand.map(Synonyms::canonical)
        val exact = when {
            nameSet == query || fullSet == query -> 3.0
            candidate.isEveryday -> if (isNamed) 3.0 else 1.5
            else -> 0.0
        }
        val wantsBrand = if (brand.isNotEmpty() && query.containsAll(brand.map(Synonyms::canonical))) 1.0 else 0.0
        val kind = kindOf(candidate.name.substringBefore(" with "))
        val isKind = if (candidate.isEveryday && kind != null && query.any { kind.startsWith(it) }) 0.9 else 0.0
        val significant = name.filterNot { it.length <= 1 }
        val shareOfNameAskedFor = if (significant.isEmpty()) 0.0 else significant.count { Synonyms.canonical(it) in query }.toDouble() / significant.size
        val startsRight = if (name.firstOrNull()?.startsWith(queryWords.first()) == true) 0.4 else 0.0
        val habit = 0.9 * (1 - 1.0 / (1 + candidate.timesUsed))
        val nameScore = candidate.placeInCommonNames?.let { ABOVE_ANY_NAME_SCORE - 0.3 * it } ?: (4 * coverage + exact + isKind + wantsBrand + 1.4 * shareOfNameAskedFor + startsRight)
        return nameScore + 1.8 * candidate.likelihood + habit
    }

    fun hasEveryWord(query: List<String>, name: String): Boolean {
        val words = SearchText.words(name).map(Synonyms::canonical)
        return query.all { word -> Synonyms.canonical(word).let { wanted -> words.any { it == wanted || wanted.length >= SHORTEST_TELLING_BEGINNING && it.startsWith(wanted) } } }
    }

    fun isThatKind(query: List<String>, name: String): Boolean {
        val kind = kindOf(name.substringBefore(" with ").substringBefore(" and ")) ?: return false
        return Synonyms.canonical(query.last()) == kind
    }

    /** "Semi-skimmed milk" is milk, and "milk chocolate, plain" is chocolate. */
    private fun kindOf(name: String): String? = SearchText.words(name.substringBefore(',')).lastOrNull()?.let(Synonyms::canonical)

    private val endInIes = setOf("cookies", "brownies", "smoothies", "toasties", "veggies", "calories", "sarnies")
    private val endInS = setOf("asparagus", "couscous", "hummus", "houmous", "molasses", "swiss", "haggis")

    const val SHORTEST_TELLING_BEGINNING = 4

    private const val ABOVE_ANY_NAME_SCORE = 13.0

    private val irregular = mapOf("chillies" to "chilli", "chilies" to "chili", "loaves" to "loaf", "halves" to "half", "leaves" to "leaf")

    internal fun singular(word: String): String = irregular[word] ?: when {
        word in endInS -> word
        word in endInIes -> word.dropLast(1)
        word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y"
        word.length > 4 && word.endsWith("oes") -> word.dropLast(2)
        word.length > 3 && word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
        else -> word
    }
}

class SpellingCorrector(private val vocabulary: List<Pair<String, Int>>) {
    private val uses by lazy { vocabulary.toMap() }

    /** Product databases contain misspellings too, and those are rare words close to a very common one. */
    fun correctRare(word: String): String? {
        val known = uses[word] ?: return null
        if (known > RARE) return null
        return closest(word, minUses = known * COMMONER)
    }

    private companion object {
        const val RARE = 60
        const val COMMONER = 25
    }

    fun correct(word: String): String? = closest(word, minUses = 0)

    private fun closest(word: String, minUses: Int): String? {
        if (word.length < 4) return null
        val limit = if (word.length <= 6) 1 else 2
        var best: String? = null
        var bestScore = Double.MAX_VALUE
        for ((candidate, uses) in vocabulary) {
            if (uses < minUses || abs(candidate.length - word.length) > limit) continue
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
