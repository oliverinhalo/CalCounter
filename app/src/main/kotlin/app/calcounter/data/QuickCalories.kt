package app.calcounter.data

import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.toColumns
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Provenance
import app.calcounter.domain.StateKind
import java.time.LocalDate

/** Energy logged without a food, for a meal out where the calories are all that's known. */
object QuickCalories {
    private const val PREFIX = "quick:"
    private const val MEASURE = "quick"
    const val DEFAULT_NAME = "Quick calories"

    fun isQuick(foodKey: String): Boolean = foodKey.startsWith(PREFIX)

    fun entry(name: String, nutrients: Nutrients, date: LocalDate, mealId: Long, now: Long = System.currentTimeMillis()): DiaryEntryEntity {
        val title = name.trim().ifEmpty { DEFAULT_NAME }
        return DiaryEntryEntity(
            date = date.toEpochDay(), mealId = mealId, foodKey = PREFIX + title.lowercase(), name = title, brand = null,
            stateLabel = null, stateKind = StateKind.AsEaten, provenance = Provenance.Personal, isLiquid = false,
            grams = 0.0, quantity = 1.0, measureId = MEASURE, measureLabel = "Entry", nutrients = nutrients.toColumns(), loggedAt = now,
        )
    }
}

val DiaryEntryEntity.isQuick: Boolean get() = QuickCalories.isQuick(foodKey)
