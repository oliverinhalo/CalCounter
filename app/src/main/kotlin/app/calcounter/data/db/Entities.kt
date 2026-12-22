package app.calcounter.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import app.calcounter.domain.Addition
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.Cooking
import app.calcounter.domain.CookingMethod
import app.calcounter.domain.CookingPlan
import app.calcounter.domain.Exercise
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Provenance
import app.calcounter.domain.StateKind
import app.calcounter.domain.WeighIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class NutrientColumns(
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val sugar: Double? = null,
    val saturates: Double? = null,
    val fibre: Double? = null,
    val salt: Double? = null,
) {
    fun toDomain() = Nutrients(kcal, protein, carbs, fat, sugar, saturates, fibre, salt)
}

fun Nutrients.toColumns() = NutrientColumns(kcal, protein, carbs, fat, sugar, saturates, fibre, salt)

enum class MealKind { Breakfast, Lunch, Dinner, Snack }

@Serializable
@Entity(tableName = "meal_slot")
data class MealSlotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: MealKind,
    val minuteOfDay: Int,
)

@Serializable
data class AdditionRecord(val role: AdditionRole, val key: String, val name: String, val grams: Double, val per100: NutrientColumns)

/**
 * @property raw the uncooked weight in grams that the additions were chosen for.
 * @property food the nutrients of the food alone, so that the entry can be taken apart again.
 */
@Serializable
data class CookingRecord(val method: String?, val splash: Boolean, val raw: Double, val additions: List<AdditionRecord>, val food: NutrientColumns) {
    fun toPlan() = CookingPlan(
        Cooking(CookingMethod.of(method), splash, additions.map { Addition(it.role, it.key, it.name, it.per100.toDomain(), it.grams) }), raw,
    )

    companion object {
        fun of(cooking: Cooking, raw: Double, food: Nutrients): CookingRecord? = if (cooking.isEmpty) null else CookingRecord(
            cooking.method?.id, cooking.splash, raw, cooking.additions.map { AdditionRecord(it.role, it.key, it.name, it.grams, it.per100.toColumns()) }, food.toColumns(),
        )
    }
}

class CookingConverter {
    @TypeConverter fun toText(cooking: CookingRecord?): String? = cooking?.let(json::encodeToString)

    @TypeConverter fun fromText(text: String?): CookingRecord? = text?.let(json::decodeFromString)

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}

/** Holds a copy of all it needs, so that later changes to a food never alter what was logged. */
@Serializable
@Entity(tableName = "diary_entry", indices = [Index("date"), Index("foodKey")])
data class DiaryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Days since 1970 in local time, as in every other table. */
    val date: Long,
    val mealId: Long,
    val foodKey: String,
    val name: String,
    val brand: String?,
    val stateLabel: String?,
    val stateKind: StateKind,
    val provenance: Provenance,
    val isLiquid: Boolean,
    val grams: Double,
    val quantity: Double,
    val measureId: String,
    val measureLabel: String,
    /** In the logged amount, not per 100 g, and including everything in [cooking]. */
    @Embedded val nutrients: NutrientColumns,
    val loggedAt: Long,
    val cooking: CookingRecord? = null,
) {
    val foodNutrients: NutrientColumns get() = cooking?.food ?: nutrients
}

@Serializable
@Entity(tableName = "own_food", indices = [Index("barcode")])
data class OwnFoodEntity(
    @PrimaryKey val key: String,
    val name: String,
    val brand: String?,
    val barcode: String?,
    val category: String,
    val isLiquid: Boolean,
    val provenance: Provenance,
    @Embedded val per100: NutrientColumns,
    val servingGrams: Double?,
    val servingLabel: String?,
    val packGrams: Double?,
    val updatedAt: Long,
)

@Serializable
@Entity(tableName = "calibration", primaryKeys = ["foodKey", "measureId"])
data class CalibrationEntity(val foodKey: String, val measureId: String, val grams: Double)

@Serializable
@Entity(tableName = "favourite")
data class FavouriteEntity(@PrimaryKey val foodKey: String, val addedAt: Long)

@Serializable
@Entity(tableName = "saved_meal")
data class SavedMealEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val servings: Double,
    /** Set when the whole pot was weighed, so that portions can be weighed straight from it. */
    val cookedGrams: Double?,
    val updatedAt: Long,
)

@Serializable
@Entity(tableName = "saved_meal_item", indices = [Index("mealId")])
data class SavedMealItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mealId: Long,
    val position: Int,
    val foodKey: String,
    val name: String,
    val brand: String?,
    val stateLabel: String?,
    val grams: Double,
    val quantity: Double,
    val measureLabel: String,
    @Embedded val nutrients: NutrientColumns,
)

/** [candidate] was [shown] so many times after [trigger], and logged next [taken] times. */
@Serializable
@Entity(tableName = "suggestion", primaryKeys = ["trigger", "candidate"])
data class SuggestionEntity(val trigger: String, val candidate: String, val shown: Int, val taken: Int)

/** The latest weigh-in of a day replaces the earlier ones. */
@Serializable
@Entity(tableName = "weigh_in")
data class WeighInEntity(
    @PrimaryKey val date: Long,
    val kg: Double,
    val takenAt: Long,
    /** The app it came from through Health Connect, or null when it was typed in here. */
    val source: String? = null,
) {
    fun toDomain() = WeighIn(date, kg)
}

@Serializable
@Entity(tableName = "water")
data class WaterEntity(@PrimaryKey val date: Long, val ml: Int)

@Serializable
@Entity(tableName = "exercise", indices = [Index("date")])
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long,
    val kind: Exercise,
    val minutes: Int,
    /** On top of resting. */
    val kcal: Double,
    val startedAt: Long,
    /** The app it came from through Health Connect, or null when it was typed in here. */
    val source: String? = null,
)

/** A day that still has to be written to Health Connect. */
@Entity(tableName = "health_pending")
data class HealthPendingEntity(@PrimaryKey val date: Long, val changedAt: Long)
