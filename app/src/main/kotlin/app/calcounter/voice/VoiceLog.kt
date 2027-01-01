package app.calcounter.voice

import app.calcounter.AppContainer
import app.calcounter.data.DiaryRepository
import app.calcounter.data.OfferKind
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

data class PlacedFoods(val foods: String, val meal: MealSlotEntity, val day: LocalDate)

class VoiceLog(private val app: AppContainer) {
    private val turn = Mutex()

    private var lastLogged: Logged? = null

    suspend fun place(said: String, unlessSaid: Target = Target.today()): PlacedFoods? {
        val meals = app.diary.meals()
        val spoken = SpokenMeal.read(said, LocalDate.now(), meals.map { it.name })
        return PlacedFoods(spoken.foods, meals.called(spoken.meal, unlessSaid) ?: return null, spoken.day ?: unlessSaid.day)
    }

    private fun List<MealSlotEntity>.called(nameOrKind: String?, unlessSaid: Target = Target.today()): MealSlotEntity? {
        val kind = when (nameOrKind) {
            SpokenMeal.BREAKFAST -> MealKind.Breakfast
            SpokenMeal.LUNCH -> MealKind.Lunch
            SpokenMeal.DINNER -> MealKind.Dinner
            SpokenMeal.SNACK -> MealKind.Snack
            else -> null
        }
        val now = LocalTime.now()
        return find { it.name == nameOrKind } ?: DiaryRepository.nearestMeal(filter { it.kind == kind }, now) ?: find { it.id == unlessSaid.mealId } ?: DiaryRepository.nearestMeal(this, now)
    }

    /** "Read apple" makes way for "red apple" further down. */
    suspend fun understand(likeliestFirst: List<String>, dayUnlessSaid: LocalDate = LocalDate.now()): Understood? {
        val meals = app.diary.meals()
        val settings = app.settings.current()
        val names = meals.map { it.name }
        var best: Heard? = null
        for (sentence in likeliestFirst) {
            val spoken = SpokenMeal.read(sentence, LocalDate.now(), names)
            // After something that sounded like food, an "undo" further down is more likely udon.
            val request = if (best == null) SpokenRequest.of(spoken, names, settings.weightUnit, settings.glassMl) else null
            if (request != null && request !is SpokenRequest.WhatIsIn) answerUnlessFood(request, sentence, dayUnlessSaid, meals, settings)?.let { return it }
            val foods = (request as? SpokenRequest.WhatIsIn)?.foods ?: spoken.foods
            val heard = Heard(sentence, app.mealReader.read(foods), meals.called(spoken.meal) ?: return null, spoken.day ?: dayUnlessSaid, onlyAsksWhatIsInIt = request is SpokenRequest.WhatIsIn)
            if (heard.isSafeUnasked || heard.onlyAsksWhatIsInIt && heard.hasFood) return heard
            if (best == null && heard.hasFood) best = heard
        }
        return best
    }

    private suspend fun answerUnlessFood(request: SpokenRequest, said: String, dayUnlessSaid: LocalDate, meals: List<MealSlotEntity>, settings: Settings): Understood? {
        fun notInTheFuture(day: LocalDate?) = minOf(day ?: dayUnlessSaid, LocalDate.now())
        return when (request) {
            SpokenRequest.UndoLast -> Understood.UndoLast
            SpokenRequest.SaidByMistake -> Understood.SaidByMistake
            is SpokenRequest.WhatIsIn -> null
            is SpokenRequest.HowMuch -> soFar(request.day ?: dayUnlessSaid)
            is SpokenRequest.Water -> {
                val isADrinkLikeAnyOther = Tracker.Water !in settings.trackers
                if (isADrinkLikeAnyOther) null else Asked(said, Change.Water(request.ml, notInTheFuture(request.day)), request.ml <= SURE_ML)
            }
            is SpokenRequest.Weight -> {
                val day = notInTheFuture(request.day)
                val lastKnown = app.body.observeDay(day).first().latestWeight
                Asked(said, Change.Weight(request.kg, day, lastKnown), lastKnown != null && abs(request.kg - lastKnown.kg) <= lastKnown.kg * SURE_WEIGHT_CHANGE)
            }
            is SpokenRequest.Workout -> {
                val day = notInTheFuture(request.day)
                val workout = Change.Workout(request.kind, request.minutes, request.kcal, day, app.body.observeDay(day).first().latestWeight?.kg, request.distance)
                Asked(said, workout, !workout.needsMinutes && workout.likelyMinutes <= SURE_MINUTES)
            }
            is SpokenRequest.Remove -> {
                val day = request.day ?: dayUnlessSaid
                find(request, day, meals) ?: find(request.withoutDishes, day, meals) ?: NothingToRemove(request.withoutDishes.foods, day)
            }
            is SpokenRequest.Repeat -> {
                val meal = meals.called(request.meal) ?: return null
                val day = request.day ?: dayUnlessSaid
                val from = request.copyOf
                val offer = if (from == null) app.mealOffers.usualOrYesterdays(meal.id, day) else app.mealOffers.mealOf(from, meal.id)
                if (offer == null) return NothingToRepeat(meal, from)
                val mealHasFood = app.diary.entriesOf(day, meal.id).isNotEmpty()
                Asked(said, Change.Meal(offer, meal, day, mealHasFood), !mealHasFood && (from != null || offer.kind == OfferKind.Usual))
            }
        }
    }

