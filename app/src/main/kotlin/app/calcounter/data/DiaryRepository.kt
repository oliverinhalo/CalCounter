package app.calcounter.data

import app.calcounter.data.db.CookingRecord
import app.calcounter.data.db.DayTotal
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.db.toColumns
import app.calcounter.data.health.HealthSync
import app.calcounter.domain.CookedAs
import app.calcounter.domain.Cooking
import app.calcounter.domain.CookingGuide
import app.calcounter.domain.CookingPlan
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasureCatalog
import app.calcounter.domain.Nutrients
import app.calcounter.domain.StateKind
import app.calcounter.domain.TypicalServings
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow

/** An amount of a food, as chosen on the portion screen, with whatever was added while cooking it. */
data class Portion(val food: Food, val state: FoodState, val measure: Measure, val quantity: Double, val cooking: Cooking = Cooking()) {
    val grams: Double get() = quantity * measure.grams
    val rawGrams: Double get() = CookingGuide.uncookedGrams(state, grams)
    private val foodNutrients: Nutrients get() = state.per100.forGrams(grams)
    val nutrients: Nutrients get() = foodNutrients + cooking.nutrients

    fun toEntry(date: LocalDate, mealId: Long, now: Long = System.currentTimeMillis()) = DiaryEntryEntity(
        date = date.toEpochDay(), mealId = mealId, foodKey = food.key, name = food.name, brand = food.brand,
        stateLabel = state.label, stateKind = state.kind, provenance = state.provenance, isLiquid = food.isLiquid,
        grams = grams, quantity = quantity, measureId = measure.id, measureLabel = measure.label,
        nutrients = nutrients.toColumns(), loggedAt = now, cooking = CookingRecord.of(cooking, rawGrams, foodNutrients),
    )

    companion object {
        /** What to offer for a food that was never logged before: a normal helping, else one natural piece, else 100 g. */
        fun initial(food: Food, preferred: StateKind): Portion {
            val state = food.states.takeIf { food.hasCookingChoice }?.firstOrNull { it.kind == preferred } ?: food.defaultState
            val measures = MeasureCatalog.forFood(food, state)
            TypicalServings.of(food.key)?.let { typical ->
                val grams = food.convertGrams(typical.grams, food.state(typical.state), state)?.let(::toNearestFive) ?: typical.grams
                return Portion(food, state, measures.first(), grams)
            }
            val pieces = measures.filter { it.id.startsWith("piece:") }
            val natural = pieces.firstOrNull { it.label.startsWith("Medium") } ?: pieces.firstOrNull() ?: measures.firstOrNull { it.id == "serving" }
            return if (natural != null) Portion(food, state, natural, 1.0) else Portion(food, state, measures.first(), 100.0)
        }

        private fun toNearestFive(grams: Double): Double = if (grams < 20) Math.round(grams).toDouble() else Math.round(grams / 5) * 5.0
    }
}

/** The diary. Every change is also queued for Health Connect. */
class DiaryRepository(private val database: DiaryDatabase, private val health: HealthSync, private val onChanged: suspend () -> Unit) {
    private val diary = database.diary()

    fun observeDay(date: LocalDate): Flow<List<DiaryEntryEntity>> = diary.observeDay(date.toEpochDay())

    fun observeUsual(mealId: Long, limit: Int = 30): Flow<List<DiaryEntryEntity>> =
        diary.observeUsual(mealId, System.currentTimeMillis(), limit)

    fun observeTotals(from: LocalDate, to: LocalDate): Flow<List<DayTotal>> = diary.observeTotals(from.toEpochDay(), to.toEpochDay())

    suspend fun entry(id: Long): DiaryEntryEntity? = diary.entry(id)

    /** How foods of one kind were cooked before, newest first. */
    suspend fun cookedBefore(type: CookedAs): List<CookingPlan> =
        diary.lastCooked(REMEMBERED_COOKING).filter { CookedAs.byName(it.name) == type }.mapNotNull { it.cooking?.toPlan() }

    suspend fun add(entry: DiaryEntryEntity): Long = diary.insert(entry).also { changed(entry.date) }

    /** Undoes a deletion. A new id keeps the list from treating it as the row that was just swiped away. */
    suspend fun restore(entry: DiaryEntryEntity): Long = add(entry.copy(id = 0))

    suspend fun addAll(entries: List<DiaryEntryEntity>) {
        diary.insertAll(entries)
        changed(*entries.map { it.date }.toLongArray())
    }

    /** Logs the same thing again with one tap. */
    suspend fun repeat(entry: DiaryEntryEntity, date: LocalDate, mealId: Long): Long =
        add(entry.copy(id = 0, date = date.toEpochDay(), mealId = mealId, loggedAt = System.currentTimeMillis()))

    suspend fun update(entry: DiaryEntryEntity) {
        val before = diary.entry(entry.id)
        diary.update(entry)
        changed(*listOfNotNull(before?.date, entry.date).toLongArray())
    }

    suspend fun delete(entry: DiaryEntryEntity) {
        diary.delete(entry.id)
        changed(entry.date)
    }

    /** Copies a whole day, or one meal of it. @return how many entries were copied. */
    suspend fun copy(from: LocalDate, to: LocalDate, mealId: Long? = null): Int {
        val now = System.currentTimeMillis()
        val copies = diary.day(from.toEpochDay()).filter { mealId == null || it.mealId == mealId }
            .mapIndexed { index, entry -> entry.copy(id = 0, date = to.toEpochDay(), loggedAt = now + index) }
        if (copies.isNotEmpty()) addAll(copies)
        return copies.size
    }

    fun observeMeals(): Flow<List<MealSlotEntity>> = database.mealSlots().observe()

    suspend fun meals(): List<MealSlotEntity> = database.mealSlots().all()

    suspend fun saveMeal(slot: MealSlotEntity) = database.mealSlots().upsert(slot)

    /** Deletes a meal from the set-up, moving anything logged in it to the nearest remaining one. */
    suspend fun deleteMeal(slot: MealSlotEntity) {
        val target = meals().filter { it.id != slot.id }.minByOrNull { abs(it.minuteOfDay - slot.minuteOfDay) } ?: return
        val dates = diary.datesOfMeal(slot.id)
        diary.moveMeal(slot.id, target.id)
        database.mealSlots().delete(slot.id)
        health.forgetMeal(slot.id, dates)
        changed(*dates.toLongArray())
    }

    private suspend fun changed(vararg dates: Long) {
        health.onDaysChanged(dates.toList())
        onChanged()
    }

    companion object {
        private const val REMEMBERED_COOKING = 200

        /** The meal whose usual time is nearest, which is almost always the one being logged. */
        fun mealFor(meals: List<MealSlotEntity>, time: LocalTime): MealSlotEntity? =
            meals.minByOrNull { abs(it.minuteOfDay - time.toSecondOfDay() / 60) }
    }
}
