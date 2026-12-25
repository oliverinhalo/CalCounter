package app.calcounter.data

import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.domain.Leftover
import app.calcounter.domain.UsualMeals
import java.time.LocalDate

/** The likeliest first. */
enum class OfferKind { Usual, Leftover, Earlier }

/** @property date when it was eaten, or cooked in the case of leftovers. */
data class MealOffer(val mealId: Long, val kind: OfferKind, val date: LocalDate, val entries: List<DiaryEntryEntity>) {
    val kcal: Double = entries.sumOf { it.nutrients.kcal }
}

/** What a meal can be logged as in one tap. */
class MealOffers(
    private val database: DiaryDatabase, private val savedMeals: SavedMealRepository, private val asTheyAreNow: suspend (List<DiaryEntryEntity>) -> List<DiaryEntryEntity>,
) {
    private val diary = database.diary()

    /** For a meal without food so far, the likeliest first. */
    suspend fun forEmptyMeal(mealId: Long, date: LocalDate): List<MealOffer> =
        (leftovers(mealId, date) + listOfNotNull(usualOrYesterdays(mealId, date))).sortedBy { it.kind }.distinctBy { offer -> offer.entries.map { it.foodKey }.toSet() }.take(MOST_OFFERS)

    suspend fun usualOrYesterdays(mealId: Long, date: LocalDate): MealOffer? {
        val meals = diary.pastMeals(mealId, date.toEpochDay() - REMEMBERED_DAYS, date.toEpochDay()).groupBy { it.date }.values.toList()
        val usual = UsualMeals.mostTypical(meals.map { meal -> meal.map { it.foodKey }.toSet() })?.let { meals[it] }
        val chosen = usual ?: meals.firstOrNull()?.takeIf { it.first().date == date.toEpochDay() - 1 } ?: return null
        return MealOffer(mealId, if (usual != null) OfferKind.Usual else OfferKind.Earlier, LocalDate.ofEpochDay(chosen.first().date), asTheyAreNow(chosen))
    }

    suspend fun mealOf(date: LocalDate, mealId: Long): MealOffer? = diary.day(date.toEpochDay()).filter { it.mealId == mealId }.takeIf { it.isNotEmpty() }
        ?.let { MealOffer(mealId, OfferKind.Earlier, date, asTheyAreNow(it)) }

    private suspend fun leftovers(mealId: Long, date: LocalDate): List<MealOffer> {
        val today = date.toEpochDay()
        val slots = database.mealSlots().all()
        val suitable = slots.find { it.id == mealId }?.let { slot -> slots.filter { it.isLike(slot) }.map { it.id } } ?: return emptyList()
        return diary.savedMealsEaten(today - REMEMBERED_DAYS, today).groupBy { it.foodKey }.values
            .filter { helpings -> helpings.last().date < today && helpings.any { it.mealId in suitable } }
            .mapNotNull { leftoverOf(it, mealId, today) }.sortedByDescending { it.date }
    }

    private suspend fun leftoverOf(helpings: List<DiaryEntryEntity>, mealId: Long, today: Long): MealOffer? {
        val dish = savedMeals.withKey(helpings.first().foodKey) ?: return null
        val left = Leftover.of(dish.entity.servings, helpings.map { Leftover.Helping(it.date, dish.servingsIn(it)) }, today) ?: return null
        val again = asTheyAreNow(listOf(helpings.last())).single()
        return MealOffer(mealId, OfferKind.Leftover, LocalDate.ofEpochDay(left.cookedOn), listOf(again.scaled((left.servings / dish.servingsIn(again)).coerceAtMost(1.0))))
    }

    /** Last night's dinner makes a lunch, but not a breakfast. */
    private fun MealSlotEntity.isLike(other: MealSlotEntity) = id == other.id || kind in mainMeals && other.kind in mainMeals

    private companion object {
        const val REMEMBERED_DAYS = 60
        const val MOST_OFFERS = 2
        val mainMeals = setOf(MealKind.Lunch, MealKind.Dinner)
    }
}