    /** Each food as it was last logged, in the latest meal that has all of them. */
    private suspend fun find(request: SpokenRequest.Remove, day: LocalDate, meals: List<MealSlotEntity>): ToRemove? {
        val keys = request.foods.associateWith { food -> (app.mealReader.read(food).singleOrNull() as? ReadItem.Found)?.portion?.food?.key }
        val meal = request.meal?.let { meals.called(it) }
        val latestFirst = app.diary.observeDay(day).first().filter { meal == null || it.mealId == meal.id }.sortedWith(compareByDescending<DiaryEntryEntity> { it.loggedAt }.thenByDescending { it.id })
        return latestFirst.groupBy { it.mealId }.firstNotNullOfOrNull { (mealId, entries) ->
            val meant = request.foods.map { food -> entries.find { request.means(food, it.name) } ?: entries.find { it.foodKey == keys[food] } ?: return@firstNotNullOfOrNull null }
            meals.find { it.id == mealId }?.let { ToRemove(meant.distinct(), it, day) }
        }
    }

    suspend fun soFar(day: LocalDate): DaySoFar {
        val entries = app.diary.observeDay(day).first()
        val meals = app.diary.meals().map { meal -> meal.name to entries.filter { it.mealId == meal.id }.sumOf { it.nutrients.kcal } }.filter { it.second > 0 }
        return DaySoFar(day, app.whatFits.kcalLeft(day), entries.map { it.nutrients.toDomain() }.total(), meals, app.body.observeDay(day).first().waterMl)
    }

    suspend fun log(items: List<ReadItem>, meal: MealSlotEntity, day: LocalDate): LoggedFood = turn.withLock {
        val now = System.currentTimeMillis()
        put(items, items.mapNotNull { it.toEntry(day, meal.id, now) }, meal, day)
    }

    suspend fun make(change: Change): Logged = turn.withLock { change(change) }

    private suspend fun change(change: Change): Logged {
        val day = change.day
        val undo: suspend () -> Unit = when (change) {
            is Change.Meal -> return put(emptyList(), change.offer.entries, change.meal, day)
            is Change.Water -> {
                app.body.changeWater(day, change.ml)
                suspend { app.body.changeWater(day, -change.ml) }
            }
            is Change.Weight -> app.body.logWeight(day, change.kg)
            is Change.Workout -> {
                val id = app.body.saveExercise(ExerciseEntity(date = day.toEpochDay(), kind = change.kind, minutes = change.likelyMinutes, kcal = change.kcal, startedAt = System.currentTimeMillis()))
                suspend { app.body.deleteExercise(id) }
            }
        }
        return LoggedChange(change, app.body.observeDay(day).first(), app.whatFits.kcalLeft(day), undo).also { lastLogged = it }
    }

    private suspend fun put(items: List<ReadItem>, entries: List<DiaryEntryEntity>, meal: MealSlotEntity, day: LocalDate): LoggedFood {
        val ids = TargetWriter(app).logWithoutMessage(entries, day, meal)
        return LoggedFood(items, entries, ids, meal, day, app.whatFits.kcalLeft(day)).also { lastLogged = it }
    }

    suspend fun undo(logged: Logged) = turn.withLock { takeBack(logged) }

    suspend fun undoLast(): Logged? = turn.withLock { lastLogged?.also { takeBack(it) } }

    /** As if it had been the last thing logged, so that it can be put back. */
    suspend fun remove(found: ToRemove): LoggedFood = turn.withLock {
        app.diary.deleteAll(found.entries.map { it.id }, found.day)
        lastLogged = null
        LoggedFood(emptyList(), found.entries, emptyList(), found.meal, found.day, app.whatFits.kcalLeft(found.day))
    }

    suspend fun redo(logged: Logged): Logged = turn.withLock {
        when (logged) {
            is LoggedFood -> put(logged.items, logged.entries, logged.meal, logged.day)
            is LoggedChange -> change(logged.change)
        }
    }

    private suspend fun takeBack(logged: Logged) {
        if (lastLogged == logged) lastLogged = null
        when (logged) {
            is LoggedFood -> app.diary.deleteAll(logged.entryIds, logged.day)
            is LoggedChange -> logged.undo()
        }
    }

    private companion object {
        // Beyond these, a number was more likely misheard.
        const val SURE_ML = 2_000
        const val SURE_MINUTES = 300
        const val SURE_WEIGHT_CHANGE = 0.05
    }
}
