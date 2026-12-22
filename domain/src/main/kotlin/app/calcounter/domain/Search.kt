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
    /** 0..1: how likely anyone is to mean this food. Everyday staples and the user's own foods are 1. */
    val prior: Double,
    /** How many times the user has logged it. */
    val timesUsed: Int = 0,
    /** Its place among the foods that the search is everyday language for, see [CommonNames]. */
    val commonPlace: Int? = null,
) {
    val isEveryday: Boolean get() = prior >= 1.0
}

object FoodRanker {
    /**
     * Scores a candidate; higher is better.
     *
     * An exact name always beats a partial one, regardless of popularity. That is deliberate: typing a product's full
     * name and not finding it at the top is the failure this app exists to avoid. A plain word such as "milk" asks for
     * the food itself, so an everyday staple that covers the whole query counts as exact too; adding a brand rules the
     * staples out.
     */
    fun score(queryWords: List<String>, candidate: SearchCandidate): Double {
        if (queryWords.isEmpty()) return candidate.prior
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
        // The last word before a comma says what a food is: "semi-skimmed milk" is milk, "milk chocolate" isn't.
        val kind = SearchText.words(candidate.name.substringBefore(',').substringBefore(" with ")).lastOrNull()?.let(Synonyms::canonical)
        val isKind = if (candidate.isEveryday && kind != null && query.any { kind.startsWith(it) }) 0.9 else 0.0
        // The share of the food's own name that was asked for: "Banana" beats "Banana wafer" for "banana".
        val significant = name.filterNot { it.length <= 1 }
        val focus = if (significant.isEmpty()) 0.0 else significant.count { Synonyms.canonical(it) in query }.toDouble() / significant.size
        val startsRight = if (name.firstOrNull()?.startsWith(queryWords.first()) == true) 0.4 else 0.0
        val habit = 0.9 * (1 - 1.0 / (1 + candidate.timesUsed))
        // What everyone means by a plain word comes before foods that merely contain it, in the order of [CommonNames].
        val names = candidate.commonPlace?.let { COMMON - 0.3 * it } ?: (4 * coverage + exact + isKind + wantsBrand + 1.4 * focus + startsRight)
        return names + 1.8 * candidate.prior + habit
    }

    /** Whether a food's name has every word in [query]. */
    fun covers(query: List<String>, name: String): Boolean {
        val words = SearchText.words(name).map(Synonyms::canonical)
        return query.all { word -> Synonyms.canonical(word).let { wanted -> words.any { it == wanted || wanted.length >= TELLING_LENGTH && it.startsWith(wanted) } } }
    }

    /** Whether the last word of [query] is what the food is: a "bacon sandwich" is a sandwich, "egg noodles" aren't eggs. */
    fun isThatKind(query: List<String>, name: String): Boolean {
        val kind = SearchText.words(name.substringBefore(',').substringBefore(" with ").substringBefore(" and ")).lastOrNull() ?: return false
        return Synonyms.canonical(query.last()) == Synonyms.canonical(kind)
    }

    private val endInIes = setOf("cookies", "brownies", "smoothies", "toasties", "veggies", "calories", "sarnies")
    private val endInS = setOf("asparagus", "couscous", "hummus", "houmous", "molasses", "swiss", "haggis")

    /** Fewer letters begin too many words to say which one is meant. */
    const val TELLING_LENGTH = 4

    /** Above anything a name alone can score. */
    private const val COMMON = 13.0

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

/** Suggests the closest known word for a misspelt one. */
class SpellingCorrector(private val vocabulary: List<Pair<String, Int>>) {
    private val uses by lazy { vocabulary.toMap() }

    /** Product databases contain misspellings too. A rare word one slip away from a very common one is probably another. */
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
            if (uses < minUses || kotlin.math.abs(candidate.length - word.length) > limit) continue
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
