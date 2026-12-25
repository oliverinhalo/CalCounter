package app.calcounter.data

import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.NutrientColumns
import app.calcounter.data.db.SavedMealItemEntity
import app.calcounter.data.db.toColumns
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Provenance
import app.calcounter.domain.StateKind
import java.time.LocalDate

/** @property isRestGuessed when protein, carbs and fat are only typical for such a dish. */
data class KnownCalories(val name: String, val nutrients: Nutrients, val isRestGuessed: Boolean = false)

/** For a meal out where the calories are all that's known. */
object QuickCalories {
    private const val PREFIX = "quick:"
    private const val MEASURE = "quick"
    private const val LABEL = "Entry"

    /** Saved meals keep no other sign of it. */
    private const val LABEL_OF_A_GUESS = "Entry, rest guessed"
    const val DEFAULT_NAME = "Quick calories"

    fun isQuick(foodKey: String): Boolean = foodKey.startsWith(PREFIX)

    fun of(item: SavedMealItemEntity) = KnownCalories(item.name, item.nutrients.toDomain(), item.measureLabel == LABEL_OF_A_GUESS)

    fun of(entry: DiaryEntryEntity) = KnownCalories(entry.name, entry.nutrients.toDomain(), entry.measureLabel == LABEL_OF_A_GUESS)

    fun entry(name: String, nutrients: Nutrients, date: LocalDate, mealId: Long, now: Long = System.currentTimeMillis()) = entry(KnownCalories(name, nutrients), date, mealId, now)

    fun entry(known: KnownCalories, date: LocalDate, mealId: Long, now: Long = System.currentTimeMillis()): DiaryEntryEntity {
        val title = known.name.trim().ifEmpty { DEFAULT_NAME }
        return DiaryEntryEntity(
            date = date.toEpochDay(), mealId = mealId, foodKey = PREFIX + title.lowercase(), name = title, brand = null,
            stateLabel = null, stateKind = StateKind.AsEaten, provenance = if (known.isRestGuessed) Provenance.Estimated else Provenance.Personal, isLiquid = false,
            grams = 0.0, quantity = 1.0, measureId = MEASURE, measureLabel = if (known.isRestGuessed) LABEL_OF_A_GUESS else LABEL, nutrients = known.nutrients.toColumns(), loggedAt = now,
        )
    }
}

/** Keeps the proportions of protein, carbs and fat. */
fun Nutrients.having(kcal: Double): Nutrients = if (this.kcal > 0) (this * (kcal / this.kcal)).copy(kcal = kcal) else Nutrients(kcal, 0.0, 0.0, 0.0)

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
