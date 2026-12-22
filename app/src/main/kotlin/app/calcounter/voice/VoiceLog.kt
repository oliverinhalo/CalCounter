package app.calcounter.voice

import app.calcounter.AppContainer
import app.calcounter.data.DiaryRepository
import app.calcounter.data.MealOffer
import app.calcounter.data.ReadItem
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.ExerciseEntity
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.Tracker
import app.calcounter.domain.SpokenMeal
import app.calcounter.domain.SpokenRequest
import app.calcounter.domain.total
import app.calcounter.ui.Target
import app.calcounter.ui.TargetWriter
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Where the foods in a spoken sentence go. */
data class Place(val foods: String, val meal: MealSlotEntity, val day: LocalDate)

/** Keeps the diary by what is said, whether to the phone's own speech input or to an assistant. */
class VoiceLog(private val app: AppContainer) {
    private val turn = Mutex()

    /** The last thing added this way, until it's taken back. */
    private var last: Logged? = null

    /**
     * Takes the command, the meal and the day out of [said].
     *
     * @param unsaid where it goes as far as nothing is said about that.
     * @return null without a meal to put it in.
     */
    suspend fun place(said: String, unsaid: Target = Target.today()): Place? {
        val meals = app.diary.meals()
        val spoken = SpokenMeal.read(said, LocalDate.now(), meals.map { it.name })
        return Place(spoken.foods, meals.called(spoken.meal, unsaid) ?: return null, spoken.day ?: unsaid.day)
    }

    /** @param name as in [SpokenMeal]; without one it's the meal of [unsaid], or else the one around now. */
    private fun List<MealSlotEntity>.called(name: String?, unsaid: Target = Target.today()): MealSlotEntity? {
        val kind = when (name) {
            SpokenMeal.BREAKFAST -> MealKind.Breakfast
            SpokenMeal.LUNCH -> MealKind.Lunch
            SpokenMeal.DINNER -> MealKind.Dinner
            SpokenMeal.SNACK -> MealKind.Snack
            else -> null
        }
        val now = LocalTime.now()
        return find { it.name == name } ?: DiaryRepository.mealFor(filter { it.kind == kind }, now) ?: find { it.id == unsaid.mealId } ?: DiaryRepository.mealFor(this, now)
    }

    /**
     * @param said what was heard, likeliest first. "Read apple" makes way for "red apple" further down.
     * @param unsaid the day when none is said.
     * @return null when it's about nothing that belongs in a diary.
     */
    suspend fun understand(said: List<String>, unsaid: LocalDate = LocalDate.now()): Understood? {
        val meals = app.diary.meals()
        val settings = app.settings.current()
        val names = meals.map { it.name }
        var best: Heard? = null
        for (sentence in said) {
            val spoken = SpokenMeal.read(sentence, LocalDate.now(), names)
            // After something that sounded like food, an "undo" further down is more likely udon.
            val request = if (best == null) SpokenRequest.of(spoken, names, settings.weightUnit, settings.glassMl) else null
            if (request != null && request !is SpokenRequest.WhatIsIn) answer(request, sentence, unsaid, meals, settings)?.let { return it }
            val foods = (request as? SpokenRequest.WhatIsIn)?.foods ?: spoken.foods
            val heard = Heard(sentence, app.mealReader.read(foods), meals.called(spoken.meal) ?: return null, spoken.day ?: unsaid, isQuestion = request is SpokenRequest.WhatIsIn)
            if (heard.isSure || heard.isQuestion && heard.hasFood) return heard
            if (best == null && heard.hasFood) best = heard
        }
        return best
    }

