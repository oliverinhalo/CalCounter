package app.calcounter.data

import app.calcounter.data.db.CookingRecord
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.Pairings
import app.calcounter.domain.PastMeal
import app.calcounter.domain.PlateItem
import app.calcounter.domain.SuggestionRecord
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A food likely to be added next.
 *
 * @property entry what one tap logs: the same as last time, or a normal amount for a food that's new.
 * @property timesTogether how many meals in the last half year had both.
 */
data class SuggestedFood(val entry: DiaryEntryEntity, val timesTogether: Int)

/** What goes with the last food in a meal. */
data class Suggestions(val date: LocalDate, val mealId: Long, val after: DiaryEntryEntity, val foods: List<SuggestedFood>)

/** Looks at the diary to predict what is added next to a meal, and remembers which predictions were any good. */
class FoodPredictor(private val database: DiaryDatabase, private val foods: FoodRepository, private val settings: SettingsStore) {
    /** The suggestions on screen, until something is logged. */
    @Volatile private var showing: Suggestions? = null

    /** @param entries what is already in the meal, oldest first. */
    suspend fun suggest(date: LocalDate, mealId: Long, entries: List<DiaryEntryEntity>): Suggestions? = withContext(Dispatchers.Default) {
        // Calories without a food say nothing about what goes with what.
        val eaten = entries.filter { !it.isQuick }
        val last = eaten.lastOrNull()
        val preferences = settings.current()
        if (last == null || !preferences.suggestFoods) return@withContext null.also { showing = null }
        val history = database.diary().eatenSince(date.toEpochDay() - REMEMBERED_DAYS).groupBy { it.date to it.mealId }
            .filterKeys { it != date.toEpochDay() to mealId }
            .map { (meal, items) -> PastMeal(meal.first, meal.second, items.filter { !QuickCalories.isQuick(it.foodKey) }.flatMap { items(it.foodKey, it.name, it.cooking, setOf(AdditionRole.Sauce)) }) }
        val feedback = database.suggestions().after(last.foodKey).associate { it.candidate to SuggestionRecord(it.shown, it.taken) }
        val plate = eaten.flatMap { items(it.foodKey, it.name, it.cooking, AdditionRole.entries.toSet()) }
        val likely = Pairings.predict(plate, mealId, date.toEpochDay(), history, feedback, CONSIDERED)
        val found = likely.mapNotNull { prediction ->
            // Foods deleted since, and those only ever seen on a photo, can't be added again.
            val food = foods.get(prediction.key) ?: return@mapNotNull null
            val entry = foods.lastUse(food.key) ?: Portion.initial(food, preferences.preferredState).toEntry(date, mealId)
            SuggestedFood(entry, prediction.timesTogether)
        }.take(SHOWN)
        Suggestions(date, mealId, last, found).takeIf { found.isNotEmpty() }.also { showing = it }
    }

    /** Call before foods are logged, to learn whether one of the suggestions was among them. */
    suspend fun learn(date: LocalDate, mealId: Long, foodKeys: List<String>) {
        val shown = showing?.takeIf { it.date == date && it.mealId == mealId } ?: return
        showing = null
        val offered = shown.foods.map { it.entry.foodKey }
        database.suggestions().record(shown.after.foodKey, offered, foodKeys.firstOrNull { it in offered } ?: foodKeys.first())
    }

    private companion object {
        const val REMEMBERED_DAYS = 180
        const val CONSIDERED = 8
        const val SHOWN = 4

        /**
         * A food and what it was cooked with. All of that is on the plate already, but only the sauces are worth learning
         * from: the oil is taken care of when cooking. The food itself comes last, because it is what was just added.
         */
        fun items(key: String, name: String, cooking: CookingRecord?, roles: Set<AdditionRole>): List<PlateItem> =
            cooking?.additions.orEmpty().filter { it.role in roles }.map { PlateItem(it.key, it.name) } + PlateItem(key, name)
    }
}
