package app.calcounter

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.calcounter.data.Backup
import app.calcounter.data.DiaryRepository
import app.calcounter.data.Portion
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.SavedMealRepository.Companion.toItem
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.db.SavedMealEntity
import app.calcounter.data.health.HealthSync
import app.calcounter.data.photo.ClaudeEstimator
import app.calcounter.data.photo.EstimateException
import app.calcounter.data.remote.Updates
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasurePrecision
import app.calcounter.domain.Nutrients
import app.calcounter.domain.StateKind
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DiaryTest {
    @get:Rule val folder = TemporaryFolder()

    private val context = RuntimeEnvironment.getApplication()
    private val database = DiaryDatabase.create(context, name = null)
    private val settings by lazy { SettingsStore(PreferenceDataStoreFactory.create { File(folder.root, "test.preferences_pb") }) }
    private val diary by lazy { DiaryRepository(database, HealthSync(context, database, settings), onChanged = {}) }
    private val meals = SavedMealRepository(database.savedMeals())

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
        diary.deleteMeal(snacks)
        val entry = diary.observeDay(today).first().single()
        assertEquals("Lunch", diary.meals().first { it.id == entry.mealId }.name)
    }

    @Test
    fun `copying a day leaves the original alone`() = runBlocking {
        diary.add(portion(100.0).toEntry(today, 1))
        diary.add(portion(200.0).toEntry(today, 2))
        assertEquals(1, diary.copy(today, today.plusDays(1), mealId = 2))
        assertEquals(2, diary.observeDay(today).first().size)
        assertEquals(200.0, diary.observeDay(today.plusDays(1)).first().single().grams)
    }

    @Test
    fun `a weighed pot spreads its energy over the cooked weight`() = runBlocking {
        val items = listOf(portion(400.0).toEntry(today, 0).toItem())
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
        val saved = backup.export()
        diary.delete(diary.observeDay(today).first().single())
        settings.update { it.copy(goalKcal = 1000) }
        backup.import(saved)
        assertEquals(123.0, diary.observeDay(today).first().single().grams)
        assertEquals("Lunch", meals.observe().first().single().entity.name)
        assertEquals(1850, settings.current().goalKcal)
        assertFailsWith<IllegalArgumentException> { backup.import("{\"hello\": 1}") }
        assertEquals(1, diary.observeDay(today).first().size, "a bad file must not clear the diary")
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
        val item = """{"name":"rice","search_term":"white rice","cooked":true,"grams_low":120,"grams":150,"grams_high":190,"kcal_per_100g":130,"protein_per_100g":2.6,"carbs_per_100g":28,"fat_per_100g":0.3}"""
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