    /** @return null when it's to be read as food after all. */
    private suspend fun answer(request: SpokenRequest, said: String, unsaid: LocalDate, meals: List<MealSlotEntity>, settings: Settings): Understood? {
        // Nobody has weighed themselves tomorrow.
        fun until(day: LocalDate?) = minOf(day ?: unsaid, LocalDate.now())
        return when (request) {
            SpokenRequest.Undo -> Understood.Undo
            SpokenRequest.Nothing -> Understood.Nothing
            is SpokenRequest.WhatIsIn -> null
            is SpokenRequest.HowMuch -> soFar(request.day ?: unsaid)
            // Without a place of its own in the diary, water is a drink like any other.
            is SpokenRequest.Water -> if (Tracker.Water in settings.trackers) Asked(said, Change.Water(request.ml, until(request.day)), request.ml <= SURE_ML) else null
            is SpokenRequest.Weight -> {
                val day = until(request.day)
                val before = app.body.observeDay(day).first().weight
                Asked(said, Change.Weight(request.kg, day, before), before != null && abs(request.kg - before.kg) <= before.kg * SURE_WEIGHT_CHANGE)
            }
            is SpokenRequest.Workout -> {
                val day = until(request.day)
                Asked(said, Change.Workout(request.kind, request.minutes, request.kcal, day, app.body.observeDay(day).first().weight?.kg), request.minutes != null && request.minutes!! <= SURE_MINUTES)
            }
            is SpokenRequest.Repeat -> {
                val meal = meals.called(request.meal) ?: return null
                val day = request.day ?: unsaid
                val from = request.from
                val offer = if (from == null) app.diary.offer(meal.id, day) else MealOffer(meal.id, isUsual = false, from, app.diary.meal(from, meal.id)).takeIf { it.entries.isNotEmpty() }
                if (offer == null) return NothingToRepeat(meal, from)
                val isMore = app.diary.meal(day, meal.id).isNotEmpty()
                Asked(said, Change.Meal(offer, meal, day, isMore), !isMore && (from != null || offer.isUsual))
            }
        }
    }

    suspend fun soFar(day: LocalDate): DaySoFar {
        val entries = app.diary.observeDay(day).first()
        val meals = app.diary.meals().map { meal -> meal.name to entries.filter { it.mealId == meal.id }.sumOf { it.nutrients.kcal } }.filter { it.second > 0 }
        return DaySoFar(day, app.whatFits.left(day), entries.map { it.nutrients.toDomain() }.total(), meals, app.body.observeDay(day).first().waterMl)
    }

    suspend fun log(items: List<ReadItem>, meal: MealSlotEntity, day: LocalDate): LoggedWords = turn.withLock {
        val now = System.currentTimeMillis()
        put(items, items.mapNotNull { it.toEntry(day, meal.id, now) }, meal, day)
    }

    /** @param change complete: exercise with its minutes. */
    suspend fun make(change: Change): Logged = turn.withLock { change(change) }

    private suspend fun change(change: Change): Logged {
        val day = change.day
        val undo: suspend () -> Unit = when (change) {
            is Change.Meal -> return put(emptyList(), change.offer.entries, change.meal, day)
            is Change.Water -> {
                app.body.addWater(day, change.ml)
                suspend { app.body.addWater(day, -change.ml) }
            }
            is Change.Weight -> app.body.logWeight(day, change.kg)
            is Change.Workout -> {
                val id = app.body.saveExercise(ExerciseEntity(date = day.toEpochDay(), kind = change.kind, minutes = checkNotNull(change.minutes), kcal = change.kcal, startedAt = System.currentTimeMillis()))
                suspend { app.body.deleteExercise(id) }
            }
        }
        return LoggedChange(change, app.body.observeDay(day).first(), app.whatFits.left(day), undo).also { last = it }
    }

    private suspend fun put(items: List<ReadItem>, entries: List<DiaryEntryEntity>, meal: MealSlotEntity, day: LocalDate): LoggedWords {
        val ids = TargetWriter(app).log(entries, day, meal)
        return LoggedWords(items, entries, ids, meal, day, app.whatFits.left(day)).also { last = it }
    }

    suspend fun undo(logged: Logged) = turn.withLock { takeBack(logged) }

    /** @return what was taken back, or null when there is nothing. */
    suspend fun undoLast(): Logged? = turn.withLock { last?.also { takeBack(it) } }

    /** Puts back what was taken out with [undo]. */
    suspend fun redo(logged: Logged): Logged = turn.withLock {
        when (logged) {
            is LoggedWords -> put(logged.items, logged.entries, logged.meal, logged.day)
            is LoggedChange -> change(logged.change)
        }
    }

    private suspend fun takeBack(logged: Logged) {
        if (last == logged) last = null
        when (logged) {
            is LoggedWords -> app.diary.deleteAll(logged.ids, logged.day)
            is LoggedChange -> logged.undo()
        }
    }

    private companion object {
        // Beyond these it's more likely that a number was misheard.
        const val SURE_ML = 2_000
        const val SURE_MINUTES = 300
        const val SURE_WEIGHT_CHANGE = 0.05
    }
}
