package app.calcounter

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import app.calcounter.data.DiaryRepository
import app.calcounter.data.FoodRepository
import app.calcounter.data.Portion
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.remote.OpenFoodFacts
import app.calcounter.data.saysNoMoreThan
import app.calcounter.data.withoutCopies
import app.calcounter.domain.CookingGuide
import app.calcounter.domain.CookingMethod
import app.calcounter.domain.Food
import app.calcounter.domain.FoodGroup
import app.calcounter.domain.FoodKind
import app.calcounter.domain.FoodState
import app.calcounter.domain.KnownPieces
import app.calcounter.domain.MostEaten
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Provenance
import app.calcounter.domain.SearchText
import app.calcounter.domain.StateKind
import app.calcounter.domain.UsualHelping
import app.calcounter.domain.WholePacks
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.measureTime
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class CatalogTest {
    private val database = DiaryDatabase.create(RuntimeEnvironment.getApplication(), fileOrNullForMemory = null)
    private val foods = FoodRepository(
        database, FoodCatalog { File("src/main/assets/foods.db") }, OpenFoodFacts(OkHttpClient()), SavedMealRepository(database.savedMeals()),
    )

    @AfterTest
    fun close() = database.close()

    private fun top(query: String, count: Int = 1) = runBlocking { foods.search(query).foods.take(count).map { listOfNotNull(it.brand, it.name).joinToString(" ") } }

    @Test
    fun `drinks are counted in millilitres`() {
        val drinks = "water cola lemonade orange-juice tea-with-semi-skimmed-milk latte-or-cappuccino hot-chocolate bubble-tea lager premium-lager bitter stout-guinness red-wine mojito aperol-spritz pornstar-martini"
        assertEquals(emptyList(), drinks.split(' ').filterNot { slug -> runBlocking { foods.get(FoodCatalog.STAPLE + slug) }!!.isLiquid })
        assertEquals(false, runBlocking { foods.get(FoodCatalog.STAPLE + "cocoa-powder") }!!.isLiquid)
    }

    @Test
    fun `solid food is counted in grams`() {
        val solids = "cheeseburger-homemade-or-pub fish-burger halloumi-burger veggie-burger-in-a-bun egg-white-omelette rice-noodles udon-noodles instant-noodles pot-noodle creatine protein-powder"
        assertEquals(emptyList(), solids.split(' ').filter { slug -> runBlocking { foods.get(FoodCatalog.STAPLE + slug) }!!.isLiquid })
        val solidKinds = listOf(FoodKind.Burger, FoodKind.Noodles, FoodKind.Pasta, FoodKind.Rice, FoodKind.Egg, FoodKind.Chicken, FoodKind.Fish, FoodKind.Sandwich, FoodKind.Bread, FoodKind.Cake)
        val named = MostEaten.names.mapNotNull { runBlocking { foods.get(it.key) } }.filter { it.isLiquid && FoodKind.of(it.name, it.category) in solidKinds }
        assertEquals(emptyList(), named.map { it.name })
    }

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
    fun `brands are found however they're spelt`() {
        val expected = mapOf(
            "mcvities digestives" to "mcvitie", "aunt bessies yorkshire pudding" to "yorkshire", "haagendazs" to "dazs", "tictac" to "tic tac", "tic tacs" to "tic tac", "hulahoops" to "hula hoops",
            "minicheddars" to "mini cheddars", "hob nobs" to "hobnobs", "mullerlight" to "light", "drpepper" to "dr pepper", "m & s percy pigs" to "percy pig", "marks and spencers percy pig" to "percy pig",
            "co op pizza" to "pizza", "mr kipling mince pies" to "mince pies", "cherry" to "cherries",
        )
        assertEquals(emptyList(), expected.filterNot { (query, name) -> name in top(query).first().lowercase() }.map { (query, _) -> "$query -> ${top(query, 3)}" })
    }

    @Test
    fun `spelling mistakes still find the food`() {
        assertTrue("broccoli" in top("brocolli").first().lowercase(), top("brocolli", 3).toString())
        assertTrue("chicken" in top("chiken breast").first().lowercase(), top("chiken breast", 3).toString())
        assertTrue("yog" in top("yoghrt").first().lowercase(), top("yoghrt", 3).toString())
    }

    @Test
    fun `whatever is typed finds something or nothing, and never fails`() = runBlocking {
        assertTrue("0%" in top("0%yogurt").first(), top("0%yogurt", 3).toString())
        val random = Random(7)
        val parts = listOf("milk", "80", "%", "lean", " ", " ", "\"", "*", "(", ")", "-", ":", "^", "'", "é", "½", "/", "x", "&", "NEAR", "OR", "mince", "5%", ".", "🍏", "\n", "ß")
        repeat(300) { foods.search(List(random.nextInt(1, 9)) { parts.random(random) }.joinToString("")) }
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
    fun `brands and varieties that hardly differ share a row`() = runBlocking {
        val apples = foods.search("apple")
        val apple = apples.foods.first()
        assertEquals("cofid:apple", apple.key)
        val kinds = apples.kindsByStaple.getValue(apple.key)
        assertTrue(kinds.size > 20, "only ${kinds.size} kinds")
        assertTrue(kinds.none { kind -> apples.foods.any { it.key == kind.key } }, "a kind has a row of its own as well")
        assertTrue(foods.kindsOf(apple, kinds).containsAll(kinds.take(20)))

        val eggs = foods.search("free range eggs")
        assertEquals("cofid:egg", eggs.foods.first().key)
        assertTrue(eggs.kindsByStaple.getValue("cofid:egg").all { "range" in "${it.brand} ${it.name}".lowercase() })
    }

    @Test
    fun `brands that only repeat what was typed are behind the everyday food`() = runBlocking {
        for (query in listOf("chicken breast", "hummus", "bacon", "ham", "milk")) {
            val found = foods.search(query)
            val repeating = found.foods.filter { it.brand != null && it.saysNoMoreThan(SearchText.queryWords(query)) }
            assertEquals(emptyList(), repeating.map { "${it.brand} ${it.name}" }, query)
        }
        val chicken = foods.search("chicken breast")
        assertTrue(chicken.kindsByStaple.getValue("cofid:chicken-breast-skinless").any { it.brand == "Aldi" && it.name == "Chicken Breast" })
        val offered = foods.kindsOf(chicken.foods.first(), chicken.kindsByStaple.getValue("cofid:chicken-breast-skinless"))
        assertTrue(offered.indexOfFirst { it.brand == "Aldi" } < offered.indexOfFirst { it.isFromMenu }, offered.map { it.brand }.toString())
        assertTrue(foods.search("aldi chicken breast").foods.take(3).any { it.brand == "Aldi" })
        assertTrue(foods.search("roasted salted peanuts").kindsByStaple.getValue("cofid:peanuts-roasted-and-salted").any { it.brand == "Aldi" && it.name == "Roasted salted peanuts" })
    }

    @Test
    fun `a soup that doesn't say which is not put behind tomato soup`() = runBlocking {
        val soups = foods.search("soup")
        assertTrue(soups.kindsByStaple.getValue(soups.foods.first().key).all { "tomato" in it.name.lowercase() })
    }

    @Test
    fun `asking for a brand still lists its products`() = runBlocking {
        for ((query, brand) in mapOf("heinz baked beans" to "heinz", "tesco apples" to "tesco", "innocent orange juice" to "innocent", "pink lady" to "pink lady")) {
            val found = foods.search(query)
            assertTrue(found.foods.take(4).any { it.barcode != null && brand in "${it.brand} ${it.name}".lowercase() }, "$query -> ${top(query, 4)}")
        }
    }

    @Test
    fun `nothing is listed twice, and nothing that says no more than was typed`() = runBlocking {
        for (query in listOf("ham", "weetabix", "orange juice", "tesco houmous", "peanut butter", "granola")) {
            val products = foods.search(query).foods.filter { it.barcode != null }
            val names = products.map { "${it.brand} ${SearchText.words(it.name).toSet()} ${it.defaultState.per100.kcal.toInt()}" }
            assertEquals(names.distinct(), names, query)
            assertEquals(emptyList(), products.filter { it.brand == null && SearchText.words(it.name) == SearchText.words(query) }.map { it.key }, query)
        }
        assertEquals(listOf(listOf("Oats"), listOf("Oats", "Oats"), listOf("Oats", "Oats")), listOf(366.0 to 374.0, 366.0 to 420.0, 1.0 to 14.0).map { (one, other) ->
            listOf(product("1", one), product("2", other)).withoutCopies().map { it.name }
        })
    }

    @Test
    fun `a pack that says something else than most is only found by its barcode`() = runBlocking {
        val doubtful = assertNotNull(foods.byBarcode("5000159563574"))
        assertEquals(199.0, doubtful.defaultState.per100.kcal)
        assertEquals(443.0, assertNotNull(doubtful.kcalOfMostOthers), 2.0)
        assertEquals(emptyList(), foods.search("mars").foods.filter { it.key == doubtful.key })
        assertNull(assertNotNull(foods.byBarcode("5000159481090")).kcalOfMostOthers)
    }

    private fun product(barcode: String, kcal: Double) = Food("off:$barcode", "Oats", "Quaker", barcode = barcode, states = listOf(FoodState(null, StateKind.AsEaten, Nutrients(kcal, 1.0, 1.0, 1.0), provenance = Provenance.Label)))

    @Test
    fun `a product that was eaten before keeps its own row`() = runBlocking {
        val kind = foods.search("apple").kindsByStaple.getValue("cofid:apple").first()
        database.diary().insert(Portion.initial(kind, kind.defaultState).toEntry(LocalDate.of(2026, 12, 21), 1))
        assertTrue(foods.search("apple").foods.any { it.key == kind.key })
    }

    @Test
    fun `a food whose kinds differ counts towards the higher end of them`() = runBlocking {
        val apple = foods.get("cofid:apple")!!
        val kinds = assertNotNull(apple.kcalOfLightAndRichKinds)
        assertEquals(kinds.endInclusive, apple.defaultState.per100.kcal, 1e-6)
        assertTrue(kinds.start < 50 && kinds.endInclusive in 54.0..60.0, kinds.toString())
        val chicken = foods.get("cofid:chicken-breast-skinless")!!
        assertEquals(chicken.kcalOfLightAndRichKinds!!.endInclusive, chicken.defaultState.per100.kcal, 1e-6)
        assertEquals(null, foods.get("cofid:olive-oil")!!.kcalOfLightAndRichKinds)
    }

    /** The best of a few tries, because anything else that the computer does at the time only ever makes one slower. */
    @Test
    fun `searches are fast enough to run on every keystroke`() = runBlocking {
        val milliseconds = listOf("c", "ch", "chi", "chicken", "milk", "s", "chocolate", "brocolli").associateWith { query ->
            List(5) { measureTime { foods.search(query) } }.min().inWholeMilliseconds
        }
        println("Search times in ms: $milliseconds")
        assertTrue(milliseconds.values.max() < 250, milliseconds.toString())
    }

    private fun count(rows: String): Long = BundledSQLiteDriver().open("src/main/assets/foods.db").use { connection ->
        connection.prepare("SELECT count(*) FROM $rows").use { it.step(); it.getLong(0) }
    }

    /** Whoever has typed one letter only sees what comes first here. */
    @Test
    fun `products are stored best known first and menus last`() {
        val neighbours = "food JOIN food AS next ON next.id = food.id + 1"
        assertEquals(0, count("$neighbours WHERE food.source = 1 AND next.source = 1 AND next.rank > food.rank"))
        assertEquals(0, count("$neighbours WHERE next.source < food.source"))
    }

    @Test
    fun `search sorts by what the foods themselves say`() {
        val same = "abs(food.rank * 1000 - search_order.rank) <= 0.5 AND letters = length(name) AND letters_with_brand = length(name) + length(ifnull(brand, ''))"
        assertEquals(count("food"), count("search_order"))
        assertEquals(count("food"), count("food JOIN search_order ON food_id = id WHERE $same"))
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
        assertEquals("Breakfast", DiaryRepository.nearestMeal(meals, LocalTime.of(7, 30))?.name)
        assertEquals("Dinner", DiaryRepository.nearestMeal(meals, LocalTime.of(19, 15))?.name)
    }

    @Test
    fun `everything the cooking guide and the suggestions refer to exists`() = runBlocking {
        val pairs = FoodGroup.entries.flatMap { it.sides.keys }.map(FoodGroup::key)
        val missing = (CookingGuide.fats + CookingMethod.entries.map { it.usualFat } + CookingGuide.sauces + CookingGuide.SALT + CookingGuide.PEPPER + pairs + UsualHelping.keys + KnownPieces.keys + WholePacks.keys).toSet().filter { foods.get(it) == null }
        assertEquals(emptyList(), missing)
        UsualHelping.keys.forEach { key ->
            val state = UsualHelping.weighed(key)?.stateLabel ?: return@forEach
            assertTrue(foods.get(key)!!.states.any { it.label == state }, "$key has no state $state")
        }
    }

    @Test
    fun `every food has values that can be shown and added up`() = runBlocking {
        val codes = BundledSQLiteDriver().open("src/main/assets/foods.db", SQLITE_OPEN_READONLY).use { catalogue ->
            catalogue.prepare("SELECT source, code FROM food WHERE is_primary = 1 AND (source != 1 OR id % 25 = 0)").use { rows ->
                buildList { while (rows.step()) add(listOf(FoodCatalog.STAPLE, FoodCatalog.PRODUCT, Food.MENU)[rows.getLong(0).toInt()] + rows.getText(1)) }
            }
        }
        val wrong = codes.filter { key ->
            val food = foods.get(key)!!
            food.states.any { state -> with(state.per100 * Portion.initial(food, state).grams) { listOf(kcal, protein, carbs, fat).any { !it.isFinite() || it < 0 } } }
        }
        assertEquals(emptyList(), wrong)
        listOf("cofid:water", "cofid:tea-black", "cofid:green-tea").forEach { assertEquals(0.0, foods.get(it)!!.defaultState.per100.kcal) }
    }
}
