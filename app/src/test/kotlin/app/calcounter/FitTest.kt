package app.calcounter

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.calcounter.data.FitFinder
import app.calcounter.data.Fits
import app.calcounter.data.FoodRepository
import app.calcounter.data.Portion
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.remote.OpenFoodFacts
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.MeasureCatalog
import java.io.File
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** What still fits a meal, worked out from a real diary. */
@RunWith(RobolectricTestRunner::class)
class FitTest {
    @get:Rule val folder = TemporaryFolder()

    private val database = DiaryDatabase.create(RuntimeEnvironment.getApplication(), fileOrNullForMemory = null)
    private val settings by lazy { SettingsStore(PreferenceDataStoreFactory.create { File(folder.root, "test.preferences_pb") }) }
    private val saved = SavedMealRepository(database.savedMeals())
    private val foods = FoodRepository(database, FoodCatalog { File("src/main/assets/foods.db") }, OpenFoodFacts(OkHttpClient()), saved)
    private val today: LocalDate = LocalDate.of(2026, 12, 23)
    private var hour = 19
    private val finder by lazy { FitFinder(database, foods, saved, settings) { today.atTime(hour, 0) } }

    @AfterTest
    fun close() = database.close()

    private suspend fun slot(name: String) = database.mealSlots().all().first { it.name == name }.id

    private suspend fun entry(slug: String, grams: Double, meal: String, day: LocalDate): DiaryEntryEntity {
        val food = foods.get("cofid:$slug")!!
        return Portion(food, food.defaultState, MeasureCatalog.forFood(food, food.defaultState).first { it.isWeight }, grams).toEntry(day, slot(meal), day.toEpochDay())
    }

    private suspend fun eat(meal: String, day: LocalDate, vararg what: Pair<String, Double>) = database.diary().insertAll(what.map { (slug, grams) -> entry(slug, grams, meal, day) })

    private suspend fun fits(meal: String, day: LocalDate = today): Fits = finder.observe(day, slot(meal)).first()!!

    private fun keys(entries: List<DiaryEntryEntity>) = entries.map { it.foodKey.removePrefix("cofid:") }

    @Test
    fun `dinners that fit are offered, and too big ones aren't`() = runBlocking {
        settings.update { it.copy(goalKcal = 2000, goalProtein = 120) }
        eat("Dinner", today.minusDays(1), "chicken-breast-skinless" to 180.0, "white-rice-basmati" to 90.0)
        eat("Dinner", today.minusDays(2), "cheddar-cheese" to 200.0, "white-bread-sliced" to 300.0)
        eat("Dinner", today.minusDays(3), "chicken-breast-skinless" to 150.0, "white-rice-basmati" to 80.0)
        eat("Lunch", today, "white-bread-sliced" to 500.0)
        val dinner = fits("Dinner")
        assertEquals(dinner.kcalLeftToday, dinner.budget, "nothing else is still to come at seven in the evening")
        assertTrue(dinner.sameMealBefore.all { it.kcal <= dinner.budget * 1.05 })
        assertEquals(listOf(today.minusDays(1)), dinner.sameMealBefore.map { it.date }, "the same dinner is offered once, as it was the last time")
        assertTrue(dinner.missingProtein > 50)
        assertEquals("chicken-breast-skinless", keys(dinner.usualFoods).first(), "it was had twice and has the protein")
    }

    @Test
    fun `meals to come are kept in mind, and once eaten they aren't`() = runBlocking {
        hour = 12
        val before = fits("Lunch")
        assertEquals(listOf("Snacks", "Dinner"), before.mealsToCome.map { it.name })
        assertTrue(before.budget < before.kcalLeftToday / 2)
        eat("Dinner", today, "tofu" to 100.0)
        assertEquals(listOf("Snacks"), fits("Lunch").mealsToCome.map { it.name })
        // Tomorrow, everything is still to come.
        assertEquals(3, fits("Dinner", today.plusDays(1)).mealsToCome.size)
    }

    @Test
    fun `a full day still offers a bite`() = runBlocking {
        eat("Lunch", today, "cheddar-cheese" to 600.0)
        val evening = fits("Snacks")
        assertTrue(evening.isUsedUp)
        assertTrue(evening.ideas.isNotEmpty() && evening.ideas.all { it.nutrients.kcal <= 105 })
        // The day of the week and exercise can both make more room.
        settings.update { it.copy(otherDays = setOf(today.dayOfWeek), otherDaysKcal = 4000) }
        assertFalse(fits("Snacks").isUsedUp)
        assertTrue(fits("Snacks", today.plusDays(1)).kcalLeftToday <= 2000)
        assertEquals(4000 - 2496.0, finder.kcalLeft(today), 60.0)
    }

    @Test
    fun `ideas fill in for an empty diary, and what is there already isn't offered again`() = runBlocking {
        val empty = fits("Dinner")
        assertTrue(empty.sameMealBefore.isEmpty() && empty.usualFoods.isEmpty())
        assertEquals(empty.ideas.size, empty.ideas.distinctBy { it.foodKey }.size)
        assertTrue(empty.ideas.first().nutrients.protein > 20, "protein is missing, so it comes first")
        eat("Dinner", today, empty.ideas.first().foodKey.removePrefix("cofid:") to 150.0)
        eat("Dinner", today.minusDays(1), "butter" to 20.0, "banana" to 100.0)
        val after = fits("Dinner")
        assertFalse(empty.ideas.first().foodKey in after.ideas.map { it.foodKey })
        assertEquals(listOf("banana"), keys(after.usualFoods), "butter isn't something to eat by itself")
        assertTrue(after.sameMealBefore.isEmpty(), "dinner has begun, so another whole one isn't offered")
    }
}
