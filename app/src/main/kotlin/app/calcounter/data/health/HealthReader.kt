package app.calcounter.data.health

import android.content.Context
import android.content.pm.PackageManager
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.ExerciseEntity
import app.calcounter.data.db.WeighInEntity
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.Exercise
import app.calcounter.domain.RecordedWorkout
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.reflect.KClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Takes over weigh-ins and workouts from other apps. Health Connect only answers while this app is open, so what was read
 * is kept in the database, for the widget too.
 */
class HealthReader(
    private val context: Context,
    private val database: DiaryDatabase,
    private val settings: SettingsStore,
    private val onChanged: suspend () -> Unit,
    private val connection: HealthConnection = HealthConnection(context),
) {
    private val mutex = Mutex()
    private var lastTriedAt = 0L

    suspend fun read(evenIfJustRead: Boolean = false): Unit = mutex.withLock {
        val current = settings.current()
        if (!current.healthBody && !current.healthExercise) return
        val now = System.currentTimeMillis()
        if (!evenIfJustRead && now - lastTriedAt < PAUSE_MS) return
        lastTriedAt = now
        val client = connection.client() ?: return
        val granted = connection.granted()
        val zone = ZoneId.systemDefault()
        val from = firstDay(if (evenIfJustRead) 0 else current.lastHealthRead, zone)
        val range = TimeRangeFilter.between(from.atStartOfDay(zone).toInstant(), Instant.ofEpochMilli(now))
        try {
            val weights = if (current.healthBody && HealthPermission.getReadPermission(WeightRecord::class) in granted) weights(client, range, zone) else null
            val exercise = if (current.healthExercise && HealthLink.Exercise.isAllowed(granted)) exercise(client, range, granted, zone) else null
            val first = from.toEpochDay()
            val startedInRange = exercise?.filter { it.date >= first }
            database.body().replaceWhatOtherAppsRecorded(first, weights?.filter { it.date >= first }, startedInRange)
            settings.update { it.copy(lastHealthRead = now) }
            onChanged()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Remote, IO and rate-limit errors: what was read before stays, and the next visit tries again.
        }
    }

    /** Starts a little before the last time, because a watch hands over its workouts late. Health Connect gives out no older ones than a month. */
    private fun firstDay(lastRead: Long, zone: ZoneId): LocalDate {
        val longestAgo = LocalDate.now(zone).minusDays(DAYS_GIVEN_OUT)
        return maxOf(longestAgo, Instant.ofEpochMilli(lastRead).atZone(zone).toLocalDate().minusDays(DAYS_A_WATCH_IS_LATE))
    }

    private suspend fun weights(client: HealthConnectClient, range: TimeRangeFilter, zone: ZoneId): List<WeighInEntity> =
        client.all(WeightRecord::class, range).filter { it.metadata.dataOrigin.packageName != context.packageName }
            .groupBy { it.time.atZone(it.zoneOffset ?: zone).toLocalDate().toEpochDay() }
            .map { (day, records) -> records.maxBy { it.time }.let { WeighInEntity(day, it.weight.inKilograms, it.time.toEpochMilli(), appName(it.metadata.dataOrigin.packageName)) } }

    private suspend fun exercise(client: HealthConnectClient, range: TimeRangeFilter, granted: Set<String>, zone: ZoneId): List<ExerciseEntity> {
        val kg = database.body().latestWeight()?.kg ?: Exercise.KG_WHEN_UNKNOWN
        val energy = buildSet {
            if (HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) in granted) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            if (HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class) in granted) add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
        }
        val sessions = client.all(ExerciseSessionRecord::class, range).filter { it.endTime > it.startTime }
        val workouts = sessions.map { session ->
            val burned = if (energy.isEmpty()) null else client.aggregate(
                AggregateRequest(energy, TimeRangeFilter.between(session.startTime, session.endTime), setOf(session.metadata.dataOrigin)),
            )
            RecordedWorkout(
                session.metadata.id, session.metadata.dataOrigin.packageName, ExerciseTypes.of(session.exerciseType), session.startTime.toEpochMilli(), session.endTime.toEpochMilli(),
                burned?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories, burned?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)?.inKilocalories,
            )
        }
        return RecordedWorkout.withoutRepeats(workouts).map {
            ExerciseEntity(
                date = Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate().toEpochDay(), kind = it.kind, minutes = it.minutes.roundToInt().coerceAtLeast(1),
                kcal = it.extraKcal(kg), startedAt = it.startedAt, source = appName(it.source),
            )
        }
    }

    private suspend fun <T : Record> HealthConnectClient.all(type: KClass<T>, range: TimeRangeFilter): List<T> = buildList {
        var page: String? = null
        do {
            val response = readRecords(ReadRecordsRequest(type, range, pageToken = page))
            addAll(response.records)
            page = response.pageToken
        } while (page != null)
    }

    /** Android only tells an app the names of a few others. */
    private fun appName(packageName: String): String = KNOWN_APPS[packageName] ?: try {
        val packages = context.packageManager
        packages.getApplicationLabel(packages.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        "Health Connect"
    }

    private companion object {
        const val PAUSE_MS = 60_000L
        const val DAYS_GIVEN_OUT = 29L
        const val DAYS_A_WATCH_IS_LATE = 3L
        val KNOWN_APPS = mapOf(
            "com.sec.android.app.shealth" to "Samsung Health", "com.google.android.apps.fitness" to "Google Fit", "com.fitbit.FitbitMobile" to "Fitbit",
            "com.strava" to "Strava", "com.garmin.android.apps.connectmobile" to "Garmin Connect", "com.withings.wiscale2" to "Withings",
        )
    }
}

