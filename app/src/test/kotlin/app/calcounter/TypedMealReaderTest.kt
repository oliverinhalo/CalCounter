package app.calcounter

import app.calcounter.data.FoodPredictor
import app.calcounter.data.FoodRepository
import app.calcounter.data.MealReader
import app.calcounter.data.Portion
import app.calcounter.data.ReadItem
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.TypedMealReader
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.remote.OpenFoodFacts
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.HalfTyped
import app.calcounter.domain.SaidAmount
import app.calcounter.domain.StateKind
import java.io.File
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class TypedMealReaderTest {
    private val context = RuntimeEnvironment.getApplication()
    private val database = DiaryDatabase.create(context, fileOrNullForMemory = null)
    private val foods = FoodRepository(database, FoodCatalog { File("src/main/assets/foods.db") }, OpenFoodFacts(OkHttpClient()), SavedMealRepository(database.savedMeals()))
    private val settings = SettingsStore(context)
    private val reader = TypedMealReader(MealReader(foods, settings), foods, FoodPredictor(database, foods, settings))

    @AfterTest
    fun close() = database.close()

    private fun read(typed: String): String =
        runBlocking { reader.read(typed) }.joinToString(" + ") { item -> if (item is ReadItem.Found) item.portion.food.name.substringBefore(',') else "? ${item.said.name}" }

    private fun checkEveryLetter(from: String, until: String, expected: String) {
        val wrong = (from.length..until.length).map(until::take).filterNot { it.endsWith(' ') }.map { it to read(it) }.filter { (_, found) -> found != expected }
        assertEquals("", wrong.joinToString("\n") { (typed, found) -> "$typed: $found" })
    }

    @Test
    fun `the food before stays while the next words are being typed`() {
        checkEveryLetter("porridge", "porridge with", "Porridge oats")
        checkEveryLetter("steak", "steak in the oven with", "Sirloin steak")
        checkEveryLetter("salmon", "salmon in the air fryer and", "Salmon fillet")
        checkEveryLetter("2 fried egg", "2 fried eggs in olive oil on", "Egg")
        checkEveryLetter("chicken breast", "chicken breast and 200g", "Chicken breast")
        checkEveryLetter("30g oats", "30g oats with 200 ml", "Porridge oats")
        checkEveryLetter("eggs", "eggs, 2", "Egg")
        checkEveryLetter("eggs, 2 sl", "eggs, 2 slices of", "Egg")
    }

    @Test
    fun `names that go on like that are still found`() {
        for ((typed, name) in mapOf("chicken w" to "Chicken wrap", "chicken wi" to "Chicken wings", "cheese o" to "Cheese on toast", "red w" to "Red wine", "white w" to "White wine")) {
            assertEquals(name, runBlocking { reader.search(reader.read(typed).single().said) }.foods.first().name.substringBefore(','), typed)
        }
    }

    @Test
    fun `the last word of a meal becomes what goes with the rest`() {
        val expected = mapOf(
            "steak and c" to "Sirloin steak + Oven chips", "crumpets with b" to "Crumpets + Butter", "sausage and m" to "Pork sausages + Mashed potato", "toast with j" to "White bread + Jam",
            "coffee and a c" to "Coffee with milk + Croissant", "curry and r" to "Chicken curry + White rice", "burger and f" to "Burger in a bun + Fries", "yogurt and h" to "Natural yogurt + Honey",
            "chicken and chi" to "Chicken breast + Oven chips", "fish fingers, chips and b" to "Fish fingers + Oven chips + Baked beans",
            "roast chicken, potatoes and c" to "Roast chicken + Potatoes + Carrots",
        )
        assertEquals(expected, expected.mapValues { (typed, _) -> read(typed) })
        assertEquals("Sirloin steak + Chicken breast", read("steak and chicken"), "what's there in full isn't changed")
        assertEquals("Poached", (runBlocking { reader.read("toast with p") }.last() as ReadItem.Found).portion.state.label)
    }

    @Test
    fun `what you have together goes before what most people have`() = runBlocking {
        suspend fun portion(key: String) = foods.get("cofid:$key")!!.let { Portion.initial(it, StateKind.Uncooked) }
        for (day in 1L..5) for (key in listOf("sirloin-steak-lean", "coleslaw")) database.diary().insert(portion(key).toEntry(LocalDate.now().minusDays(day), 3))

        assertEquals("Sirloin steak + Coleslaw", read("steak and c"))
    }

    @Test
    fun `a measure brings up what comes in it`() {
        val expected = mapOf("a bowl of c" to "Cornflakes", "a glass of o" to "Orange juice", "2 scoops of p" to "Protein powder", "a handful of a" to "Almonds", "2 e" to "Egg", "200g c" to "Chicken breast")
        assertEquals(expected, expected.mapValues { (typed, _) -> runBlocking { reader.search(reader.read(typed).single().said) }.foods.first().name.substringBefore(',') })
    }

    @Test
    fun `an amount alone lists what you had like that, then what most people have`() = runBlocking {
        val peas = foods.get("cofid:peas-frozen")!!
        val logged = Portion.initial(peas, StateKind.Uncooked).toEntry(LocalDate.now(), 3)
        fun names(amount: SaidAmount) = runBlocking { reader.search(amount, listOf(logged)) }.foods.take(2).map { it.name }
        assertEquals(listOf(peas.name, "Chicken breast, skinless"), names(SaidAmount(grams = 150.0)))
        assertEquals(listOf("Chicken breast, skinless", "Salmon fillet"), names(SaidAmount(grams = 240.0)), "too much to be peas or dry rice")
        assertEquals(listOf("Porridge oats", "Cheddar cheese"), names(SaidAmount(grams = 25.0)))
        assertEquals("Egg", names(SaidAmount(2.0)).first())
        assertEquals("Milk, semi-skimmed", names(SaidAmount(grams = 200.0, isPoured = true)).first())
    }

    @Test
    fun `no letter that is typed or taken back makes it fail`() {
        val random = Random(20_261_225)
        val parts = listOf("2", "200g", "a", "half", "glass", "of", "with", "and", "in", "the", "oven", "olive oil", "on", "steak", "chi", "egg", "milk", "ryż", "é", ",", "+", "80%", "(", "w/", "🍎")
        val typed = List(150) { List(random.nextInt(1, 6)) { parts.random(random) }.joinToString(" ") }.map { it.take(random.nextInt(1, it.length + 1)) }
        val failures = typed.mapNotNull { text ->
            runCatching { runBlocking { HalfTyped.amountAlone(text)?.let { reader.search(it, emptyList()) } ?: reader.read(text) } }.exceptionOrNull()?.let { "“$text”: $it" }
        }
        assertEquals("", failures.joinToString("\n"))
    }
}
