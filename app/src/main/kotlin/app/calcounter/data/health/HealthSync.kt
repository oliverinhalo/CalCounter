package app.calcounter.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.grams
import androidx.health.connect.client.units.kilograms
import androidx.health.connect.client.units.milliliters
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.calcounter.CalCounterApp
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.HealthPendingEntity
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.db.WaterEntity
import app.calcounter.data.db.WeighInEntity
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.total
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Writes each meal's total, and the day's weight and water, to Health Connect, where Samsung Health and Google's health
 * apps read them.
 *
 * Changed days are recorded in the same database as the diary, so nothing is lost if the app is closed or Health
 * Connect is busy: the worker keeps retrying until the day has been written. Everything has a fixed client id, so
 * writing a day again replaces the earlier figures instead of adding duplicates.
 */
class HealthSync(
    private val context: Context,
    private val database: DiaryDatabase,
    private val settings: SettingsStore,
    private val connection: HealthConnection = HealthConnection(context),
) {
    private val mutex = Mutex()

    /** Notes that something in [link] changed on [dates] and schedules a write a few seconds later, so a burst of edits is written once. */
    suspend fun onDaysChanged(link: HealthLink, dates: Collection<Long>) {
        if (dates.isEmpty() || !settings.current().isOn(link)) return
        val now = System.currentTimeMillis()
        database.health().mark(dates.distinct().map { HealthPendingEntity(it, now) })
        schedule()
    }

    /** Queues the last [days] days, for when sharing is first switched on. */
    suspend fun syncRecent(link: HealthLink, days: Long = 30) {
        val from = LocalDate.now().toEpochDay() - days
        onDaysChanged(link, if (link == HealthLink.Meals) database.diary().loggedDates(from) else database.body().ownDates(from))
    }

    fun schedule() {
        val request = OneTimeWorkRequestBuilder<HealthSyncWorker>()
            .setInitialDelay(3, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request)
    }

    /** @return false when the write should be tried again later. */
    internal suspend fun writePending(): Boolean = mutex.withLock {
        val current = settings.current()
        val client = connection.client() ?: return true
        val granted = connection.granted()
        // With no permission at all the rows stay queued. One that is given back later comes with a month of its own to write.
        val shared = HealthLink.entries.filter { it != HealthLink.Exercise && current.isOn(it) && it.isAllowed(granted) }
        if (shared.isEmpty()) return true
        val slots = database.mealSlots().all()
        val today = LocalDate.now().toEpochDay()
        try {
            // Health Connect refuses records in the future; planned days are written once they arrive.
            database.health().pending().filter { it.date <= today }.forEach { pending ->
                if (HealthLink.Meals in shared) writeMeals(client, pending.date, slots, pending.changedAt)
                if (HealthLink.Body in shared) writeBody(client, pending.date, granted, pending.changedAt)
                database.health().clear(pending.date, pending.changedAt)
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Remote, IO and rate-limit errors are all worth retrying, and none may crash the app.
            false
        }
    }

    private suspend fun writeMeals(client: HealthConnectClient, date: Long, slots: List<MealSlotEntity>, version: Long) {
        val byMeal = database.diary().day(date).groupBy { it.mealId }
        val records = slots.mapNotNull { slot -> byMeal[slot.id]?.let { record(date, slot, it, version) } }
        if (records.isNotEmpty()) client.insertRecords(records)
        val empty = slots.filter { it.id !in byMeal }.map { recordId(date, it.id) }
        if (empty.isNotEmpty()) client.deleteRecords(NutritionRecord::class, emptyList(), empty)
    }

    private suspend fun writeBody(client: HealthConnectClient, date: Long, granted: Set<String>, version: Long) {
        if (HealthPermission.getWritePermission(WeightRecord::class) in granted) {
            // A weigh-in that came from another app is already there.
            val weighIn = database.body().weighIn(date)?.takeIf { it.source == null }
            if (weighIn != null) client.insertRecords(listOf(record(weighIn, version))) else client.deleteRecords(WeightRecord::class, emptyList(), listOf(weightId(date)))
        }
        if (HealthPermission.getWritePermission(HydrationRecord::class) in granted) {
            val water = database.body().water(date)?.takeIf { it.ml > 0 }
            if (water != null) client.insertRecords(listOf(record(water, version))) else client.deleteRecords(HydrationRecord::class, emptyList(), listOf(waterId(date)))
        }
    }

    /** Removes the records of a meal the user has deleted from their set-up. */
    suspend fun forgetMeal(mealId: Long, dates: List<Long>) {
        if (dates.isEmpty() || !HealthLink.Meals.isAllowed(connection.granted())) return
        try {
            connection.client()?.deleteRecords(NutritionRecord::class, emptyList(), dates.map { recordId(it, mealId) })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The meal's food has moved to another meal; a stale record is corrected when that day is next written.
        }
    }

    companion object {
        private const val WORK = "health-sync"

        internal fun recordId(date: Long, mealId: Long) = "calcounter-$date-$mealId"

        internal fun weightId(date: Long) = "calcounter-weight-$date"

        internal fun waterId(date: Long) = "calcounter-water-$date"

        private fun metadata(id: String, version: Long) =
            Metadata.manualEntry(clientRecordId = id, clientRecordVersion = version, device = Device(type = Device.TYPE_PHONE))

        /** Never later than now: Health Connect refuses that, which a clock set back would otherwise cause. */
        internal fun record(weighIn: WeighInEntity, version: Long, zone: ZoneId = ZoneId.systemDefault(), now: Instant = Instant.now()): WeightRecord {
            val time = minOf(Instant.ofEpochMilli(weighIn.takenAt), now)
            return WeightRecord(time, zone.rules.getOffset(time), weighIn.kg.kilograms, metadata(weightId(weighIn.date), version))
        }

        /** One record for the whole day, because only the day's total is kept. */
        internal fun record(water: WaterEntity, version: Long, zone: ZoneId = ZoneId.systemDefault(), now: Instant = Instant.now()): HydrationRecord {
            val day = LocalDate.ofEpochDay(water.date)
            val start = day.atStartOfDay(zone).toInstant()
            val end = minOf(day.plusDays(1).atStartOfDay(zone).toInstant().minusMillis(1), now).coerceAtLeast(start.plusMillis(1))
            return HydrationRecord(start, zone.rules.getOffset(start), end, zone.rules.getOffset(end), water.ml.milliliters, metadata(waterId(water.date), version))
        }

        internal fun record(
            date: Long,
            slot: MealSlotEntity,
            entries: List<DiaryEntryEntity>,
            version: Long,
            zone: ZoneId = ZoneId.systemDefault(),
            now: Instant = Instant.now(),
        ): NutritionRecord {
            val planned = LocalDate.ofEpochDay(date).atStartOfDay(zone).plusMinutes(slot.minuteOfDay.toLong()).toInstant()
            val end = minOf(planned.plusSeconds(20 * 60), now)
            val start = minOf(planned, end.minusSeconds(60))
            val sum = entries.map { it.nutrients.toDomain() }.total()
            return NutritionRecord(
                startTime = start,
                startZoneOffset = zone.rules.getOffset(start),
                endTime = end,
                endZoneOffset = zone.rules.getOffset(end),
                metadata = metadata(recordId(date, slot.id), version),
                name = slot.name,
                mealType = when (slot.kind) {
                    MealKind.Breakfast -> MealType.MEAL_TYPE_BREAKFAST
                    MealKind.Lunch -> MealType.MEAL_TYPE_LUNCH
                    MealKind.Dinner -> MealType.MEAL_TYPE_DINNER
                    MealKind.Snack -> MealType.MEAL_TYPE_SNACK
                },
                energy = Energy.kilocalories(sum.kcal),
                protein = sum.protein.grams,
                totalCarbohydrate = sum.carbs.grams,
                totalFat = sum.fat.grams,
                sugar = sum.sugar?.grams,
                saturatedFat = sum.saturates?.grams,
                dietaryFiber = sum.fibre?.grams,
                // Labels state salt; Health Connect stores sodium.
                sodium = sum.salt?.div(2.5)?.grams,
            )
        }
    }
}

fun Settings.isOn(link: HealthLink): Boolean = when (link) {
    HealthLink.Meals -> healthSync
    HealthLink.Body -> healthBody
    HealthLink.Exercise -> healthExercise
}

fun Settings.with(link: HealthLink, on: Boolean): Settings = when (link) {
    HealthLink.Meals -> copy(healthSync = on)
    HealthLink.Body -> copy(healthBody = on)
    HealthLink.Exercise -> copy(healthExercise = on)
}

class HealthSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val sync = (applicationContext as CalCounterApp).container.healthSync
        return if (sync.writePending()) Result.success() else Result.retry()
    }
}
