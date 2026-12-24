package app.calcounter.ui.body

import app.calcounter.AppContainer
import app.calcounter.data.db.ExerciseEntity
import app.calcounter.data.db.WeighInEntity
import app.calcounter.domain.WeightUnit
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class BodyLog(private val app: AppContainer, private val scope: CoroutineScope) {
    private val body = app.body

    fun addWater(date: LocalDate, ml: Int) {
        scope.launch {
            body.changeWater(date, ml)
            app.messages.show("Added $ml ml of water", "Undo") { body.changeWater(date, -ml) }
        }
    }

    fun saveWater(date: LocalDate, water: WaterPlan) {
        scope.launch {
            body.setWater(date, water.drunkMl)
            app.settings.update { it.copy(waterGoalMl = water.goalMl, glassMl = water.glassMl) }
        }
    }

    fun saveWeight(date: LocalDate, kg: Double) {
        scope.launch {
            val undo = body.logWeight(date, kg)
            app.messages.show("Logged ${app.settings.current().weightUnit.text(kg)}", "Undo", undo)
        }
    }

    fun deleteWeight(weighIn: WeighInEntity) {
        scope.launch {
            body.deleteWeight(weighIn.date)
            app.messages.show("Removed ${app.settings.current().weightUnit.text(weighIn.kg)}", "Undo") { body.saveWeight(weighIn) }
        }
    }

    fun saveExercise(exercise: ExerciseEntity) {
        scope.launch {
            val id = body.saveExercise(exercise)
            if (exercise.id == 0L) app.messages.show("Added ${exercise.kind.inSentence}, ${exercise.minutes} min", "Undo") { body.deleteExercise(id) }
        }
    }

    fun deleteExercise(exercise: ExerciseEntity) {
        scope.launch {
            body.deleteExercise(exercise.id)
            app.messages.show("Removed ${exercise.kind.inSentence}", "Undo") { body.saveExercise(exercise) }
        }
    }

    fun setExerciseCounts(on: Boolean) {
        scope.launch { app.settings.update { it.copy(exerciseCounts = on) } }
    }

    fun setWeightUnit(unit: WeightUnit) {
        scope.launch { app.settings.update { it.copy(weightUnit = unit) } }
    }

    fun setGoalWeight(kg: Double?) {
        scope.launch { app.settings.update { it.copy(goalWeightKg = kg) } }
    }

    fun actions() = BodyActions(::addWater, ::saveWater, ::saveWeight, ::deleteWeight, ::saveExercise, ::deleteExercise, ::setExerciseCounts, ::setWeightUnit, ::setGoalWeight)
}

data class BodyActions(
    val addWater: (LocalDate, Int) -> Unit = { _, _ -> },
    val saveWater: (LocalDate, WaterPlan) -> Unit = { _, _ -> },
    val saveWeight: (LocalDate, Double) -> Unit = { _, _ -> },
    val deleteWeight: (WeighInEntity) -> Unit = {},
    val saveExercise: (ExerciseEntity) -> Unit = {},
    val deleteExercise: (ExerciseEntity) -> Unit = {},
    val setExerciseCounts: (Boolean) -> Unit = {},
    val setWeightUnit: (WeightUnit) -> Unit = {},
    val setGoalWeight: (Double?) -> Unit = {},
)
