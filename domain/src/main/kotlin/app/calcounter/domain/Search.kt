package app.calcounter.domain

import java.text.Normalizer

/** Text handling shared by the index query, the ranking and spelling correction. */
object SearchText {
    private val marks = Regex("\\p{Mn}+")
    private val separators = Regex("[^a-z0-9%]+")

    fun words(text: String): List<String> =
        Normalizer.normalize(text.lowercase().replace("'", "").replace("’", ""), Normalizer.Form.NFD)
            .replace(marks, "").replace("&", " and ").split(separators).filter { it.isNotEmpty() }

    /** Words that carry no meaning for matching, so "chicken with rice" isn't limited to names containing "with". */
    private val filler = setOf("a", "an", "the", "of", "with", "and", "in", "some", "my", "for")

    fun queryWords(query: String): List<String> {
        val all = words(query)
        return all.filterNot { it in filler }.ifEmpty { all }
    }
}

/** The fields ranking needs, independent of where a food is stored. */
data class SearchCandidate(
    val name: String,
    val brand: String?,
    /** 0..1: how likely anyone is to mean this food. Staples are 1. */
    val prior: Double,
    /** How many times the user has logged it. */
    val timesUsed: Int = 0,
)

object FoodRanker {
    /**
     * Scores a candidate; higher is better.
     *
     * An exact name always beats a partial one, regardless of popularity. That is deliberate: typing a product's full
     * name and not finding it at the top is the failure this app exists to avoid.
     */
    fun score(queryWords: List<String>, candidate: SearchCandidate): Double {
        if (queryWords.isEmpty()) return candidate.prior
        val name = SearchText.words(candidate.name)
        val brand = SearchText.words(candidate.brand.orEmpty())
        val all = name + brand

        var matched = 0.0
        for (word in queryWords) {
            matched += when {
                word in name -> 1.0
                word in brand -> 0.95
                all.any { singular(it) == singular(word) } -> 0.95
                name.any { it.startsWith(word) } -> 0.75
                all.any { it.startsWith(word) } -> 0.65
                else -> 0.0
            }
        }
        val coverage = matched / queryWords.size

        val query = queryWords.map(::singular).toSet()
        val nameSet = name.map(::singular).toSet()
        val fullSet = nameSet + brand.map(::singular)
        val exact = when {
            nameSet == query || fullSet == query -> 3.0
            else -> 0.0
        }
        // The share of the food's own name that was asked for: "Banana" beats "Banana wafer" for "banana".
        val significant = name.filterNot { it.length <= 1 }
        val focus = if (significant.isEmpty()) 0.0 else significant.count { singular(it) in query }.toDouble() / significant.size
        val startsRight = if (name.firstOrNull()?.startsWith(queryWords.first()) == true) 0.4 else 0.0
        val habit = 0.9 * (1 - 1.0 / (1 + candidate.timesUsed))
        return 4 * coverage + exact + 1.4 * focus + startsRight + 1.8 * candidate.prior + habit
    }

    internal fun singular(word: String): String = when {
        word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y"
        word.length > 4 && word.endsWith("oes") -> word.dropLast(2)
        word.length > 3 && word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
        else -> word
    }
}

/** Suggests the closest known word for a misspelt one. */
class SpellingCorrector(private val vocabulary: List<Pair<String, Int>>) {

    fun correct(word: String): String? {
        if (word.length < 4) return null
        val limit = if (word.length <= 5) 1 else 2
        var best: String? = null
        var bestScore = Double.MAX_VALUE
        for ((candidate, uses) in vocabulary) {
            if (kotlin.math.abs(candidate.length - word.length) > limit) continue
            val distance = distance(word, candidate, limit)
            if (distance > limit) continue
            // First letters are rarely wrong; common words are likelier targets.
            val score = distance + (if (candidate[0] != word[0]) 0.8 else 0.0) - 0.06 * kotlin.math.ln(uses.toDouble() + 1)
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
