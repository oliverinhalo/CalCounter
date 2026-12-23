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

data class SuggestedFood(val entry: DiaryEntryEntity, val mealsWithBoth: Int)

data class Suggestions(val date: LocalDate, val mealId: Long, val goesWith: DiaryEntryEntity, val foods: List<SuggestedFood>)

class FoodPredictor(private val database: DiaryDatabase, private val foods: FoodRepository, private val settings: SettingsStore) {
    @Volatile private var onScreen: Suggestions? = null

    suspend fun suggest(date: LocalDate, mealId: Long, inMealOldestFirst: List<DiaryEntryEntity>): Suggestions? = withContext(Dispatchers.Default) {
        val foodsInMeal = inMealOldestFirst.filter { !it.isQuick }
        val last = foodsInMeal.lastOrNull()
        val preferences = settings.current()
        if (last == null || !preferences.suggestFoods) return@withContext null.also { onScreen = null }
        val history = database.diary().eatenSince(date.toEpochDay() - REMEMBERED_DAYS).groupBy { it.date to it.mealId }
            .filterKeys { it != date.toEpochDay() to mealId }
            .map { (meal, items) -> PastMeal(meal.first, meal.second, items.filter { !QuickCalories.isQuick(it.foodKey) }.flatMap { withCooking(it.foodKey, it.name, it.cooking, setOf(AdditionRole.Sauce)) }) }
        val feedback = database.suggestions().after(last.foodKey).associate { it.candidate to SuggestionRecord(it.shown, it.taken) }
        val plate = foodsInMeal.flatMap { withCooking(it.foodKey, it.name, it.cooking, AdditionRole.entries.toSet()) }
        val likely = Pairings.predict(plate, mealId, date.toEpochDay(), history, feedback, CONSIDERED)
        val found = likely.mapNotNull { prediction ->
            val food = foods.get(prediction.key) ?: return@mapNotNull null
            val entry = foods.lastUse(food.key)?.let { foods.asTheyAreNow(listOf(it)).single() } ?: Portion.initial(food, preferences.preferredState).toEntry(date, mealId)
            SuggestedFood(entry, prediction.timesTogether)
        }.take(SHOWN)
        Suggestions(date, mealId, last, found).takeIf { found.isNotEmpty() }.also { onScreen = it }
    }

    suspend fun learnBeforeLogging(date: LocalDate, mealId: Long, foodKeys: List<String>) {
        val shown = onScreen?.takeIf { it.date == date && it.mealId == mealId } ?: return
        onScreen = null
        val offered = shown.foods.map { it.entry.foodKey }
        database.suggestions().record(shown.goesWith.foodKey, offered, foodKeys.firstOrNull { it in offered } ?: foodKeys.first())
    }

    private companion object {
        const val REMEMBERED_DAYS = 180
        const val CONSIDERED = 8
        const val SHOWN = 4

        /** The food itself comes last, because it is what was just added. */
        fun withCooking(key: String, name: String, cooking: CookingRecord?, roles: Set<AdditionRole>): List<PlateItem> =
            cooking?.additions.orEmpty().filter { it.role in roles }.map { PlateItem(it.key, it.name) } + PlateItem(key, name)
    }
}
