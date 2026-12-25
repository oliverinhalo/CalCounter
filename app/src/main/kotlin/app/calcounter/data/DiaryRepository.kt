package app.calcounter.data

import app.calcounter.data.db.CookingRecord
import app.calcounter.data.db.DayTotal
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.db.toColumns
import app.calcounter.data.health.HealthLink
import app.calcounter.data.health.HealthSync
import app.calcounter.domain.Cooking
import app.calcounter.domain.CookingGuide
import app.calcounter.domain.Counted
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasureCatalog
import app.calcounter.domain.Nutrients
import app.calcounter.domain.StateKind
import app.calcounter.domain.UsualHelping
import app.calcounter.domain.UsualMeals
import app.calcounter.domain.weighing
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow

data class Portion(val food: Food, val state: FoodState, val measure: Measure, val quantity: Double, val cooking: Cooking = Cooking()) {
    val grams: Double get() = quantity * measure.grams
    val knownGrams: Double? get() = grams.takeIf { food.isWeightKnown }
    val rawGrams: Double get() = CookingGuide.uncookedGrams(state, grams)
    private val foodNutrients: Nutrients get() = state.per100.forGrams(grams)
    val nutrients: Nutrients get() = foodNutrients + cooking.nutrients

    fun cookingRecord(): CookingRecord? = CookingRecord.of(cooking, rawGrams, foodNutrients)

    fun toEntry(date: LocalDate, mealId: Long, now: Long = System.currentTimeMillis()) = DiaryEntryEntity(
        date = date.toEpochDay(), mealId = mealId, foodKey = food.key, name = food.name, brand = food.brand,
        stateLabel = state.label, stateKind = state.kind, provenance = state.provenance, isLiquid = food.isLiquid,
        grams = knownGrams ?: 0.0, quantity = quantity, measureId = measure.id, measureLabel = measure.label,
        nutrients = nutrients.toColumns(), loggedAt = now, cooking = cookingRecord(),
    )

    companion object {
        /** For a food that was never logged before. */
        fun initial(food: Food, preferred: StateKind): Portion = initial(food, food.usualState(preferred))

        /** @param said the words that the food was found by. */
        fun initial(food: Food, state: FoodState, said: String? = null): Portion =
            UsualHelping.of(food, state, MeasureCatalog.forFood(food, state), said).let { Portion(food, state, it.measure, it.quantity) }

        /** As much as before. The [grams] are for when the food no longer has that measure, and 0 if nobody knew them. */
        fun again(food: Food, state: FoodState, measures: List<Measure>, measureId: String, quantity: Double, grams: Double): Portion {
            val counted = measures.find { it.id == measureId }?.let { Counted(it, quantity) } ?: measures.takeIf { grams > 0 }?.weighing(grams)
            return if (counted != null) Portion(food, state, counted.measure, counted.quantity) else initial(food, state)
        }
    }
}

data class MealOffer(val mealId: Long, val isUsual: Boolean, val date: LocalDate, val entries: List<DiaryEntryEntity>) {
    val kcal: Double = entries.sumOf { it.nutrients.kcal }
}

