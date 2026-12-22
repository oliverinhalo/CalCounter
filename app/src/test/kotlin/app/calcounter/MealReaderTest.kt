package app.calcounter

import app.calcounter.data.FoodRepository
import app.calcounter.data.MealReader
import app.calcounter.data.Portion
import app.calcounter.data.ReadItem
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.remote.OpenFoodFacts
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.Amounts
import app.calcounter.domain.CommonNames
import app.calcounter.domain.StateKind
import java.io.File
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Reads meals as people type or say them, against the database that ships in the app. */
@RunWith(RobolectricTestRunner::class)
class MealReaderTest {
    private val context = RuntimeEnvironment.getApplication()
    private val database = DiaryDatabase.create(context, name = null)
    private val catalog = FoodCatalog { File("src/main/assets/foods.db") }
    private val foods = FoodRepository(database, catalog, OpenFoodFacts(OkHttpClient()), SavedMealRepository(database.savedMeals()))
    private val reader = MealReader(foods, SettingsStore(context))

    @AfterTest
    fun close() = database.close()

    private fun read(text: String) = runBlocking { reader.read(text) }

    /** "2 medium egg", "150 g white rice, basmati (boiled)". */
    private fun ReadItem.short(): String = when (this) {
        is ReadItem.Found -> with(portion) {
            val amount = if (measure.isWeight) "${Amounts.grams(grams)} g" else "${Amounts.format(quantity)} ${measure.label.lowercase()} of"
            "$amount ${food.name.lowercase()}" + if (food.hasCookingChoice || state.label == "Toasted") " (${state.label?.lowercase()})" else ""
        }
        is ReadItem.Calories -> "${Amounts.format(kcal)} kcal $name"
        is ReadItem.Unknown -> "? ${said.name}"
    }

    private fun check(vararg expected: Pair<String, String>) =
        assertEquals(emptyList(), expected.mapNotNull { (text, wanted) -> read(text).joinToString("; ") { it.short() }.takeIf { it != wanted }?.let { "$text: $it" } })

    @Test
    fun `whole meals are read in one go`() = check(
        "2 eggs, 2 slices of toast with butter and a flat white" to
            "2 medium egg of egg (raw); 2 medium slice of white bread, sliced (toasted); 2 thin spread per slice of butter; 1 flat white of latte or cappuccino",
        "fish and chips" to "1 small of cod in batter, chip shop; 240 g chips, chip shop",
        "200g chicken breast, 150g cooked rice, 80g broccoli" to "200 g chicken breast, skinless (raw); 150 g white rice, basmati (boiled); 80 g broccoli (raw)",
        "two eggs two slices of toast a banana" to "2 medium egg of egg (raw); 2 medium slice of white bread, sliced (toasted); 1 medium banana of banana",
        "3 fish fingers, chips and beans" to "3 fish finger of fish fingers; 150 g oven chips; 1 half tin of baked beans",
        "cornflakes with milk" to "1 medium bowl of cornflakes; 125 g milk, semi-skimmed",
        "greek yogurt with berries and granola" to "150 g greek yogurt; 80 g strawberries; 45 g granola",
        "2 eggs, toast and butter" to "2 medium egg of egg (raw); 1 medium slice of white bread, sliced (toasted); 1 thin spread per slice of butter",
        "gin and tonic" to "1 single of spirits, 40%; 150 g tonic water",
        "tea with 2 sugars" to "1 mug of tea with semi-skimmed milk; 2 cube of white sugar",
    )

    @Test
    fun `one food stays one food however many words it has`() = check(
        "macaroni and cheese" to "1 medium portion of macaroni cheese",
        "ham and cheese sandwich" to "1 sandwich of ham and cheese sandwich, buttered white bread",
        "3 egg omelette with cheese" to "1 omelette, 3 eggs of omelette, cheese",
        "chicken tikka masala with pilau rice" to "1 medium portion of chicken tikka masala; 1 takeaway tub of pilau rice",
    )

    @Test
    fun `amounts use the food's own pieces and sensible spoons`() = check(
        "half an avocado" to "0.5 whole of avocado", "2 rashers of bacon" to "2 rasher, raw of back bacon (raw)", "large banana" to "1 large banana of banana",
        "a tin of tuna" to "1 tin, drained of tuna in brine, drained", "half a tin of baked beans" to "0.5 whole tin of baked beans", "a handful of almonds" to "1 handful of almonds",
        "pint of lager" to "1 pint of lager", "4 chicken nuggets" to "4 nugget of breaded chicken", "4 squares of dark chocolate" to "4 square of dark chocolate",
        "double vodka" to "1 double of spirits, 40%", "2 chocolate digestives" to "2 biscuit of chocolate digestive", "2 coffees" to "2 mug of coffee with semi-skimmed milk",
    )

    @Test
    fun `how it was cooked decides which values are used`() = check(
        "2 fried eggs" to "2 medium egg of egg (fried in oil)", "150g grilled salmon" to "150 g salmon fillet (grilled)", "150g raw salmon" to "150 g salmon fillet (raw)",
        // Rice comes on a spoon or in a bowl once it's cooked.
        "large spoon of rice" to "1 large serving spoon of white rice, basmati (boiled)", "bowl of pasta" to "200 g white pasta (boiled)", "bowl of porridge" to "40 g porridge oats (dry)",
    )

    @Test
    fun `calories alone are enough`() {
        check("lunch out 650 kcal" to "650 kcal Lunch out", "200 cals" to "200 kcal Quick calories")
        val entry = assertNotNull(read("lunch out 650 kcal").single().toEntry(LocalDate.of(2026, 12, 21), 2, 0))
        assertEquals(650.0, entry.nutrients.kcal)
        assertEquals("Lunch out", entry.name)
    }

    @Test
    fun `a food nobody knows is never guessed`() {
        val item = assertIs<ReadItem.Unknown>(read("subway meatball marinara xyzzy").single())
        assertTrue(item.nearest.isNotEmpty())
        assertEquals(emptyList(), read("  ").map { it.short() })
    }

    @Test
    fun `what was logged last time is what's meant next time`() = runBlocking {
        val egg = foods.search("egg").foods.first()
        val state = egg.states.first { it.label == "Poached" }
        val large = Portion.initial(egg, StateKind.Uncooked).copy(state = state, quantity = 3.0)
        repeat(2) { database.diary().insert(large.toEntry(LocalDate.of(2026, 12, 20), 1)) }
        check("eggs" to "3 medium egg of egg (poached)", "2 eggs" to "2 medium egg of egg (poached)")

        // Whoever has oat milk every day means that by "milk".
        val oat = foods.search("oat milk").foods.first()
        repeat(3) { database.diary().insert(Portion.initial(oat, StateKind.Uncooked).toEntry(LocalDate.of(2026, 12, 18 + it), 1)) }
        reader.forget()
        assertEquals(oat.key, assertIs<ReadItem.Found>(read("milk").single()).portion.food.key)
    }

    @Test
    fun `every common name points to a food that exists`() = runBlocking {
        assertEquals(emptyList(), CommonNames.keys.filter { catalog.get(it) == null })
    }
}
