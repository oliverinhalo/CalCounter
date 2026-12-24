package app.calcounter

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.units.Mass
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.work.Configuration
import androidx.work.WorkManager
import app.calcounter.data.Backup
import app.calcounter.data.BodyRepository
import app.calcounter.data.QuickCalories
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.ExerciseEntity
import app.calcounter.data.db.WeighInEntity
import app.calcounter.data.health.HealthConnection
import app.calcounter.data.health.HealthLink
import app.calcounter.data.health.HealthReader
import app.calcounter.data.health.HealthSync
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.EnergyNeed
import app.calcounter.domain.Exercise
import app.calcounter.domain.Nutrients
import app.calcounter.domain.WeightUnit
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class BodyTest {
    @get:Rule val folder = TemporaryFolder()

    private val context = RuntimeEnvironment.getApplication()
    private val database = DiaryDatabase.create(context, fileOrNullForMemory = null)
    private val settings by lazy { SettingsStore(PreferenceDataStoreFactory.create { File(folder.root, "test.preferences_pb") }) }
    private val fake = FakeHealthConnect(HealthLink.entries.flatMap { it.permissions }.toSet())
    private val connection = HealthConnection { fake.client }
    private val sync by lazy { HealthSync(context, database, settings, connection) }
    private val reader by lazy { HealthReader(context, database, settings, onChanged = {}, connection) }
    private val body by lazy { BodyRepository(database, sync, onChanged = {}) }
    private val today: LocalDate = LocalDate.now()

    /** Sharing only queues its work here; the tests do that work themselves. */
    @BeforeTest
    fun startWorkManager() {
        if (!WorkManager.isInitialized()) WorkManager.initialize(context, Configuration.Builder().build())
    }

    @AfterTest
    fun close() = database.close()

    private suspend fun day(date: LocalDate = today) = body.observeDay(date).first()

    private suspend fun weigh(kg: Double, date: LocalDate = today) = body.saveWeight(WeighInEntity(date.toEpochDay(), kg, date.at(8)))

    private fun LocalDate.at(hour: Int): Long = atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun `quick taps on water all count, and it never goes below nothing`() = runBlocking {
        List(10) { async { body.changeWater(today, 250) } }.awaitAll()
        assertEquals(2500, day().waterMl)
        body.changeWater(today, -3000)
        assertEquals(0, day().waterMl)
    }

    @Test
    fun `a day without a weigh-in shows the latest one before it`() = runBlocking {
        weigh(80.0, today.minusDays(5))
        weigh(79.0, today.minusDays(2))
        weigh(78.8, today.minusDays(2))
        assertEquals(78.8, day().latestWeight?.kg)
        assertEquals(80.0, day(today.minusDays(3)).latestWeight?.kg)
        assertNull(day(today.minusDays(9)).latestWeight)
    }

    @Test
    fun `exercise makes room for food only when it is meant to`() = runBlocking {
        body.saveExercise(ExerciseEntity(date = today.toEpochDay(), kind = Exercise.Running, minutes = 30, kcal = 280.0, startedAt = 1))
        body.saveExercise(ExerciseEntity(date = today.toEpochDay(), kind = Exercise.Yoga, minutes = 30, kcal = 50.0, startedAt = 2))
        val now = settings.current()
        assertEquals(330.0, day().exerciseKcal)
        assertEquals(2000.0, now.goalKcalOn(today, day().exerciseKcal))
        assertEquals(2330.0, now.copy(exerciseCounts = true).goalKcalOn(today, day().exerciseKcal))
    }

    @Test
    fun `the last different workouts that were typed in are offered again`() = runBlocking {
        fun workout(kind: Exercise, minutes: Int, at: Long, source: String? = null) = ExerciseEntity(date = at, kind = kind, minutes = minutes, kcal = 100.0 + at, startedAt = at, source = source)
        listOf(
            workout(Exercise.Yoga, 20, 1), workout(Exercise.Swimming, 30, 2), workout(Exercise.Running, 30, 3), workout(Exercise.Running, 45, 4), workout(Exercise.Running, 30, 5),
            workout(Exercise.Walking, 60, 6, "Samsung Health"),
        ).forEach { body.saveExercise(it) }
        assertEquals(listOf(Triple(Exercise.Running, 30, 105.0), Triple(Exercise.Running, 45, 104.0), Triple(Exercise.Swimming, 30, 102.0)), day().earlierExercise.map { Triple(it.kind, it.minutes, it.kcal) })
    }

    @Test
    fun `exercise that is added on the day is taken out of the measured need`() = runBlocking {
        for (back in 0L..28L) weigh(80.0, today.minusDays(back))
        for (back in 1L..28L) {
            val date = today.minusDays(back)
            database.diary().insert(QuickCalories.entry("", Nutrients(2400.0, 0.0, 0.0, 0.0), date, mealId = 1))
            body.saveExercise(ExerciseEntity(date = date.toEpochDay(), kind = Exercise.Running, minutes = 30, kcal = 300.0, startedAt = back))
        }
        val need = body.observeNeed(today).first()
        assertEquals(2400, (need.need as EnergyNeed.Measured).kcal)
        assertEquals(2400, need.forGoal(settings.current())?.kcal)
        assertEquals(2100, need.forGoal(settings.current().copy(exerciseCounts = true))?.kcal)
    }

    @Test
    fun `exercise is averaged over the days that were measured`() = runBlocking {
        for (back in 0L..15L) weigh(80.0, today.minusDays(back))
        for (back in 1L..28L) {
            val date = today.minusDays(back)
            if (back <= 22) database.diary().insert(QuickCalories.entry("", Nutrients(2400.0, 0.0, 0.0, 0.0), date, mealId = 1))
            body.saveExercise(ExerciseEntity(date = date.toEpochDay(), kind = Exercise.Running, minutes = 30, kcal = if (back <= 15) 300.0 else 900.0, startedAt = back))
        }
        assertEquals(2100, body.observeNeed(today).first().forGoal(settings.current().copy(exerciseCounts = true))?.kcal)
    }

    @Test
    fun `a backup brings weight, water and exercise back`() = runBlocking {
        weigh(78.4)
        body.setWater(today, 1500)
        body.saveExercise(ExerciseEntity(date = today.toEpochDay(), kind = Exercise.Swimming, minutes = 40, kcal = 250.0, startedAt = 1))
        settings.update { it.copy(goalWeightKg = 75.0, weightUnit = WeightUnit.Stones, heightCm = 178.0, healthBody = true) }
        val before = day()
        val backup = Backup(database, settings, context.contentResolver)
        val saved = backup.export()
        body.deleteWeight(today.toEpochDay())
        body.setWater(today, 0)
        body.deleteExercise(before.exercise.single().id)
        settings.update { it.copy(goalWeightKg = null, weightUnit = WeightUnit.Kilograms, healthBody = false) }
        backup.import(saved)
        assertEquals(before, day())
        val now = settings.current()
        assertEquals(listOf(75.0, WeightUnit.Stones, 178.0), listOf(now.goalWeightKg, now.weightUnit, now.heightCm))
        assertTrue(!now.healthBody, "another phone's permission isn't this one's")
    }

    @Test
    fun `a diary from before weight was kept survives the update`() = runBlocking {
        val file = File(folder.root, "old.db")
        val schema = Json.parseToJsonElement(File("schemas/app.calcounter.data.db.DiaryDatabase/1.json").readText()).jsonObject.getValue("database").jsonObject
        BundledSQLiteDriver().open(file.path).use { old ->
            schema.getValue("entities").jsonArray.map { it.jsonObject }.forEach { table ->
                val create = listOf(table) + table["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
                create.forEach { old.execSQL(it.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table.getValue("tableName").jsonPrimitive.content)) }
            }
            schema.getValue("setupQueries").jsonArray.forEach { old.execSQL(it.jsonPrimitive.content) }
            old.execSQL("INSERT INTO meal_slot (id, name, kind, minuteOfDay) VALUES (7, 'Supper', 'Dinner', 1200)")
            old.execSQL("INSERT INTO suggestion (`trigger`, candidate, shown, taken) VALUES ('a', 'b', 3, 1)")
            old.execSQL("PRAGMA user_version = 1")
        }
        val updated = DiaryDatabase.create(context, file.path)
        try {
            assertEquals("Supper", updated.mealSlots().all().single().name)
            assertEquals(3, updated.suggestions().after("a").single().shown)
            updated.body().addWater(1, 250)
            assertEquals(250, updated.body().water(1)?.ml)
        } finally {
            updated.close()
        }
    }

    private fun weighed(app: String, kg: Double, at: Long) = WeightRecord(Instant.ofEpochMilli(at), null, Mass.kilograms(kg), FakeHealthConnect.from(app, "$app-$at"))

    private fun session(app: String, type: Int, start: Long, minutes: Long) =
        ExerciseSessionRecord(Instant.ofEpochMilli(start), null, Instant.ofEpochMilli(start) + Duration.ofMinutes(minutes), null, FakeHealthConnect.from(app, "$app-$start"), exerciseType = type)

    private val samsung = "com.sec.android.app.shealth"
    private val yesterday = today.minusDays(1)

    @Test
    fun `weigh-ins from scales come in, but never over one typed in here`() = runBlocking {
        settings.update { it.copy(healthBody = true) }
        weigh(78.0, today.minusDays(2))
        fake.records += listOf(
            weighed(samsung, 81.0, today.minusDays(2).at(7)), weighed(samsung, 79.2, yesterday.at(7)), weighed(samsung, 79.6, yesterday.at(21)),
            weighed(context.packageName, 55.0, today.minusDays(3).at(7)),
        )
        reader.read(evenIfJustRead = true)
        val all = body.observeWeighIns(today.minusDays(10), today).first()
        assertEquals(listOf(78.0 to null, 79.6 to "Samsung Health"), all.map { it.kg to it.source })
        fake.records.clear()
        reader.read(evenIfJustRead = true)
        assertEquals(listOf(78.0), body.observeWeighIns(today.minusDays(10), today).first().map { it.kg })
    }

    @Test
    fun `workouts come in once, with their energy on top of resting`() = runBlocking {
        settings.update { it.copy(healthExercise = true) }
        weigh(60.0, today.minusDays(4))
        body.saveExercise(ExerciseEntity(date = yesterday.toEpochDay(), kind = Exercise.Yoga, minutes = 20, kcal = 30.0, startedAt = yesterday.at(6)))
        fake.activeAndTotalKcalByApp[samsung] = null to 360.0
        fake.records += listOf(
            session(samsung, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, yesterday.at(18), 30),
            session("com.strava", ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, yesterday.at(18) + 20_000, 29),
            session("com.strava", ExerciseSessionRecord.EXERCISE_TYPE_YOGA, today.minusDays(2).at(9), 60),
        )
        repeat(2) { reader.read(evenIfJustRead = true) }
        val exercise = body.observeExercise(today.minusDays(5), today).first()
        assertEquals(listOf("Yoga, 60 min, Strava", "Yoga, 20 min, null", "Running, 30 min, Samsung Health"), exercise.map { "${it.kind.label}, ${it.minutes} min, ${it.source}" })
        // 360 in all, less what 60 kg burn in half an hour of rest; and yoga by the book.
        assertEquals(listOf(78.0, 30.0, 330.0), exercise.map { Math.round(it.kcal).toDouble() })
    }

    @Test
    fun `nothing is read unless it was switched on and allowed`() = runBlocking {
        fake.records += listOf(weighed(samsung, 80.0, yesterday.at(7)), session(samsung, ExerciseSessionRecord.EXERCISE_TYPE_WALKING, yesterday.at(12), 30))
        reader.read(evenIfJustRead = true)
        settings.update { it.copy(healthBody = true, healthExercise = true) }
        fake.granted = HealthLink.Meals.permissions
        reader.read(evenIfJustRead = true)
        assertTrue(body.observeWeighIns(today.minusDays(5), today).first().isEmpty() && body.observeExercise(today.minusDays(5), today).first().isEmpty())
    }

    @Test
    fun `losing one permission doesn't hold up the rest`() = runBlocking {
        settings.update { it.copy(healthBody = true, healthSync = true) }
        fake.granted = HealthLink.Body.permissions
        weigh(78.4)
        assertTrue(sync.writePending())
        assertEquals(1, fake.writtenByClientId.size)
        fake.granted = emptySet()
        weigh(78.2)
        assertTrue(sync.writePending())
        assertEquals(1, database.health().pending().size, "kept until Health Connect may be written to again")
    }

    @Test
    fun `weight and water are shared, and taken back when removed`() = runBlocking {
        settings.update { it.copy(healthBody = true) }
        weigh(78.4, yesterday)
        body.setWater(yesterday, 1750)
        assertTrue(sync.writePending())
        assertEquals(listOf(78.4), fake.writtenByClientId.values.filterIsInstance<WeightRecord>().map { it.weight.inKilograms })
        val water = fake.writtenByClientId.values.filterIsInstance<HydrationRecord>().single()
        assertEquals(1750.0, water.volume.inMilliliters, 1e-6)
        assertEquals(yesterday, water.startTime.atZone(ZoneId.systemDefault()).toLocalDate())
        assertEquals(yesterday, water.endTime.atZone(ZoneId.systemDefault()).toLocalDate())
        body.deleteWeight(yesterday.toEpochDay())
        body.setWater(yesterday, 0)
        assertTrue(sync.writePending())
        assertTrue(fake.writtenByClientId.isEmpty())
    }
}
