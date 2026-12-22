package app.calcounter.domain

import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/** These run on every keystroke, so half-finished and senseless text is the normal case. */
class AnythingTypedTest {
    private val random = Random(20_261_222)

    private val pieces = listOf(
        "a", "b", "s", "x", "g", "2", "0", "1/", "/", "1/2", "½", "1½", "99999999999999", "1/99999999999", "3.", ".5", "1,5", "%", "50%", " ", "  ", "\t", "\n", ",", ", ", ";", "-", "+", "×", "x2", "2x", "(", ")", "'", "’", "\"", "*", "&",
        "é", "ß", "İ", "ﬁ", "鶏", "🍎", "👩‍🍳", "\u00a0", "\u200b", "٣", "²", "chicken", "chicken ", "eggs", "2 eggs", "slices", "of", "of ", "a slice of", "and", " and ", "with", " with ", "half", "half a", "a half", "and a half", "one and a half",
        "200g", "200 g", "g ", "kg", "500kcal", "kcal", "calories", "large", "small", "tin of", "dessert", "serving spoon", "handful", "grilled", "fried in butter", "in", "in a pan", "without oil", "for breakfast", "i had", "then", "plus", "ham and cheese",
        "mac and cheese", "omelette", "3 egg omelette", "yesterday", "how many", "undo", "i weigh", "st", "lb", "walked", "minutes", "glass of water", "for lunch", "s's", "ies", "es", "ss", "-s", "'s",
    )

    private fun text() = buildString { repeat(random.nextInt(1, 7)) { append(pieces.random(random)); if (random.nextInt(3) == 0) append(' ') } }

    private val everyKey = (' '..'~').map { it.toString() } + ('\u00a0'..'\u024f').map { it.toString() }
    private val everyPair = everyKey.take(95).flatMap { first -> everyKey.take(95).map { first + it } }

    @Test
    fun `nothing that can be typed or said makes the readers fail`() {
        val readers = mapOf<String, (String) -> Any?>(
            "meal" to { said -> MealText.read(CommonNames.expandPairs(said)).flatMap { mention -> (0 until mention.partCount).map { mention.food(it) } + mention.food() } },
            "request" to { said -> SpokenRequest.of(SpokenMeal.read(said, LocalDate.of(2026, 12, 22))) },
            "sum" to Amounts::sum,
            "ingredient" to { said -> IngredientText.read(said) },
            "words" to { said -> SearchText.queryWords(said).let { words -> CommonNames.likeliestKeys(words) to words.map { Synonyms.of(it) to FoodRanker.singular(it) } } },
            "picture" to { said -> FoodPicture.of(said) },
        )
        val typed = everyKey + everyPair + List(60_000) { text() }
        val failures = readers.flatMap { (name, read) ->
            typed.mapNotNull { said -> runCatching { read(said) }.exceptionOrNull()?.let { "$name of “$said”: $it at ${it.stackTrace.first { line -> "calcounter" in line.className }}" } }
        }
        assertEquals(emptyList(), failures.distinctBy { it.substringAfterLast("”: ") }.sortedBy { it.length })
    }
}
