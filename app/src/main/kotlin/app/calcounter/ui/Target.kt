package app.calcounter.ui

import app.calcounter.AppContainer
import app.calcounter.data.DiaryRepository
import app.calcounter.data.Portion
import app.calcounter.data.SavedMealRepository.Companion.toItems
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.Serializable

/**
 * Where a chosen food goes: a meal in the diary, or the ingredients of a saved meal.
 *
 * @property mealId 0 picks the meal nearest the current time.
 * @property savedMealId 0 means the diary.
 */
@Serializable
data class Target(val date: Long, val mealId: Long = 0, val savedMealId: Long = 0) {
    val isDiary: Boolean get() = savedMealId == 0L
    val day: LocalDate get() = LocalDate.ofEpochDay(date)

    companion object {
        fun today(mealId: Long = 0) = Target(LocalDate.now().toEpochDay(), mealId)
    }
}

/** Resolves a [Target] and puts food there. */
class TargetWriter(private val app: AppContainer) {
    suspend fun meal(target: Target): MealSlotEntity? {
        if (!target.isDiary) return null
        val meals = app.diary.meals()
        return meals.find { it.id == target.mealId } ?: DiaryRepository.mealFor(meals, LocalTime.now())
    }

    suspend fun add(portion: Portion, target: Target) = add(portion.toEntry(target.day, meal(target)?.id ?: 0), target)

    /** Adds a copy of [entry]; its own date and meal are replaced by the target's. */
    suspend fun add(entry: DiaryEntryEntity, target: Target) = addAll(listOf(entry), target)

    /** Adds copies of [entries] together, with one message that takes them all back. */
    suspend fun addAll(entries: List<DiaryEntryEntity>, target: Target) {
        if (entries.isEmpty()) return
        val what = entries.singleOrNull()?.name ?: foods(entries.size)
        if (!target.isDiary) {
            app.savedMeals.addItems(target.savedMealId, entries.flatMap { it.toItems() })
            app.messages.show("Added $what")
            return
        }
        val meal = meal(target) ?: return
        val ids = log(entries, target.day, meal)
        val day = if (target.day == LocalDate.now()) "" else ", ${target.day.label()}"
        app.messages.show("Added $what to ${meal.name}$day", "Undo") { app.diary.deleteAll(ids, target.day) }
    }

    /** Puts copies of [entries] in the diary without a word. @return their ids, to take them back. */
    suspend fun log(entries: List<DiaryEntryEntity>, day: LocalDate, meal: MealSlotEntity): List<Long> {
        app.predictor.learn(day, meal.id, entries.map { it.foodKey })
        val now = System.currentTimeMillis()
        val ids = app.diary.addAll(entries.mapIndexed { index, entry -> entry.copy(id = 0, date = day.toEpochDay(), mealId = meal.id, loggedAt = now + index) })
        app.mealReader.forget()
        return ids
    }
}
