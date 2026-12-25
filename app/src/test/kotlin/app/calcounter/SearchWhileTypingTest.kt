package app.calcounter

import app.calcounter.data.FoodRepository
import app.calcounter.data.Portion
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.SearchResults
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.remote.OpenFoodFacts
import app.calcounter.domain.MostEaten
import app.calcounter.domain.StateKind
import java.io.File
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SearchWhileTypingTest {
    private val database = DiaryDatabase.create(RuntimeEnvironment.getApplication(), fileOrNullForMemory = null)
    private val foods = FoodRepository(database, FoodCatalog { File("src/main/assets/foods.db") }, OpenFoodFacts(OkHttpClient()), SavedMealRepository(database.savedMeals()))

    @AfterTest
    fun close() = database.close()

    private fun search(typed: String): SearchResults = runBlocking { foods.search(typed) }

    private fun firstNames(typed: String, count: Int): List<String> = search(typed).foods.take(count).map { it.name }

    @Test
    fun `the food behind each name is what the whole name finds`() {
        val wrong = MostEaten.names.mapNotNull { name ->
            val typed = name.words.joinToString(" ")
            val first = search(typed).foods.first().key
            if (first == name.key) null else "$typed: ${name.key}, but $first is found"
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test
    fun `everything that is said with an amount is a food of its own`() {
        val unknown = MostEaten.byMeasure.flatMap { (measure, names) -> names.map { measure to it } }.filter { (_, name) -> runBlocking { foods.get(name.key) } == null }
        assertEquals("", unknown.joinToString("\n") { (measure, name) -> "$measure: ${name.key}" })
    }

    @Test
    fun `a few letters are enough for what most people eat`() {
        val expected = mapOf(
            "chi" to "Chicken breast, skinless", "chick" to "Chicken thighs, skinless", "por" to "Porridge oats", "pork" to "Pork belly", "bee" to "Beef mince, 12% fat",
            "sau" to "Sausage roll", "pea" to "Peanut butter", "cous" to "Couscous", "fish" to "Fish fingers", "roast" to "Roast chicken, meat only", "christmas" to "Christmas pudding",
            "hash" to "Hash browns", "chicken cu" to "Chicken curry", "sweet po" to "Sweet potato",
        )
        for ((typed, name) in expected) assertContains(firstNames(typed, 5), name, "\"$typed\"")
    }

    @Test
    fun `a food keeps its place although a longer name begins like it`() {
        assertEquals("Custard tart", firstNames("tart", 1).single())
        assertEquals("Macarons", firstNames("macarons", 1).single())
        assertEquals("White rice, basmati", firstNames("rice", 1).single())
    }

    @Test
    fun `a name that says how it's cooked chooses that right away`() {
        val found = search("roast pot")
        val potatoes = found.foods.first()
        assertEquals("Potatoes, white", potatoes.name)
        assertEquals("Roasted in oil", found.askedStates[potatoes.key]?.label)
    }

    @Test
    fun `what's eaten often here comes before what others eat`() = runBlocking {
        val korma = foods.search("chicken korma").foods.first()
        repeat(2) { database.diary().insert(Portion.initial(korma, StateKind.Uncooked).toEntry(LocalDate.of(2026, 12, 20 + it), 1)) }
        assertEquals(listOf("Chicken korma", "Chicken breast, skinless"), firstNames("chi", 2))
        assertEquals("Chicken breast, skinless", firstNames("chicken", 1).single())
    }
}
