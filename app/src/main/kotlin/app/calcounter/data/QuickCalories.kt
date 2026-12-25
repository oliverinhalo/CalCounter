package app.calcounter.data

import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.NutrientColumns
import app.calcounter.data.db.toColumns
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Provenance
import app.calcounter.domain.StateKind
import java.time.LocalDate

/** For a meal out where the calories are all that's known. */
object QuickCalories {
    private const val PREFIX = "quick:"
    private const val MEASURE = "quick"
    const val DEFAULT_NAME = "Quick calories"

    fun isQuick(foodKey: String): Boolean = foodKey.startsWith(PREFIX)

    fun entry(name: String, nutrients: Nutrients, date: LocalDate, mealId: Long, now: Long = System.currentTimeMillis(), isOnlyEnergyKnown: Boolean = false): DiaryEntryEntity {
        val title = name.trim().ifEmpty { DEFAULT_NAME }
        return DiaryEntryEntity(
            date = date.toEpochDay(), mealId = mealId, foodKey = PREFIX + title.lowercase(), name = title, brand = null,
            stateLabel = null, stateKind = StateKind.AsEaten, provenance = if (isOnlyEnergyKnown) Provenance.Estimated else Provenance.Personal, isLiquid = false,
            grams = 0.0, quantity = 1.0, measureId = MEASURE, measureLabel = "Entry", nutrients = nutrients.toColumns(), loggedAt = now,
        )
    }
}

val DiaryEntryEntity.isQuick: Boolean get() = QuickCalories.isQuick(foodKey)

/** Neither quick calories nor many menus say what the food weighs. */
val DiaryEntryEntity.knownGrams: Double? get() = grams.takeIf { it > 0 }

/** Includes everything it was cooked in. Quick calories have no amount, only energy. */
fun DiaryEntryEntity.scaled(factor: Double): DiaryEntryEntity {
    fun NutrientColumns.scaled() = (toDomain() * factor).toColumns()
    return copy(
        grams = grams * factor, quantity = if (isQuick) quantity else quantity * factor, nutrients = nutrients.scaled(),
        cooking = cooking?.let { was -> was.copy(raw = was.raw * factor, additions = was.additions.map { it.copy(grams = it.grams * factor) }, food = was.food.scaled()) },
    )
}