internal object ExerciseTypes {
    private val kinds = mapOf(
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING to Exercise.Walking,
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING to Exercise.Running,
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL to Exercise.Running,
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING to Exercise.Cycling,
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY to Exercise.ExerciseBike,
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING to Exercise.Strength,
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING to Exercise.Strength,
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL to Exercise.Swimming,
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER to Exercise.Swimming,
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA to Exercise.Yoga,
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING to Exercise.Hiit,
        ExerciseSessionRecord.EXERCISE_TYPE_SOCCER to Exercise.Football,
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING to Exercise.Hiking,
        ExerciseSessionRecord.EXERCISE_TYPE_SNOWSHOEING to Exercise.Hiking,
        ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL to Exercise.CrossTrainer,
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING to Exercise.Paddling,
        ExerciseSessionRecord.EXERCISE_TYPE_PADDLING to Exercise.Paddling,
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE to Exercise.RowingMachine,
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING to Exercise.Stairs,
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE to Exercise.StairMachine,
        ExerciseSessionRecord.EXERCISE_TYPE_BOOT_CAMP to Exercise.Circuits,
        ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS to Exercise.Bodyweight,
        ExerciseSessionRecord.EXERCISE_TYPE_GYMNASTICS to Exercise.Bodyweight,
        ExerciseSessionRecord.EXERCISE_TYPE_PILATES to Exercise.Pilates,
        ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING to Exercise.Stretching,
        ExerciseSessionRecord.EXERCISE_TYPE_EXERCISE_CLASS to Exercise.Aerobics,
        ExerciseSessionRecord.EXERCISE_TYPE_DANCING to Exercise.Dancing,
        ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON to Exercise.Badminton,
        ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL to Exercise.Basketball,
        ExerciseSessionRecord.EXERCISE_TYPE_BOXING to Exercise.Boxing,
        ExerciseSessionRecord.EXERCISE_TYPE_ROCK_CLIMBING to Exercise.Climbing,
        ExerciseSessionRecord.EXERCISE_TYPE_CRICKET to Exercise.Cricket,
        ExerciseSessionRecord.EXERCISE_TYPE_GOLF to Exercise.Golf,
        ExerciseSessionRecord.EXERCISE_TYPE_ICE_SKATING to Exercise.IceSkating,
        ExerciseSessionRecord.EXERCISE_TYPE_MARTIAL_ARTS to Exercise.MartialArts,
        ExerciseSessionRecord.EXERCISE_TYPE_RUGBY to Exercise.Rugby,
        ExerciseSessionRecord.EXERCISE_TYPE_SKIING to Exercise.Skiing,
        ExerciseSessionRecord.EXERCISE_TYPE_SNOWBOARDING to Exercise.Skiing,
        ExerciseSessionRecord.EXERCISE_TYPE_SQUASH to Exercise.Squash,
        ExerciseSessionRecord.EXERCISE_TYPE_RACQUETBALL to Exercise.Squash,
        ExerciseSessionRecord.EXERCISE_TYPE_SURFING to Exercise.Surfing,
        ExerciseSessionRecord.EXERCISE_TYPE_TABLE_TENNIS to Exercise.TableTennis,
        ExerciseSessionRecord.EXERCISE_TYPE_TENNIS to Exercise.Tennis,
        ExerciseSessionRecord.EXERCISE_TYPE_VOLLEYBALL to Exercise.Volleyball,
    )

    fun of(type: Int): Exercise = kinds[type] ?: Exercise.Other
}
