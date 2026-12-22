package app.calcounter.voice

import app.calcounter.AppContainer
import app.calcounter.data.DiaryRepository
import app.calcounter.data.ReadItem
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.domain.SpokenMeal
import app.calcounter.ui.Target
import app.calcounter.ui.TargetWriter
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Where the foods in a spoken sentence go. */
data class Place(val foods: String, val meal: MealSlotEntity, val day: LocalDate)

/** What a spoken sentence was taken to mean. */
data class Heard(val said: String, val items: List<ReadItem>, val meal: MealSlotEntity, val day: LocalDate) {
    /** Whether it can go in the diary without being looked at first. */
    val isSure: Boolean = items.isNotEmpty() && items.all { it is ReadItem.Calories || it is ReadItem.Found && it.isSure && !it.isGuess }
    val hasFood: Boolean = items.any { it !is ReadItem.Unknown }
}

/**
 * What was put in the diary.
 *
 * @property ids of the new entries, to take them back.
 * @property left the energy left for that day.
 */
data class LoggedWords(val items: List<ReadItem>, val entries: List<DiaryEntryEntity>, val ids: List<Long>, val meal: MealSlotEntity, val day: LocalDate, val left: Double) {
    val kcal: Double get() = entries.sumOf { it.nutrients.kcal }
}

/** Puts food in the diary by what is said, whether to the phone's own speech input or to an assistant. */
class VoiceLog(private val app: AppContainer) {
    private val turn = Mutex()

    /** The last thing added this way, until it's taken back. */
    private var last: LoggedWords? = null

    /**
     * Takes the command, the meal and the day out of [said].
     *
     * @param unsaid where it goes as far as nothing is said about that.
     * @return null without a meal to put it in.
     */
    suspend fun place(said: String, unsaid: Target = Target.today()): Place? {
        val meals = app.diary.meals()
        val spoken = SpokenMeal.read(said, LocalDate.now(), meals.map { it.name })
        val kind = when (spoken.meal) {
            SpokenMeal.BREAKFAST -> MealKind.Breakfast
            SpokenMeal.LUNCH -> MealKind.Lunch
            SpokenMeal.DINNER -> MealKind.Dinner
            SpokenMeal.SNACK -> MealKind.Snack
            else -> null
        }
        val now = LocalTime.now()
        val meal = meals.find { it.name == spoken.meal } ?: DiaryRepository.mealFor(meals.filter { it.kind == kind }, now) ?: meals.find { it.id == unsaid.mealId }
            ?: DiaryRepository.mealFor(meals, now) ?: return null
        return Place(spoken.foods, meal, spoken.day ?: unsaid.day)
    }

    /**
     * @param said what was heard, likeliest first. "Read apple" makes way for "red apple" further down.
     * @return null when there is no food in it.
     */
    suspend fun understand(said: List<String>): Heard? {
        var best: Heard? = null
        for (sentence in said) {
            val place = place(sentence) ?: return null
            val heard = Heard(sentence, app.mealReader.read(place.foods), place.meal, place.day)
            if (heard.isSure) return heard
            if (best == null && heard.hasFood) best = heard
        }
        return best
    }

    suspend fun log(items: List<ReadItem>, meal: MealSlotEntity, day: LocalDate): LoggedWords = turn.withLock {
        val now = System.currentTimeMillis()
        val entries = items.mapNotNull { it.toEntry(day, meal.id, now) }
        val ids = TargetWriter(app).log(entries, day, meal)
        LoggedWords(items, entries, ids, meal, day, app.whatFits.left(day)).also { last = it }
    }

    suspend fun undo(logged: LoggedWords) = turn.withLock { takeBack(logged) }

    /** @return what was taken back, or null when there is nothing. */
    suspend fun undoLast(): LoggedWords? = turn.withLock { last?.also { takeBack(it) } }

    private suspend fun takeBack(logged: LoggedWords) {
        if (last == logged) last = null
        app.diary.deleteAll(logged.ids, logged.day)
    }
}
