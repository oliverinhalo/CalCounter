package app.calcounter.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.grams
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
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.total
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class HealthStatus { Unavailable, NeedsPermission, Ready }

/**
 * Writes each meal's total to Health Connect, where Samsung Health and Google's health apps read it.
 *
 * Changed days are recorded in the same database as the diary, so nothing is lost if the app is closed or Health
 * Connect is busy: the worker keeps retrying until the day has been written. Each meal has a fixed client id, so
 * writing a day again replaces the earlier figures instead of adding duplicates.
 */
class HealthSync(
    private val context: Context,
    private val database: DiaryDatabase,
    private val settings: SettingsStore,
) {
    private val mutex = Mutex()

    val permissions: Set<String> = setOf(HealthPermission.getWritePermission(NutritionRecord::class))

    private fun client(): HealthConnectClient? =
        if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) HealthConnectClient.getOrCreate(context) else null

    suspend fun status(): HealthStatus {
        val client = client() ?: return HealthStatus.Unavailable
        val granted = try {
            client.permissionController.getGrantedPermissions()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Health Connect is a separate process that can be updating or restarting.
            emptySet()
        }
        return if (granted.containsAll(permissions)) HealthStatus.Ready else HealthStatus.NeedsPermission
    }

    /** Notes that [dates] changed and schedules a write a few seconds later, so a burst of edits is written once. */
    suspend fun onDaysChanged(dates: Collection<Long>) {
        if (dates.isEmpty() || !settings.current().healthSync) return
        val now = System.currentTimeMillis()
        database.health().mark(dates.distinct().map { HealthPendingEntity(it, now) })
        schedule()
    }

    /** Queues everything logged in the last [days] days, for when sync is first switched on. */
    suspend fun syncRecent(days: Long = 30) = onDaysChanged(database.diary().loggedDates(LocalDate.now().toEpochDay() - days))

    fun schedule() {
        val request = OneTimeWorkRequestBuilder<HealthSyncWorker>()
            .setInitialDelay(3, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request)
    }

    /** @return false when the write should be tried again later. */
    internal suspend fun writePending(): Boolean = mutex.withLock {
        if (!settings.current().healthSync) return true
        val client = client() ?: return true
        // Without permission the rows stay queued; opening Settings asks for it again.
        if (status() != HealthStatus.Ready) return true
        val slots = database.mealSlots().all()
        val today = LocalDate.now().toEpochDay()
        try {
            // Health Connect refuses records in the future; planned days are written once they arrive.
            database.health().pending().filter { it.date <= today }.forEach { pending ->
                writeDay(client, pending.date, slots, pending.changedAt)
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

    private suspend fun writeDay(client: HealthConnectClient, date: Long, slots: List<MealSlotEntity>, version: Long) {
        val byMeal = database.diary().day(date).groupBy { it.mealId }
        val records = slots.mapNotNull { slot -> byMeal[slot.id]?.let { record(date, slot, it, version) } }
        if (records.isNotEmpty()) client.insertRecords(records)
        val empty = slots.filter { it.id !in byMeal }.map { recordId(date, it.id) }
        if (empty.isNotEmpty()) client.deleteRecords(NutritionRecord::class, emptyList(), empty)
    }

    /** Removes the records of a meal the user has deleted from their set-up. */
    suspend fun forgetMeal(mealId: Long, dates: List<Long>) {
        if (dates.isEmpty() || status() != HealthStatus.Ready) return
        try {
            client()?.deleteRecords(NutritionRecord::class, emptyList(), dates.map { recordId(it, mealId) })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The meal's food has moved to another meal; a stale record is corrected when that day is next written.
        }
    }

    companion object {
        private const val WORK = "health-sync"

        internal fun recordId(date: Long, mealId: Long) = "calcounter-$date-$mealId"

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
                metadata = Metadata.manualEntry(
                    clientRecordId = recordId(date, slot.id),
                    clientRecordVersion = version,
                    device = Device(type = Device.TYPE_PHONE),
                ),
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

class HealthSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val sync = (applicationContext as CalCounterApp).container.healthSync
        return if (sync.writePending()) Result.success() else Result.retry()
    }
}
