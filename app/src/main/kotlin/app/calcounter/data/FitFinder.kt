package app.calcounter.data

import app.calcounter.data.Portion.Companion.initial
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.IdeasForNewDiaries
import app.calcounter.domain.WhatFits
import app.calcounter.domain.WhatFits.Dish
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext

/**
 * What still fits one meal.
 *
 * @property budget the part of [kcalLeftToday] that this meal can have, when the rest is kept for the [mealsToCome].
 * @property ideas other foods, while the diary has too little to go by.
 */
data class Fits(
    val day: LocalDate, val meal: MealSlotEntity, val kcalLeftToday: Double, val budget: Double, val missingProtein: Double, val mealsToCome: List<MealSlotEntity>,
    val sameMealBefore: List<MealOffer>, val usualFoods: List<DiaryEntryEntity>, val ideas: List<DiaryEntryEntity>,
) {
    val isUsedUp: Boolean get() = WhatFits.isUsedUp(kcalLeftToday)
}

class FitFinder(
    private val database: DiaryDatabase, private val foods: FoodRepository, private val savedMeals: SavedMealRepository, private val settings: SettingsStore,
    private val now: () -> LocalDateTime = LocalDateTime::now,
) {
    private val diary = database.diary()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(day: LocalDate, mealId: Long): Flow<Fits?> = observe(day).mapLatest { state -> state.slots.find { it.id == mealId }?.let { find(state, it, now()) } }

    suspend fun kcalLeft(day: LocalDate): Double = observe(day).first().kcalLeft

    private fun observe(day: LocalDate): Flow<Day> = combine(
        diary.observeDay(day.toEpochDay()), database.body().observeExercise(day.toEpochDay(), day.toEpochDay()), settings.settings, database.mealSlots().observe(),
    ) { entries, exercise, preferences, slots -> Day(day, entries, exercise.sumOf { it.kcal }, preferences, slots) }

    private class Day(val date: LocalDate, val entries: List<DiaryEntryEntity>, val exerciseKcal: Double, val settings: Settings, val slots: List<MealSlotEntity>) {
        val kcalLeft: Double get() = settings.goalKcalOn(date, exerciseKcal) - entries.sumOf { it.nutrients.kcal }
    }

    private suspend fun find(day: Day, meal: MealSlotEntity, now: LocalDateTime): Fits = withContext(Dispatchers.Default) {
        val date = day.date.toEpochDay()
        val past = diary.between(date - REMEMBERED_DAYS, date)
        val goals = day.settings.goalsOn(day.date)
        val left = day.kcalLeft
        val missingProtein = goals.protein - day.entries.sumOf { it.nutrients.protein }
        val eaten = day.entries.filter { it.mealId == meal.id }

        val mealsToCome = day.slots.filter { it.id != meal.id && it.isStillToCome(day, meal, now) }
        val usual = usualKcal(day.slots, past, goals.kcal.toDouble())
        val budget = WhatFits.budget(left, usual.getValue(meal.id) - eaten.sumOf { it.nutrients.kcal }, mealsToCome.map { usual.getValue(it.id) })
        val proteinForThisMeal = if (left > 0) missingProtein * (budget / left).coerceAtMost(1.0) else 0.0

        val pastAsNow = foods.asTheyAreNow(past)
        val known = savedMeals(day, past, meal) + regulars(pastAsNow, eaten, meal)
        Fits(
            day.date, meal, left, budget, missingProtein, mealsToCome,
            sameMealBefore = if (eaten.isEmpty()) WhatFits.best(sameMealOnEarlierDays(pastAsNow, meal), budget, proteinForThisMeal, areMeals = true).take(SHOWN_MEALS) else emptyList(),
            usualFoods = WhatFits.best(known, budget, proteinForThisMeal, areMeals = false).take(SHOWN_FOODS),
            ideas = if (known.size < ENOUGH_FOODS) WhatFits.best(ideas(day, meal, known), budget, proteinForThisMeal, areMeals = false).take(SHOWN_IDEAS) else emptyList(),
        )
    }

    private fun MealSlotEntity.isStillToCome(day: Day, meal: MealSlotEntity, now: LocalDateTime): Boolean = when {
        day.entries.any { it.mealId == id } -> false
        day.date > now.toLocalDate() -> true
        day.date < now.toLocalDate() -> false
        else -> minuteOfDay > minOf(meal.minuteOfDay, now.hour * 60 + now.minute)
    }

    private fun usualKcal(slots: List<MealSlotEntity>, past: List<DiaryEntryEntity>, goal: Double): Map<Long, Double> {
        val days = past.filter { it.date >= (past.first().date - USUAL_DAYS) }.groupBy { it.date }.values
        val parts = slots.associate { it.id to if (it.kind == MealKind.Snack) 0.4 else 1.0 }
        return parts.mapValues { (id, part) ->
            WhatFits.usualKcal(days.map { day -> day.filter { it.mealId == id }.sumOf { it.nutrients.kcal } }, part / parts.values.sum(), goal)
        }
    }

    /** Each combination of foods once. */
    private fun sameMealOnEarlierDays(past: List<DiaryEntryEntity>, meal: MealSlotEntity): List<Dish<MealOffer>> =
        past.filter { it.mealId == meal.id }.groupBy { it.date }.values.filter { it.size > 1 }.groupBy { foods -> foods.map { it.foodKey }.toSet() }.values.map { alike ->
            val offer = MealOffer(meal.id, OfferKind.Earlier, LocalDate.ofEpochDay(alike.first().first().date), alike.first())
            Dish(offer, offer.kcal, offer.entries.sumOf { it.nutrients.protein }, alike.size)
        }

    private fun regulars(past: List<DiaryEntryEntity>, eaten: List<DiaryEntryEntity>, meal: MealSlotEntity): List<Dish<DiaryEntryEntity>> {
        val there = eaten.map { it.foodKey }.toSet()
        return past.filter { it.mealId == meal.id && !it.isQuick && it.foodKey !in there && !it.foodKey.startsWith(SavedMealRepository.PREFIX) && WhatFits.isEatenByItself(it.name) }
            .groupBy { it.foodKey to it.stateLabel }.values.map { times -> times.first().toDish(times.size) }
    }

    /** Somebody who saved a meal likes it, so it counts as had once more than it was. */
    private suspend fun savedMeals(day: Day, past: List<DiaryEntryEntity>, meal: MealSlotEntity): List<Dish<DiaryEntryEntity>> =
        savedMeals.observe().first().mapNotNull { it.toFood() }.filter { food -> day.entries.none { it.foodKey == food.key } }
            .map { food -> initial(food, day.settings.preferredState).toEntry(day.date, meal.id).toDish(times = 1 + past.count { it.foodKey == food.key }) }

    private suspend fun ideas(day: Day, meal: MealSlotEntity, known: List<Dish<DiaryEntryEntity>>): List<Dish<DiaryEntryEntity>> {
        val taken = (known.map { it.what } + day.entries).map { it.foodKey }.toSet()
        val ideas = when (meal.kind) {
            MealKind.Breakfast -> IdeasForNewDiaries.Breakfast
            MealKind.Lunch, MealKind.Dinner -> IdeasForNewDiaries.Main
            MealKind.Snack -> IdeasForNewDiaries.Snack
        }
        return ideas.keys.filter { it !in taken }.mapNotNull { foods.get(it) }.map { initial(it, day.settings.preferredState).toEntry(day.date, meal.id).toDish(times = 0) }
    }

    private fun DiaryEntryEntity.toDish(times: Int) = Dish(this, nutrients.kcal, nutrients.protein, times)

    private companion object {
        const val REMEMBERED_DAYS = 60L
        const val USUAL_DAYS = 28L
        const val SHOWN_MEALS = 4
        const val SHOWN_FOODS = 12
        const val ENOUGH_FOODS = 6
        const val SHOWN_IDEAS = 8
    }
}