/** @property asTheyAreNow gives entries that are logged once more the figures their food has by now. */
class DiaryRepository(
    private val database: DiaryDatabase, private val health: HealthSync, private val asTheyAreNow: suspend (List<DiaryEntryEntity>) -> List<DiaryEntryEntity>,
    private val onChanged: suspend () -> Unit,
) {
    private val diary = database.diary()

    fun observeDay(date: LocalDate): Flow<List<DiaryEntryEntity>> = diary.observeDay(date.toEpochDay())

    fun observeUsual(mealId: Long, limit: Int = 30): Flow<List<DiaryEntryEntity>> =
        diary.observeUsual(mealId, System.currentTimeMillis(), limit)

    fun observeTotals(from: LocalDate, to: LocalDate): Flow<List<DayTotal>> = diary.observeTotals(from.toEpochDay(), to.toEpochDay())

    suspend fun entry(id: Long): DiaryEntryEntity? = diary.entry(id)

    suspend fun add(entry: DiaryEntryEntity): Long = diary.insert(entry).also { changed(entry.date) }

    /** The new id keeps the list from treating it as the row that was just swiped away. */
    suspend fun undoDelete(entry: DiaryEntryEntity): Long = add(entry.copy(id = 0))

    suspend fun addAll(entries: List<DiaryEntryEntity>): List<Long> {
        if (entries.isEmpty()) return emptyList()
        return diary.insertAll(entries).also { changed(*entries.map { it.date }.distinct().toLongArray()) }
    }

    suspend fun logAgain(entry: DiaryEntryEntity, date: LocalDate, mealId: Long): Long =
        copy(listOf(entry.copy(date = date.toEpochDay(), mealId = mealId))).single()

    /** @param placed with the day and meal that the copies go to. */
    suspend fun copy(placed: List<DiaryEntryEntity>): List<Long> {
        val now = System.currentTimeMillis()
        return addAll(asTheyAreNow(placed).mapIndexed { index, entry -> entry.copy(id = 0, loggedAt = now + index) })
    }

    suspend fun update(entry: DiaryEntryEntity) {
        val before = diary.entry(entry.id)
        diary.update(entry)
        changed(*listOfNotNull(before?.date, entry.date).toLongArray())
    }

    suspend fun updateAll(entries: List<DiaryEntryEntity>) {
        val before = entries.mapNotNull { diary.entry(it.id)?.date }
        diary.updateAll(entries)
        changed(*(before + entries.map { it.date }).distinct().toLongArray())
    }

    suspend fun delete(entry: DiaryEntryEntity) {
        diary.delete(entry.id)
        changed(entry.date)
    }

    /** The new ones stand where the old one stood. */
    suspend fun replace(entry: DiaryEntryEntity, by: List<DiaryEntryEntity>): List<Long> {
        val ids = diary.replace(entry.id, by.map { it.copy(id = 0, date = entry.date, mealId = entry.mealId, loggedAt = entry.loggedAt) })
        changed(entry.date)
        return ids
    }

    suspend fun deleteAll(ids: List<Long>, ofDate: LocalDate) {
        diary.deleteAll(ids)
        changed(ofDate.toEpochDay())
    }

    suspend fun usualMealOrYesterdays(mealId: Long, date: LocalDate): MealOffer? {
        val meals = diary.pastMeals(mealId, date.toEpochDay() - REMEMBERED_MEALS_DAYS, date.toEpochDay()).groupBy { it.date }.values.toList()
        val usual = UsualMeals.mostTypical(meals.map { meal -> meal.map { it.foodKey }.toSet() })?.let { meals[it] }
        val chosen = usual ?: meals.firstOrNull()?.takeIf { it.first().date == date.toEpochDay() - 1 } ?: return null
        return MealOffer(mealId, usual != null, LocalDate.ofEpochDay(chosen.first().date), asTheyAreNow(chosen))
    }

    suspend fun mealOf(date: LocalDate, mealId: Long): MealOffer? =
        entriesOf(date, mealId).takeIf { it.isNotEmpty() }?.let { MealOffer(mealId, isUsual = false, date, asTheyAreNow(it)) }

    /** In minutes after midnight. Days that were filled in later say nothing about when a meal gets logged. */
    suspend fun minutesLoggedAt(mealId: Long, before: LocalDate): List<Int> =
        diary.mealLogged(mealId, before.toEpochDay() - REMEMBERED_TIMES_DAYS, before.toEpochDay()).mapNotNull { (date, at) ->
            val moment = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
            val wasLoggedThatDay = moment.toLocalDate().toEpochDay() == date
            if (wasLoggedThatDay) moment.toLocalTime().toSecondOfDay() / 60 else null
        }

    suspend fun copyDay(from: LocalDate, to: LocalDate, onlyMealId: Long? = null): List<Long> =
        copy(diary.day(from.toEpochDay()).filter { onlyMealId == null || it.mealId == onlyMealId }.map { it.copy(date = to.toEpochDay()) })

    suspend fun timesLogged(foodKey: String): Int = diary.timesLogged(foodKey)

    /** @return the entries as they were before, for an undo with [updateAll]. */
    suspend fun correctAllOf(foodKey: String): List<DiaryEntryEntity> {
        val before = diary.entriesWith(foodKey)
        updateAll(asTheyAreNow(before))
        return before
    }

    suspend fun entriesOf(date: LocalDate, mealId: Long): List<DiaryEntryEntity> = diary.day(date.toEpochDay()).filter { it.mealId == mealId }

    fun observeMeals(): Flow<List<MealSlotEntity>> = database.mealSlots().observe()

    suspend fun meals(): List<MealSlotEntity> = database.mealSlots().all()

    suspend fun saveMeal(slot: MealSlotEntity) = database.mealSlots().upsert(slot)

    suspend fun deleteMealMovingItsEntries(slot: MealSlotEntity) {
        val nearest = meals().filter { it.id != slot.id }.minByOrNull { abs(it.minuteOfDay - slot.minuteOfDay) } ?: return
        val dates = diary.datesOfMeal(slot.id)
        diary.moveMeal(slot.id, nearest.id)
        database.mealSlots().delete(slot.id)
        health.deleteRecordsOfMeal(slot.id, dates)
        changed(*dates.toLongArray())
    }

    private suspend fun changed(vararg dates: Long) {
        health.onDaysChanged(HealthLink.Meals, dates.toList())
        onChanged()
    }

    companion object {
        private const val REMEMBERED_MEALS_DAYS = 60
        private const val REMEMBERED_TIMES_DAYS = 28

        fun nearestMeal(meals: List<MealSlotEntity>, time: LocalTime): MealSlotEntity? =
            meals.minByOrNull { abs(it.minuteOfDay - time.toSecondOfDay() / 60) }
    }
}
