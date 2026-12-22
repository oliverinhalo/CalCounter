package app.calcounter.data

import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.ExerciseEntity
import app.calcounter.data.db.WaterEntity
import app.calcounter.data.db.WeighInEntity
import app.calcounter.data.health.HealthLink
import app.calcounter.data.health.HealthSync
import app.calcounter.data.settings.Settings
import app.calcounter.domain.EnergyNeed
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** What the diary knows about a day besides food. */
data class BodyDay(val waterMl: Int = 0, val exercise: List<ExerciseEntity> = emptyList(), /** Of that day, or else the latest before it. */ val weight: WeighInEntity? = null) {
    val exerciseKcal: Double get() = exercise.sumOf { it.kcal }
}

/** @property exerciseKcal logged on an average day, and part of [need]. */
data class BodyNeed(val need: EnergyNeed, val exerciseKcal: Double) {
    /** What a goal has to cover: exercise that is added on the day would otherwise count twice. */
    fun forGoal(settings: Settings): EnergyNeed.Measured? =
        (need as? EnergyNeed.Measured)?.let { if (settings.exerciseCounts) it.copy(kcal = (it.kcal - exerciseKcal).roundToInt()) else it }
}

/** Weight, water and exercise. Weight and water are also queued for Health Connect. */
class BodyRepository(database: DiaryDatabase, private val health: HealthSync, private val onChanged: suspend () -> Unit) {
    private val body = database.body()
    private val diary = database.diary()

    fun observeDay(date: LocalDate): Flow<BodyDay> = date.toEpochDay().let { day ->
        combine(body.observeWater(day, day), body.observeExercise(day, day), body.observeWeight(day)) { water, exercise, weight -> BodyDay(water.firstOrNull()?.ml ?: 0, exercise, weight) }
    }

    fun observeWeighIns(from: LocalDate, to: LocalDate): Flow<List<WeighInEntity>> = body.observeWeighIns(from.toEpochDay(), to.toEpochDay())

    fun observeWater(from: LocalDate, to: LocalDate): Flow<List<WaterEntity>> = body.observeWater(from.toEpochDay(), to.toEpochDay())

    fun observeExercise(from: LocalDate, to: LocalDate): Flow<List<ExerciseEntity>> = body.observeExercise(from.toEpochDay(), to.toEpochDay())

    suspend fun latestWeight(): WeighInEntity? = body.latestWeight()

    /** What the last four weeks of food and weight say about the energy used in a day. */
    fun observeNeed(today: LocalDate): Flow<BodyNeed> {
        val from = today.minusDays(EnergyNeed.WINDOW_DAYS.toLong())
        return combine(observeWeighIns(from, today), diary.observeTotals(from.toEpochDay(), today.toEpochDay()), observeExercise(from, today)) { weighIns, totals, exercise ->
            val need = EnergyNeed.measure(weighIns.map { it.toDomain() }, totals.associate { it.date to it.kcal }, today.toEpochDay())
            BodyNeed(need, (need as? EnergyNeed.Measured)?.let { over -> exercise.filter { it.date in over.first..over.last }.sumOf { it.kcal } / over.days } ?: 0.0)
        }
    }

    suspend fun weighIn(date: LocalDate): WeighInEntity? = body.weighIn(date.toEpochDay())

    suspend fun saveWeight(weighIn: WeighInEntity) {
        body.saveWeights(listOf(weighIn))
        changed(weighIn.date)
    }

    /** Logs a weight that was taken just now, or on an earlier day. @return what puts back whatever was known for that day. */
    suspend fun logWeight(date: LocalDate, kg: Double): suspend () -> Unit {
        val before = weighIn(date)
        // Without a time of its own, an earlier day gets the time when most people weigh themselves.
        val time = if (date == LocalDate.now()) System.currentTimeMillis() else before?.takenAt ?: date.atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        saveWeight(WeighInEntity(date.toEpochDay(), kg, time))
        return { if (before != null) saveWeight(before) else deleteWeight(date.toEpochDay()) }
    }

    suspend fun deleteWeight(date: Long) {
        body.deleteWeight(date)
        changed(date)
    }

    /** @param ml less than nothing takes some off again. */
    suspend fun addWater(date: LocalDate, ml: Int) {
        body.addWater(date.toEpochDay(), ml)
        changed(date.toEpochDay())
    }

    suspend fun setWater(date: LocalDate, ml: Int) {
        body.saveWater(WaterEntity(date.toEpochDay(), ml))
        changed(date.toEpochDay())
    }

    /** @return its id. */
    suspend fun saveExercise(exercise: ExerciseEntity): Long = body.saveExercise(exercise).also { onChanged() }

    suspend fun deleteExercise(id: Long) {
        body.deleteExercise(id)
        onChanged()
    }

    private suspend fun changed(date: Long) = health.onDaysChanged(HealthLink.Body, listOf(date))
}
