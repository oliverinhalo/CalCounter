package app.calcounter

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.calcounter.data.Backup
import app.calcounter.data.DiaryRepository
import app.calcounter.data.FoodPredictor
import app.calcounter.data.FoodRepository
import app.calcounter.data.Portion
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.SavedMealRepository.Companion.toIngredients
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.db.SavedMealEntity
import app.calcounter.data.health.HealthSync
import app.calcounter.data.photo.ClaudeEstimator
import app.calcounter.data.photo.EstimateException
import app.calcounter.data.remote.OpenFoodFacts
import app.calcounter.data.remote.Updates
import app.calcounter.data.settings.ClaudeModel
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.data.settings.ExtraNutrient
import app.calcounter.data.settings.PhotoEngine
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.SettingsStore
import app.calcounter.data.settings.ThemeMode
import app.calcounter.data.settings.Tracker
import app.calcounter.data.settings.ViewStyle
import app.calcounter.domain.Activity
import app.calcounter.domain.Addition
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.CookedAs
import app.calcounter.domain.Cooking
import app.calcounter.domain.CookingMethod
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasurePrecision
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Pace
import app.calcounter.domain.Sex
import app.calcounter.domain.StateKind
import app.calcounter.domain.WeightUnit
import app.calcounter.ui.cookingText
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DiaryTest {
    @get:Rule val folder = TemporaryFolder()

    private val context = RuntimeEnvironment.getApplication()
    private val database = DiaryDatabase.create(context, fileOrNullForMemory = null)
    private val settings by lazy { SettingsStore(PreferenceDataStoreFactory.create { File(folder.root, "test.preferences_pb") }) }
    private val diary by lazy { DiaryRepository(database, HealthSync(context, database, settings), onChanged = {}) }
    private val meals = SavedMealRepository(database.savedMeals())
    private val catalog = FoodCatalog { File("src/main/assets/foods.db") }
    private val foods = FoodRepository(database, catalog, OpenFoodFacts(OkHttpClient()), meals)

    private val chicken = Food(
        key = "cofid:chicken-breast", name = "Chicken breast",
        states = listOf(
            FoodState("Raw", StateKind.Uncooked, Nutrients(106.0, 24.0, 0.0, 1.1), 1.0),
            FoodState("Grilled", StateKind.Cooked, Nutrients(148.0, 32.0, 0.0, 2.2), 0.75),
        ),
    )
    private val grams = Measure(Measure.GRAMS, "g", 1.0, MeasurePrecision.Exact)
    private val today = LocalDate.of(2026, 12, 21)

    private fun portion(amount: Double, state: Int = 0) = Portion(chicken, chicken.states[state], grams, amount)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `an entry keeps what was logged and in which state`() = runBlocking {
        val id = diary.add(portion(200.0, state = 1).toEntry(today, mealId = 2))
        val entry = assertNotNull(diary.entry(id))
        assertEquals("Grilled", entry.stateLabel)
        assertEquals(296.0, entry.nutrients.kcal, 1e-6)
    }

    @Test
    fun `usual foods put this meal's regulars first and keep the latest amount`() = runBlocking {
        val now = System.currentTimeMillis()
        val rice = chicken.copy(key = "cofid:rice", name = "Rice")
        repeat(3) { diary.add(portion(100.0 + it).toEntry(today, mealId = 2, now = now - (3 - it) * 86_400_000L)) }
        diary.add(portion(50.0).copy(food = rice).toEntry(today, mealId = 1, now = now))
        val lunch = diary.observeUsual(mealId = 2).first()
        assertEquals(listOf("Chicken breast", "Rice"), lunch.map { it.name })
        assertEquals(102.0, lunch.first().grams)
    }

    @Test
    fun `raw and cooked are remembered separately`() = runBlocking {
        diary.add(portion(200.0, state = 0).toEntry(today, 2))
        diary.add(portion(150.0, state = 1).toEntry(today, 2))
        assertEquals(setOf("Raw", "Grilled"), diary.observeUsual(2).first().map { it.stateLabel }.toSet())
    }

    @Test
    fun `deleting a meal moves its food to the nearest one`() = runBlocking {
        val snacks = diary.meals().first { it.kind == MealKind.Snack }
        diary.add(portion(100.0).toEntry(today, snacks.id))
        diary.deleteMealMovingItsEntries(snacks)
        val entry = diary.observeDay(today).first().single()
        assertEquals("Lunch", diary.meals().first { it.id == entry.mealId }.name)
    }

    @Test
    fun `every setting is still there the next time the app opens`() = runBlocking {
        val changed = Settings(
            setupDone = true, goalKcal = 1850, goalProtein = 120, goalCarbs = 200, goalFat = 60, otherDays = setOf(DayOfWeek.SATURDAY), otherDaysKcal = 2300,
            energyUnit = EnergyUnit.Kj, theme = ThemeMode.Dark, view = ViewStyle.Minimal, wallpaperColours = true, showRemaining = false,
            extraNutrients = setOf(ExtraNutrient.Salt), preferredState = StateKind.Cooked, suggestFoods = false, remindAbout = setOf(2, 4), remindedUntil = 1,
            voiceReply = false, photoEngine = PhotoEngine.Claude, claudeModel = ClaudeModel.Haiku, plateCm = 25, trackers = setOf(Tracker.Water), waterGoalMl = 2500,
            glassMl = 300, weightUnit = WeightUnit.Stones, goalWeightKg = 70.5, exerciseCounts = true, goalIncludesExercise = true, sex = Sex.Female, birthYear = 1990, heightCm = 171.5,
            activity = Activity.entries.last(), pace = Pace.entries.first(), healthSync = true, healthBody = true, healthExercise = true, lastHealthRead = 2,
            checkUpdates = false, lastUpdateCheck = 3, installUpdates = true, openedVersion = "1.0", backupFile = "content://drive/1", lastBackup = 4, backupFailed = true,
        )
        val everything = Json { encodeDefaults = true }
        val untouched = everything.encodeToJsonElement(Settings()).jsonObject
        assertEquals(emptyList(), everything.encodeToJsonElement(changed).jsonObject.filter { (name, value) -> value == untouched[name] }.keys.toList(), "Not covered here yet")
        settings.update { changed }
        assertEquals(changed, settings.current())
    }

    @Test
    fun `copying a day leaves the original alone`() = runBlocking {
        diary.add(portion(100.0).toEntry(today, 1))
        diary.add(portion(200.0).toEntry(today, 2))
        assertEquals(1, diary.copyDay(today, today.plusDays(1), onlyMealId = 2).size)
        assertEquals(2, diary.observeDay(today).first().size)
        assertEquals(200.0, diary.observeDay(today.plusDays(1)).first().single().grams)
    }

    @Test
    fun `several foods are moved to another day and back`() = runBlocking {
        diary.addAll(listOf(portion(100.0).toEntry(today, 1), portion(200.0).toEntry(today, 2), portion(300.0).toEntry(today, 2)))
        val (first, second, third) = diary.observeDay(today).first()
        val tomorrow = today.plusDays(1)
        diary.updateAll(listOf(first, second).map { it.copy(date = tomorrow.toEpochDay(), mealId = 3) })
        assertEquals(listOf(third), diary.observeDay(today).first())
        assertEquals(listOf(100.0, 200.0), diary.observeDay(tomorrow).first().map { it.grams })
        assertEquals(setOf(3L), diary.observeDay(tomorrow).first().map { it.mealId }.toSet())
        diary.updateAll(listOf(first, second))
        assertEquals(listOf(first, second, third), diary.observeDay(today).first())
    }

    @Test
    fun `a weighed pot spreads its energy over the cooked weight`() = runBlocking {
        val items = portion(400.0).toEntry(today, 0).toIngredients()
        val id = meals.save(SavedMealEntity(name = "Curry", servings = 2.0, cookedGrams = 300.0, updatedAt = 0), items)
        val food = assertNotNull(meals.asFood("meal:$id"))
        assertEquals(424.0 / 3, food.defaultState.per100.kcal, 1e-6)
        assertEquals(150.0, food.pieces.single().grams)
    }

    @Test
    fun `a backup restores everything it saved`() = runBlocking {
        diary.add(portion(123.0).toEntry(today, 2))
        meals.saveFromDiary("Lunch", diary.observeDay(today).first())
        settings.update { it.copy(goalKcal = 1850) }
        val backup = Backup(database, settings, context.contentResolver)
        diary.add(fried.toEntry(today.minusDays(1), 2))
        database.suggestions().record("a", listOf("b"), taken = "b")
        val saved = backup.export()
        database.suggestions().record("a", listOf("b"), taken = "c")
        diary.delete(diary.observeDay(today).first().single())
        settings.update { it.copy(goalKcal = 1000) }
        backup.import(saved)
        assertEquals(123.0, diary.observeDay(today).first().single().grams)
        assertEquals(fried.cooking, diary.observeDay(today.minusDays(1)).first().single().cooking?.toPlan()?.cooking)
        assertEquals(1, database.suggestions().after("a").single().shown)
        assertEquals("Lunch", meals.observe().first().single().entity.name)
        assertEquals(1850, settings.current().goalKcal)
        assertFailsWith<IllegalArgumentException> { backup.import("{\"hello\": 1}") }
        assertEquals(1, diary.observeDay(today).first().size, "a bad file must not clear the diary")
    }

    private val oil = Addition(AdditionRole.Fat, "cofid:olive-oil", "Olive oil", Nutrients(899.0, 0.0, 0.0, 99.9), 10.0)
    private val salt = Addition(AdditionRole.Salt, "cofid:salt", "Salt", Nutrients(0.0, 0.0, 0.0, 0.0, salt = 98.25), 1.0)
    private val fried = portion(200.0).copy(cooking = Cooking(CookingMethod.StainlessSteel, splash = true, listOf(oil, salt)))

    @Test
    fun `what a food was cooked in counts and is remembered`() = runBlocking {
        val entry = assertNotNull(diary.entry(diary.add(fried.toEntry(today, 2))))
        assertEquals(212.0 + 89.9, entry.nutrients.kcal, 1e-6)
        assertEquals(212.0, entry.foodNutrients.kcal, 1e-6)
        assertEquals("Stainless steel pan, olive oil 10 g", entry.cookingText())
        val plan = foods.cookedBeforeNewestFirst(CookedAs.Poultry).single()
        assertEquals(fried.cooking, plan.cooking)
        assertEquals(200.0, plan.rawGrams)
        assertTrue(foods.cookedBeforeNewestFirst(CookedAs.Fish).isEmpty())
        assertTrue("\"Stainless steel pan; Splash of water; Olive oil 10 g; Salt 1 g\"" in Backup.csv(listOf(entry), emptyMap()))
    }

    @Test
    fun `a saved meal keeps the oil as its own ingredient`() = runBlocking {
        val meal = assertNotNull(meals.get(meals.saveFromDiary("Chicken", listOf(fried.toEntry(today, 2)))))
        assertEquals(listOf("Chicken breast", "Olive oil", "Salt"), meal.items.map { it.name })
        assertEquals(212.0 + 89.9, meal.total.kcal, 1e-6)
        assertEquals(211.0, meal.ingredientGrams)
    }

    @Test
    fun `suggestions count how often they were shown and taken`() = runBlocking {
        database.suggestions().record("cofid:egg", listOf("a", "b"), taken = "b")
        database.suggestions().record("cofid:egg", listOf("b"), taken = "c")
        assertEquals(mapOf("a" to (1 to 0), "b" to (2 to 1)), database.suggestions().after("cofid:egg").associate { it.candidate to (it.shown to it.taken) })
    }

    @Test
    fun `suggestions learn from the diary and from being passed over`() = runBlocking {
        val predictor = FoodPredictor(database, foods, settings)
        val breaded = assertNotNull(catalog.get("cofid:breaded-chicken"))
        val slaw = assertNotNull(catalog.get("cofid:coleslaw"))
        suspend fun log(food: Food, day: LocalDate, grams: Double = 60.0) = diary.add(Portion(food, food.defaultState, this@DiaryTest.grams, grams).toEntry(day, 3))
        suspend fun suggest() = predictor.suggest(today, 3, diary.observeDay(today).first())

        assertNull(suggest(), "an empty meal has no last food")
        log(breaded, today, 130.0)
        val first = assertNotNull(suggest())
        assertEquals(listOf("Oven chips", "Tortilla wrap"), first.foods.take(2).map { it.entry.name })
        assertEquals(150.0, first.foods.first().entry.grams)
        assertEquals("Medium wrap", first.foods[1].entry.measureLabel)

        predictor.learnBeforeLogging(today, 3, listOf(slaw.key))
        assertEquals(4, database.suggestions().after(breaded.key).count { it.shown == 1 })
        predictor.learnBeforeLogging(today, 3, listOf(slaw.key))
        assertEquals(4, database.suggestions().after(breaded.key).sumOf { it.shown }, "nothing was on screen the second time")

        for (back in 1L..5L) {
            log(breaded, today.minusDays(back))
            log(slaw, today.minusDays(back), 75.0)
        }
        val learned = assertNotNull(suggest()).foods.first()
        assertEquals("Coleslaw" to 5, learned.entry.name to learned.mealsWithBoth)
        assertEquals(75.0, learned.entry.grams, "one tap adds the usual amount")

        settings.update { it.copy(suggestFoods = false) }
        assertNull(suggest())
    }

    @Test
    fun `spreadsheet cells can't be mistaken for formulas`() {
        val row = portion(100.0).toEntry(today, 1).copy(name = "=HYPERLINK(\"x\")")
        assertTrue("\"'=HYPERLINK(\"\"x\"\")\"" in Backup.csv(listOf(row), mapOf(1L to "Lunch")))
    }

    @Test
    fun `health records replace themselves and never end in the future`() {
        val slot = MealSlotEntity(3, "Dinner", MealKind.Dinner, 18 * 60 + 30)
        val london = ZoneId.of("Europe/London")
        val entries = listOf(portion(100.0).toEntry(today, 3), portion(100.0, 1).toEntry(today, 3))
        val evening = HealthSync.record(today.toEpochDay(), slot, entries, 5, london, now = Instant.parse("2026-12-21T22:00:00Z"))
        assertEquals("calcounter-${today.toEpochDay()}-3", evening.metadata.clientRecordId)
        assertEquals(5, evening.metadata.clientRecordVersion)
        assertEquals(254.0, evening.energy!!.inKilocalories, 1e-6)
        assertEquals(Instant.parse("2026-12-21T18:30:00Z"), evening.startTime)
        val early = Instant.parse("2026-12-21T09:00:00Z")
        val morning = HealthSync.record(today.toEpochDay(), slot, entries, 6, london, now = early)
        assertEquals(early, morning.endTime)
        assertTrue(morning.startTime < morning.endTime)
    }

    @Test
    fun `changed days wait for Health Connect only when sync is on`() = runBlocking {
        diary.add(portion(100.0).toEntry(today, 1))
        assertTrue(database.health().pending().isEmpty())
    }

    @Test
    fun `Claude requests and replies`() {
        val request = ClaudeEstimator.requestBody("claude-opus-5-6", "What is this?", "AAAA")
        assertEquals("default", request["fallbacks"].toString().trim('"'))
        assertFalse("fallbacks" in ClaudeEstimator.requestBody("claude-haiku-5-5", "", ""))
        assertTrue("json_schema" in request["output_config"]!!.jsonObject["format"].toString())
        val item = """{"name":"rice","on_pack":"","number":0,"cooked":true,"grams_low":120,"grams":150,"grams_high":190,"kcal_per_100g":130,"protein_per_100g":2.6,"carbs_per_100g":28,"fat_per_100g":0.3}"""
        fun reply(stop: String, text: String) = """{"stop_reason":"$stop","content":[{"type":"thinking","thinking":""},{"type":"text","text":${kotlinx.serialization.json.JsonPrimitive(text)}}]}"""
        assertEquals(150.0, ClaudeEstimator.readReply(reply("end_turn", """{"items":[$item]}""")).single().grams)
        assertFailsWith<EstimateException> { ClaudeEstimator.readReply(reply("refusal", "")) }
        assertFailsWith<EstimateException> { ClaudeEstimator.readReply(reply("end_turn", "sorry")) }
    }

    @Test
    fun `versions are compared as numbers`() {
        assertTrue(Updates.isNewer("1.10.0", "1.9.3"))
        assertFalse(Updates.isNewer("1.0.0", "1.0.0"))
        assertFalse(Updates.isNewer("1.0", "1.0.1"))
    }
}
