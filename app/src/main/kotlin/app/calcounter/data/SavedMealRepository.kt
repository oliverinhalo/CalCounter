package app.calcounter.data

import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.SavedMealDao
import app.calcounter.data.db.SavedMealEntity
import app.calcounter.data.db.SavedMealItemEntity
import app.calcounter.data.db.toColumns
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasureCatalog
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Piece
import app.calcounter.domain.Provenance
import app.calcounter.domain.StateKind
import app.calcounter.domain.total
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SavedMeal(val entity: SavedMealEntity, val items: List<SavedMealItemEntity>) {
    val total: Nutrients get() = items.map { it.nutrients.toDomain() }.total()
    val ingredientGrams: Double get() = items.sumOf { it.grams }

    /** Neither quick calories nor many restaurants say what the food weighs. */
    val isWeightKnown: Boolean get() = entity.cookedGrams != null || items.all { it.grams > 0 }

    /** Portions are measured against the cooked pot if it was weighed, or else the ingredients. */
    val finishedGrams: Double get() = entity.cookedGrams ?: ingredientGrams.takeIf { isWeightKnown } ?: (100 * entity.servings)
    val perServing: Nutrients get() = total * (1 / entity.servings)
    val key: String get() = SavedMealRepository.PREFIX + entity.id

    fun servingsIn(eaten: DiaryEntryEntity): Double = if (eaten.grams > 0) eaten.grams / finishedGrams * entity.servings else eaten.quantity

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
            isWeightKnown = isWeightKnown,
        )
    }

    companion object {
        const val SERVING = "Serving"
    }
}

class SavedMealRepository(private val dao: SavedMealDao) {
    private val changing = Mutex()

    fun observe(): Flow<List<SavedMeal>> = combine(dao.observe(), dao.observeItems()) { meals, items ->
        val byMeal = items.groupBy { it.mealId }
        meals.map { SavedMeal(it, byMeal[it.id].orEmpty()) }
    }

    suspend fun get(id: Long): SavedMeal? = dao.meal(id)?.let { SavedMeal(it, dao.items(id)) }

    suspend fun withKey(key: String): SavedMeal? = key.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.toLongOrNull()?.let { get(it) }

    suspend fun asFood(key: String): Food? = withKey(key)?.toFood()

    suspend fun asFoods(): List<Food> = dao.all().mapNotNull { SavedMeal(it, dao.items(it.id)).toFood() }

    suspend fun save(meal: SavedMealEntity, items: List<SavedMealItemEntity>): Long =
        dao.save(meal.copy(updatedAt = System.currentTimeMillis()), items)

    suspend fun saveFromDiary(name: String, entries: List<DiaryEntryEntity>): Long =
        save(SavedMealEntity(name = name, servings = 1.0, cookedGrams = null, updatedAt = 0), entries.flatMap { it.toIngredients() })

    /**
     * One at a time, so that none is lost when a name is still being stored as an ingredient changes.
     * @param edit gives null for a meal that's not to be kept.
     */
    suspend fun change(id: Long, edit: (SavedMeal) -> SavedMeal?) {
        changing.withLock {
            val meal = get(id) ?: return
            val changed = edit(meal)
            if (changed == null) dao.remove(id) else if (changed != meal) save(changed.entity, changed.items)
        }
    }

    suspend fun addItems(id: Long, items: List<SavedMealItemEntity>, before: Int = Int.MAX_VALUE) =
        change(id) { meal -> meal.copy(items = meal.items.take(before) + items.map { it.copy(id = 0) } + meal.items.drop(before)) }

    suspend fun replaceItem(id: Long, itemId: Long, by: List<SavedMealItemEntity>) =
        change(id) { meal -> meal.copy(items = meal.items.flatMap { if (it.id == itemId) by else listOf(it) }) }

    /** Unlike the diary, a saved meal says what will be eaten, so it takes over corrected figures. */
    suspend fun correct(food: Food) {
        for (item in dao.itemsWith(food.key)) {
            val state = food.states.find { it.label == item.stateLabel } ?: continue
            if (item.grams > 0) dao.update(item.copy(name = food.name, brand = food.brand, nutrients = state.per100.forGrams(item.grams).toColumns()))
        }
    }

    suspend fun delete(id: Long) = changing.withLock { dao.remove(id) }

    companion object {
        const val PREFIX = "meal:"

        fun DiaryEntryEntity.toIngredients(): List<SavedMealItemEntity> {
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

        /** For ingredients whose food has since been deleted. */
        fun SavedMealItemEntity.toFood(): Food {
            val one = if (grams > 0) grams / quantity else 100.0
            val per100 = nutrients.toDomain() * (100 / (one * quantity))
            val food = Food(foodKey, name, brand, states = listOf(FoodState(stateLabel, StateKind.ofLabel(stateLabel), per100, provenance = Provenance.Personal)), isWeightKnown = grams > 0)
            val isWeighed = MeasureCatalog.forFood(food, food.defaultState).any { it.label == measureLabel }
            return if (isWeighed) food else food.copy(pieces = listOf(Piece(measureLabel, one)))
        }
    }
}
