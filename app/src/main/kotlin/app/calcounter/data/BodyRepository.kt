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

/** @property earlierExercise what was typed in last, on any day, to do again. */
data class BodyDay(
    val waterMl: Int = 0, val exercise: List<ExerciseEntity> = emptyList(), val latestWeight: WeighInEntity? = null, val earlierExercise: List<ExerciseEntity> = emptyList(),
) {
    val exerciseKcal: Double get() = exercise.sumOf { it.kcal }
}

/** @property settledFrom see [EnergyNeed.settledFrom]. */
data class BodyNeed(val need: EnergyNeed, val exerciseKcalADay: Double, val settledFrom: Long?) {
    /** Exercise that is added to the goal on the day itself would otherwise count twice. */
    fun forGoal(settings: Settings): EnergyNeed.Measured? =
        (need as? EnergyNeed.Measured)?.let { if (settings.exerciseCounts) it.copy(kcal = (it.kcal - exerciseKcalADay).roundToInt()) else it }
}

class BodyRepository(database: DiaryDatabase, private val health: HealthSync, private val onChanged: suspend () -> Unit) {
    private val body = database.body()
    private val diary = database.diary()

    fun observeDay(date: LocalDate): Flow<BodyDay> = date.toEpochDay().let { day ->
        combine(body.observeWater(day, day), body.observeExercise(day, day), body.observeLatestWeightUpTo(day), body.observeLastOwnExercise(LOOKED_BACK_AT)) { water, exercise, weight, earlier ->
            BodyDay(water.firstOrNull()?.ml ?: 0, exercise, weight, earlier.distinctBy { it.kind to it.minutes }.take(TO_DO_AGAIN))
        }
    }

    fun observeWeighIns(from: LocalDate, to: LocalDate): Flow<List<WeighInEntity>> = body.observeWeighIns(from.toEpochDay(), to.toEpochDay())

    fun observeWater(from: LocalDate, to: LocalDate): Flow<List<WaterEntity>> = body.observeWater(from.toEpochDay(), to.toEpochDay())

    fun observeExercise(from: LocalDate, to: LocalDate): Flow<List<ExerciseEntity>> = body.observeExercise(from.toEpochDay(), to.toEpochDay())

    suspend fun latestWeight(): WeighInEntity? = body.latestWeight()

    fun observeNeed(today: LocalDate): Flow<BodyNeed> {
        val from = today.minusDays(EnergyNeed.WINDOW_DAYS.toLong())
        return combine(
            observeWeighIns(from, today), diary.observeTotals(today.toEpochDay() - EnergyNeed.DIARY_DAYS, today.toEpochDay()), observeExercise(from, today),
        ) { weighIns, totals, exercise ->
            val kcalByDay = totals.associate { it.date to it.kcal }
            val need = EnergyNeed.measure(weighIns.map { it.toDomain() }, kcalByDay, today.toEpochDay())
            BodyNeed(need, (need as? EnergyNeed.Measured)?.let { over -> exercise.filter { it.date in over.firstDay..over.lastDay }.sumOf { it.kcal } / over.days } ?: 0.0, EnergyNeed.settledFrom(kcalByDay))
        }
    }

    suspend fun weighIn(date: LocalDate): WeighInEntity? = body.weighIn(date.toEpochDay())

    suspend fun saveWeight(weighIn: WeighInEntity) {
        body.saveWeights(listOf(weighIn))
        changed(weighIn.date)
    }

    /** @return an undo that puts back what was known for that day. */
    suspend fun logWeight(date: LocalDate, kg: Double): suspend () -> Unit {
        val before = weighIn(date)
        val takenAt = if (date == LocalDate.now()) System.currentTimeMillis() else before?.takenAt ?: usualWeighingTime(date)
        saveWeight(WeighInEntity(date.toEpochDay(), kg, takenAt))
        return { if (before != null) saveWeight(before) else deleteWeight(date.toEpochDay()) }
    }

    private fun usualWeighingTime(date: LocalDate): Long = date.atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    suspend fun deleteWeight(date: Long) {
        body.deleteWeight(date)
        changed(date)
    }

    suspend fun changeWater(date: LocalDate, byMl: Int) {
        body.addWater(date.toEpochDay(), byMl)
        changed(date.toEpochDay())
    }

    suspend fun setWater(date: LocalDate, ml: Int) {
        body.saveWater(WaterEntity(date.toEpochDay(), ml))
        changed(date.toEpochDay())
    }

    suspend fun saveExercise(exercise: ExerciseEntity): Long = body.saveExercise(exercise).also { onChanged() }

    suspend fun deleteExercise(id: Long) {
        body.deleteExercise(id)
        onChanged()
    }

    private suspend fun changed(date: Long) = health.onDaysChanged(HealthLink.Body, listOf(date))

    private companion object {
        const val LOOKED_BACK_AT = 40
        const val TO_DO_AGAIN = 3
    }
}
