package app.calcounter.data

import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.SavedMealDao
import app.calcounter.data.db.SavedMealEntity
import app.calcounter.data.db.SavedMealItemEntity
import app.calcounter.data.db.toColumns
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Piece
import app.calcounter.domain.Provenance
import app.calcounter.domain.StateKind
import app.calcounter.domain.total
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class SavedMeal(val entity: SavedMealEntity, val items: List<SavedMealItemEntity>) {
    val total: Nutrients get() = items.map { it.nutrients.toDomain() }.total()
    val ingredientGrams: Double get() = items.sumOf { it.grams }

    /** The weight portions are measured against: the cooked pot if it was weighed, otherwise the ingredients. */
    val finishedGrams: Double get() = entity.cookedGrams ?: ingredientGrams.takeIf { it > 0 } ?: (NOTIONAL_SERVING * entity.servings)
    val perServing: Nutrients get() = total * (1 / entity.servings)
    val key: String get() = SavedMealRepository.PREFIX + entity.id

    /** Lets a saved meal be portioned and logged exactly like any other food. */
    fun toFood(): Food? {
        if (items.isEmpty()) return null
        return Food(
            key = key,
            name = entity.name.ifBlank { "Unnamed meal" },
            category = "MR",
            states = listOf(
                FoodState(
                    label = if (entity.cookedGrams != null) "Cooked" else null,
                    kind = if (entity.cookedGrams != null) StateKind.Cooked else StateKind.AsEaten,
                    per100 = total * (100 / finishedGrams),
                    provenance = Provenance.Personal,
                ),
            ),
            pieces = listOf(Piece(SERVING, finishedGrams / entity.servings)),
        )
    }

    companion object {
        const val SERVING = "Serving"

        /** Stands in for a weight when a meal is made up of calories alone. */
        private const val NOTIONAL_SERVING = 100.0
    }
}

class SavedMealRepository(private val dao: SavedMealDao) {
    fun observe(): Flow<List<SavedMeal>> = combine(dao.observe(), dao.observeItems()) { meals, items ->
        val byMeal = items.groupBy { it.mealId }
        meals.map { SavedMeal(it, byMeal[it.id].orEmpty()) }
    }

    suspend fun get(id: Long): SavedMeal? = dao.meal(id)?.let { SavedMeal(it, dao.items(id)) }

    suspend fun asFood(key: String): Food? = key.removePrefix(PREFIX).toLongOrNull()?.let { get(it) }?.toFood()

    suspend fun asFoods(): List<Food> = dao.all().mapNotNull { SavedMeal(it, dao.items(it.id)).toFood() }

    suspend fun save(meal: SavedMealEntity, items: List<SavedMealItemEntity>): Long =
        dao.save(meal.copy(updatedAt = System.currentTimeMillis()), items)

    suspend fun saveFromDiary(name: String, entries: List<DiaryEntryEntity>): Long =
        save(SavedMealEntity(name = name, servings = 1.0, cookedGrams = null, updatedAt = 0), entries.flatMap { it.toItems() })

    suspend fun addItems(id: Long, items: List<SavedMealItemEntity>) {
        val meal = get(id) ?: return
        save(meal.entity, meal.items + items)
    }

    suspend fun delete(id: Long) = dao.remove(id)

    companion object {
        const val PREFIX = "meal:"

        /** The food and everything it was cooked with, each as an ingredient that can be changed by itself. */
        fun DiaryEntryEntity.toItems(): List<SavedMealItemEntity> {
            val food = SavedMealItemEntity(
                mealId = 0, position = 0, foodKey = foodKey, name = name, brand = brand, stateLabel = stateLabel,
                grams = grams, quantity = quantity, measureLabel = measureLabel, nutrients = foodNutrients,
            )
            return listOf(food) + cooking?.additions.orEmpty().map { addition ->
                SavedMealItemEntity(
                    mealId = 0, position = 0, foodKey = addition.key, name = addition.name, brand = null, stateLabel = null,
                    grams = addition.grams, quantity = addition.grams, measureLabel = Measure.GRAMS,
                    nutrients = addition.per100.toDomain().forGrams(addition.grams).toColumns(),
                )
            }
        }
    }
}
