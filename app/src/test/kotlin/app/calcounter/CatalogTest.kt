package app.calcounter

import app.calcounter.data.DiaryRepository
import app.calcounter.data.FoodRepository
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.remote.OpenFoodFacts
import app.calcounter.domain.CookingGuide
import app.calcounter.domain.CookingMethod
import app.calcounter.domain.FoodGroup
import app.calcounter.domain.StateKind
import app.calcounter.domain.TypicalServings
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Runs searches people actually type against the database that ships in the app. */
@RunWith(RobolectricTestRunner::class)
class CatalogTest {
    private val database = DiaryDatabase.create(RuntimeEnvironment.getApplication(), name = null)
    private val foods = FoodRepository(
        database, FoodCatalog { File("src/main/assets/foods.db") }, OpenFoodFacts(OkHttpClient()), SavedMealRepository(database.savedMeals()),
    )

    @AfterTest
    fun close() = database.close()

    private fun top(query: String, count: Int = 1) = runBlocking { foods.search(query).foods.take(count).map { listOfNotNull(it.brand, it.name).joinToString(" ") } }

    @Test
    fun `plain foods come before branded products`() {
        val expected = mapOf(
            "chicken breast" to "chicken breast", "egg" to "egg", "eggs" to "egg", "milk" to "milk", "banana" to "banana", "rice" to "rice",
            "pasta" to "pasta", "potato" to "potato", "apple" to "apple", "broccoli" to "broccoli", "salmon" to "salmon", "oats" to "oats",
            "butter" to "butter", "cheddar" to "cheddar", "olive oil" to "olive oil", "beef mince" to "mince", "bread" to "bread", "avocado" to "avocado",
        )
        val wrong = expected.mapNotNull { (query, word) ->
            val food = runBlocking { foods.search(query).foods.firstOrNull() }
            val good = food != null && food.key.startsWith("cofid:") && word in food.name.lowercase()
            if (good) null else "$query -> ${top(query, 3)}"
        }
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun `exact product names are found, whatever the word order`() {
        val expected = mapOf(
            "heinz baked beans" to listOf("heinz", "beans"), "beans heinz baked" to listOf("heinz", "beans"),
            "warburtons toastie" to listOf("warburtons", "toastie"), "fage total 0%" to listOf("fage", "0%"),
            "weetabix" to listOf("weetabix"), "coca cola" to listOf("cola"), "cadbury dairy milk" to listOf("dairy milk"),
            "lurpak" to listOf("lurpak"), "quorn mince" to listOf("quorn", "mince"),
        )
        val wrong = expected.filter { (query, words) -> top(query).firstOrNull()?.lowercase()?.let { name -> words.all { it in name } } != true }
        assertEquals(emptyList(), wrong.keys.map { "$it -> ${top(it, 3)}" })
    }

    @Test
    fun `spelling mistakes still find the food`() {
        assertTrue("broccoli" in top("brocolli").first().lowercase(), top("brocolli", 3).toString())
        assertTrue("chicken" in top("chiken breast").first().lowercase(), top("chiken breast", 3).toString())
        assertTrue("yog" in top("yoghrt").first().lowercase(), top("yoghrt", 3).toString())
    }

    @Test
    fun `chicken breast is one result with raw and cooked values that convert`() = runBlocking {
        val chicken = foods.search("chicken breast").foods.first()
        val raw = chicken.states.first { it.kind == StateKind.Uncooked }
        val cooked = chicken.states.first { it.kind == StateKind.Cooked }
        assertTrue(cooked.per100.kcal > raw.per100.kcal * 1.2)
        val converted = assertNotNull(chicken.convertGrams(200.0, raw, cooked))
        assertTrue(converted in 130.0..165.0, "200 g raw became $converted g cooked")
    }

    @Test
    fun `searches are fast enough to run on every keystroke`() = runBlocking {
        foods.search("warm up")
        val slowest = listOf("c", "ch", "chi", "chicken", "milk", "s", "chocolate", "brocolli").associateWith { query ->
            val start = System.nanoTime()
            foods.search(query)
            (System.nanoTime() - start) / 1_000_000
        }
        println("Search times in ms: $slowest")
        assertTrue(slowest.values.max() < 400, slowest.toString())
    }

    @Test
    fun `every key a search returns opens the same food`() = runBlocking {
        foods.search("chicken").foods.take(30).forEach { found -> assertEquals(found, foods.get(found.key)) }
    }

    @Test
    fun `a barcode is found with or without its leading zero`() = runBlocking {
        val product = foods.search("heinz baked beans").foods.first { it.barcode != null }
        assertEquals(product, foods.byBarcode(product.barcode!!))
        assertEquals(product, foods.byBarcode(product.barcode!!.trimStart('0').padStart(13, '0')))
    }

    @Test
    fun `the meal suggested is the nearest in time`() = runBlocking {
        val meals = database.mealSlots().all()
        assertEquals("Breakfast", DiaryRepository.mealFor(meals, java.time.LocalTime.of(7, 30))?.name)
        assertEquals("Dinner", DiaryRepository.mealFor(meals, java.time.LocalTime.of(19, 15))?.name)
    }

    @Test
    fun `everything the cooking guide and the suggestions refer to exists`() = runBlocking {
        val pairs = FoodGroup.entries.flatMap { it.sides.keys }.map(FoodGroup::key)
        val missing = (CookingGuide.fats + CookingMethod.entries.map { it.fat } + CookingGuide.sauces + CookingGuide.SALT + CookingGuide.PEPPER + pairs + TypicalServings.keys).toSet().filter { foods.get(it) == null }
        assertEquals(emptyList(), missing)
        TypicalServings.keys.forEach { key ->
            val state = TypicalServings.of(key)!!.state ?: return@forEach
            assertTrue(foods.get(key)!!.states.any { it.label == state }, "$key has no state $state")
        }
    }
}
