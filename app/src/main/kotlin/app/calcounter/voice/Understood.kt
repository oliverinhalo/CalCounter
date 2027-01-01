package app.calcounter.voice

import app.calcounter.data.BodyDay
import app.calcounter.data.MealOffer
import app.calcounter.data.ReadItem
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.db.WeighInEntity
import app.calcounter.domain.Distance
import app.calcounter.domain.Exercise
import app.calcounter.domain.Nutrients
import java.time.LocalDate
import kotlin.math.roundToInt

sealed interface Understood {
    data object UndoLast : Understood

    data object SaidByMistake : Understood
}

data class Heard(val said: String, val items: List<ReadItem>, val meal: MealSlotEntity, val day: LocalDate, val onlyAsksWhatIsInIt: Boolean = false) : Understood {
    val isSafeUnasked: Boolean = !onlyAsksWhatIsInIt && items.isNotEmpty() && items.all { it is ReadItem.Calories || it is ReadItem.Found && it.isSafeToLogUnseen && !it.isAmountGuessed }
    val hasFood: Boolean = items.any { it !is ReadItem.Unknown }
}

data class Asked(val said: String, val change: Change, val isSafeUnasked: Boolean) : Understood

/** Foods in the diary that somebody asked to take out. */
data class ToRemove(val entries: List<DiaryEntryEntity>, val meal: MealSlotEntity, val day: LocalDate) : Understood

/** What was asked for isn't in the diary. */
sealed interface NotThere : Understood

/** @property from null when the usual one was meant. */
data class NothingToRepeat(val meal: MealSlotEntity, val from: LocalDate?) : NotThere

data class NothingToRemove(val foods: List<String>, val day: LocalDate) : NotThere

data class DaySoFar(val day: LocalDate, val kcalLeft: Double, val eaten: Nutrients, val kcalByMeal: List<Pair<String, Double>>, val waterMl: Int) : Understood

sealed interface Change {
    val day: LocalDate

    data class Water(val ml: Int, override val day: LocalDate) : Change

    data class Weight(val kg: Double, override val day: LocalDate, val lastKnown: WeighInEntity?) : Change

    /** @property minutes null if nobody has said how long it was. */
    data class Workout(val kind: Exercise, val minutes: Int?, val saidKcal: Double?, override val day: LocalDate, val bodyKg: Double?, val distance: Distance? = null) : Change {
        private val kg: Double get() = bodyKg ?: Exercise.KG_WHEN_UNKNOWN

        private val kcalOverDistance: Double? get() = distance?.let { kind.extraKcalOver(it.km, kg) }

        val needsMinutes: Boolean get() = minutes == null && saidKcal == null && kcalOverDistance == null

        val kcal: Double get() = saidKcal ?: kcalOverDistance ?: kind.extraKcal((minutes ?: 0).toDouble(), kg)

        /** At the usual speed or effort, when nobody has said it. */
        val likelyMinutes: Int get() {
            val speed = kind.kmPerHour
            val likely = minutes?.toDouble() ?: if (distance != null && speed != null) distance.km / speed * 60 else kcal / kind.extraKcal(60.0, kg) * 60
            return likely.roundToInt().coerceIn(1, MINUTES_PER_DAY)
        }

        private companion object {
            const val MINUTES_PER_DAY = 1_440
        }
    }

    data class Meal(val offer: MealOffer, val meal: MealSlotEntity, override val day: LocalDate, val mealHasFood: Boolean) : Change
}

sealed interface Logged {
    val day: LocalDate

    val kcalLeft: Double
}

/** @property items what the entries were made from, or none for a meal that was repeated. */
data class LoggedFood(
    val items: List<ReadItem>, val entries: List<DiaryEntryEntity>, val entryIds: List<Long>, val meal: MealSlotEntity, override val day: LocalDate, override val kcalLeft: Double,
) : Logged {
    val kcal: Double get() = entries.sumOf { it.nutrients.kcal }
}

class LoggedChange(val change: Change, val bodyAfterwards: BodyDay, override val kcalLeft: Double, val undo: suspend () -> Unit) : Logged {
    override val day: LocalDate get() = change.day
}
