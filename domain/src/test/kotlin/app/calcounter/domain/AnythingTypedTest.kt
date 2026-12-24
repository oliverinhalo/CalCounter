package app.calcounter.domain

import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Most of these run on every keystroke, so half-finished and senseless text is the normal case. The rest read what a camera or a web page made of it. */
class AnythingTypedTest {
    private val random = Random(20_261_222)

    private val pieces = listOf(
        "a", "b", "s", "x", "g", "2", "0", "1/", "/", "1/2", "½", "1½", "99999999999999", "1/99999999999", "3.", ".5", "1,5", "%", "50%", " ", "  ", "\t", "\n", ",", ", ", ";", "-", "+", "×", "x2", "2x", "(", ")", "'", "’", "\"", "*", "&",
        "é", "ß", "İ", "ﬁ", "鶏", "🍎", "👩‍🍳", "\u00a0", "\u200b", "٣", "²", "chicken", "chicken ", "eggs", "2 eggs", "slices", "of", "of ", "a slice of", "and", " and ", "with", " with ", "half", "half a", "a half", "and a half", "one and a half",
        "200g", "200 g", "g ", "kg", "500kcal", "kcal", "calories", "large", "small", "tin of", "dessert", "serving spoon", "handful", "grilled", "fried in butter", "in", "in a pan", "without oil", "for breakfast", "i had", "then", "plus", "ham and cheese",
        "mac and cheese", "omelette", "3 egg omelette", "yesterday", "how many", "undo", "i weigh", "st", "lb", "walked", "minutes", "glass of water", "for lunch", "s's", "ies", "es", "ss", "-s", "'s",
        "|", "\n", "\t", "energy", "kJ", "1046kJ/250kcal", "per 100g", "per serving (30g)", "typical values", "fat", "of which saturates", "of which sugars", "salt", "<0.1g", "< 0.5 g", "0,5g", "trace", "%RI*",
    )

    private fun text() = buildString { repeat(random.nextInt(1, 7)) { append(pieces.random(random)); if (random.nextInt(3) == 0) append(' ') } }

    private fun page(said: String): WebPage {
        val fields = listOf("name", "brand", "recipeYield", "recipeIngredient", "calories", "servingSize", "proteinContent", "size", "description").associateWith { JsonPrimitive(said) }
        val recipe = JsonObject(fields + mapOf("@type" to JsonArray(listOf(JsonPrimitive("Recipe"), JsonPrimitive("Product"))), "nutrition" to JsonObject(fields)))
        return WebPage(said, said, listOf(said, recipe.toString()))
    }

    private fun printed(line: String, x: Float, y: Float) = SlantedLine(line, listOf(x to y, x + 200 to y + 3, x + 200 to y + 23, x to y + 20).map { SlantedLine.Corner(it.first, it.second) })

    private fun food(said: String) = Food(
        key = "off:1", name = said, brand = said, category = listOf("X", "SEA", "AN", "MA").random(random), states = listOf(FoodState(null, StateKind.AsEaten, Nutrients(random.nextInt(900).toDouble(), 1.0, 1.0, 1.0))),
        servingLabel = said, servingGrams = random.nextDouble(0.1, 500.0), packGrams = random.nextDouble(1.0, 2000.0),
    )

    private val everyKey = (' '..'~').map { it.toString() } + ('\u00a0'..'\u024f').map { it.toString() }
    private val everyPair = everyKey.take(95).flatMap { first -> everyKey.take(95).map { first + it } }

    @Test
    fun `nothing that can be typed or said makes the readers fail`() {
        val readers = mapOf<String, (String) -> Any?>(
            "meal" to { said -> MealText.read(CommonNames.inFull(said).text).flatMap { mention -> (0 until mention.partCount).map { mention.food(it) } + mention.food() } },
            "request" to { said -> SpokenRequest.of(SpokenMeal.read(said, LocalDate.of(2026, 12, 22))) },
            "sum" to Amounts::sum,
            "ingredient" to { said -> IngredientText.read(said) },
            "words" to { said -> SearchText.queryWords(said).let { words -> CommonNames.likeliestKeys(words) to words.map { Synonyms.of(it) to FoodRanker.singular(it) } } },
            "picture" to { said -> FoodKind.of(said) },
            "label from a page" to LabelParser::parseText,
            "label from a photo" to { said -> LabelParser.parseBoxes(said.split(' ').mapIndexed { i, word -> TextBox(word, i % 3 * 100f, i / 3 * 20f, i % 3 * 100f + 90, i / 3 * 20f + 15) }) },
            "shared link" to { said -> SharedLink.parse("https://www.ocado.com/products/$said", said)?.identity },
            "recipe" to RecipeTextParser::parse,
            "recipe on a photo" to { said -> PrintedRecipe.read(levelled(listOf("200g flour", "2 eggs", "100ml milk", said, "Serves $said").mapIndexed { i, line -> printed(line, i % 2 * 300f, i * 14f) })) },
            "pieces on a pack" to { said -> food(said).let { MeasureCatalog.forFood(it, it.defaultState).onEach { measure -> check(measure.grams > 0 && measure.grams.isFinite()) { measure } } } },
            "web page" to { said -> page(said).let { RecipePageParser.parse(it) to ProductPageParser.parse(it) } },
        )
        val typed = everyKey + everyPair + List(60_000) { text() }
        val failures = readers.flatMap { (name, read) ->
            typed.mapNotNull { said -> runCatching { read(said) }.exceptionOrNull()?.let { "$name of “$said”: $it at ${it.stackTrace.first { line -> "calcounter" in line.className }}" } }
        }
        assertEquals(emptyList(), failures.distinctBy { it.substringAfterLast("”: ") }.sortedBy { it.length })
    }
}
