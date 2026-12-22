package app.calcounter.voice

import app.calcounter.data.BodyDay
import app.calcounter.data.MealOffer
import app.calcounter.data.ReadItem
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.db.WeighInEntity
import app.calcounter.domain.Exercise
import app.calcounter.domain.Nutrients
import java.time.LocalDate

/** What a spoken sentence was taken to mean. */
sealed interface Understood {
    /** Take back what was added last. */
    data object Undo : Understood

    /** It was said by mistake. */
    data object Nothing : Understood
}

/** @property isQuestion whether it was only asked what's in the food, which is no reason to log it. */
data class Heard(val said: String, val items: List<ReadItem>, val meal: MealSlotEntity, val day: LocalDate, val isQuestion: Boolean = false) : Understood {
    /** Whether it can go in the diary without being looked at first. */
    val isSure: Boolean = !isQuestion && items.isNotEmpty() && items.all { it is ReadItem.Calories || it is ReadItem.Found && it.isSure && !it.isGuess }
    val hasFood: Boolean = items.any { it !is ReadItem.Unknown }
}

/** @property isSure whether [change] can be made without asking. */
data class Asked(val said: String, val change: Change, val isSure: Boolean) : Understood

/** Neither the usual [meal] nor one [from] an earlier day is there to be repeated. */
data class NothingToRepeat(val meal: MealSlotEntity, val from: LocalDate?) : Understood

/** @property meals those with something in them, and their energy in kcal. */
data class DaySoFar(val day: LocalDate, val left: Double, val eaten: Nutrients, val meals: List<Pair<String, Double>>, val waterMl: Int) : Understood

/** A change to the diary other than new food. */
sealed interface Change {
    val day: LocalDate

    data class Water(val ml: Int, override val day: LocalDate) : Change

    /** @property before the weight that was known until now. */
    data class Weight(val kg: Double, override val day: LocalDate, val before: WeighInEntity?) : Change

    /**
     * @property minutes null until somebody says how long it was.
     * @property saidKcal what it burned, if that was said.
     * @property kg whose energy it is.
     */
    data class Workout(val kind: Exercise, val minutes: Int?, val saidKcal: Double?, override val day: LocalDate, val kg: Double?) : Change {
        val kcal: Double get() = saidKcal ?: kind.extraKcal((minutes ?: 0).toDouble(), kg ?: Exercise.TYPICAL_KG)
    }

    /** @property isMore whether there is something in the meal already. */
    data class Meal(val offer: MealOffer, val meal: MealSlotEntity, override val day: LocalDate, val isMore: Boolean) : Change
}

/** What was put in the diary by voice. */
sealed interface Logged {
    val day: LocalDate

    /** The energy left for that day. */
    val left: Double
}

/**
 * @property items what the entries were made from; none for a meal that was repeated.
 * @property ids of the new entries, to take them back.
 */
data class LoggedWords(val items: List<ReadItem>, val entries: List<DiaryEntryEntity>, val ids: List<Long>, val meal: MealSlotEntity, override val day: LocalDate, override val left: Double) : Logged {
    val kcal: Double get() = entries.sumOf { it.nutrients.kcal }
}

/** @property body the day with [change] in it. */
class LoggedChange(val change: Change, val body: BodyDay, override val left: Double, val undo: suspend () -> Unit) : Logged {
    override val day: LocalDate get() = change.day
}
