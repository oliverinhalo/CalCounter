package app.calcounter.data

import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.CommonNames
import app.calcounter.domain.Cooking
import app.calcounter.domain.Counted
import app.calcounter.domain.Food
import app.calcounter.domain.FoodRanker
import app.calcounter.domain.FoodState
import app.calcounter.domain.MealText
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasureCatalog
import app.calcounter.domain.Mention
import app.calcounter.domain.Nutrients
import app.calcounter.domain.SaidFood
import app.calcounter.domain.SaidMeasure
import app.calcounter.domain.SearchText
import app.calcounter.domain.StateKind
import java.time.LocalDate
import java.util.Locale

/** One thing from a typed or spoken meal. */
sealed interface ReadItem {
    val said: SaidFood

    /** @property others what else the words could mean, likeliest first. */
    data class Found(override val said: SaidFood, val portion: Portion, val others: List<Food>) : ReadItem

    /** "Lunch out 650 kcal". */
    data class Calories(override val said: SaidFood, val name: String, val kcal: Double) : ReadItem

    /** @property nearest foods that match only some of the words. Never logged without being chosen. */
    data class Unknown(override val said: SaidFood, val nearest: List<Food> = emptyList()) : ReadItem

    fun toEntry(date: LocalDate, mealId: Long, now: Long): DiaryEntryEntity? = when (this) {
        is Found -> portion.toEntry(date, mealId, now)
        is Calories -> QuickCalories.entry(name, Nutrients(kcal, 0.0, 0.0, 0.0), date, mealId, now)
        is Unknown -> null
    }
}

/** Turns "2 eggs, 2 slices of toast with butter and a flat white" into foods with weights, ready to log. */
class MealReader(private val foods: FoodRepository, private val settings: SettingsStore) {
    /** Results by the words searched for, so typing on only looks up what's new. */
    private val searched = object : LinkedHashMap<String, SearchResults>(REMEMBERED, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, SearchResults>) = size > REMEMBERED
    }

    suspend fun read(text: String): List<ReadItem> {
        val items = mutableListOf<ReadItem>()
        for (mention in MealText.read(CommonNames.expand(text))) {
            for (said in split(mention)) items += resolve(said.copy(times = items.count { it.said.copy(times = 0) == said }), items.lastOrNull())
        }
        return items
    }

    /** The measures to choose from for [food], with the user's own weights. */
    suspend fun measures(food: Food, state: FoodState): List<Measure> = MeasureCatalog.forFood(food, state, foods.calibrations(food.key))

    /** Forgets old results; call when a meal has been logged, because habits decide what comes first. */
    fun forget() = synchronized(searched) { searched.clear() }

    /** Joins as many words as make one food: "macaroni and cheese", but "chicken" and "rice". */
    private suspend fun split(mention: Mention): List<SaidFood> {
        val result = mutableListOf<SaidFood>()
        var from = 0
        while (from < mention.size) {
            val to = (mention.size downTo from + 2).firstOrNull { to -> mention.food(from, to)?.let { isOneFood(it.name) } == true } ?: (from + 1)
            mention.food(from, to)?.let { result += it }
            from = to
        }
        return result
    }

    private suspend fun isOneFood(name: String): Boolean {
        val words = SearchText.queryWords(name)
        if (CommonNames.of(words).isNotEmpty()) return true
        val found = search(name)
        val covering = found.foods.take(CONSIDERED).filter { FoodRanker.covers(words, "${it.name} ${it.brand.orEmpty()}") }
        // Shops sell "chicken and rice" too, but whoever says it has cooked both. A sandwich or pie is always one thing.
        return covering.any { it.key in found.everyday || CommonNames.isDish(words.last()) && FoodRanker.isThatKind(words, it.name) }
    }

    private suspend fun resolve(said: SaidFood, before: ReadItem?): ReadItem {
        said.kcal?.let { kcal ->
            return ReadItem.Calories(said, said.name.replaceFirstChar { it.uppercase(Locale.UK) }.ifEmpty { QuickCalories.DEFAULT_NAME }, kcal)
        }
        val found = search(said.name)
        val food = found.foods.firstOrNull()
        if (food == null || found.isPartial) return ReadItem.Unknown(said, found.foods.take(OTHERS))
        return ReadItem.Found(said, portion(food, said, found.states[food.key], before as? ReadItem.Found), found.foods.drop(1).take(OTHERS))
    }

    /** The same words, but for one of the other foods they could mean. */
    suspend fun choose(item: ReadItem, food: Food): ReadItem.Found {
        val others = when (item) {
            is ReadItem.Found -> listOf(item.portion.food) + item.others
            is ReadItem.Unknown -> item.nearest
            is ReadItem.Calories -> emptyList()
        }
        return ReadItem.Found(item.said, portion(food, item.said, search(item.said.name).states[food.key]), others.filter { it.key != food.key })
    }

    /**
     * How much of [food] is meant.
     *
     * @param asked the state that was named, such as "grilled".
     * @param before the food mentioned just before, because butter after two slices of toast is butter for two.
     */
    suspend fun portion(food: Food, said: SaidFood, asked: FoodState?, before: ReadItem.Found? = null): Portion {
        val last = foods.lastUse(food.key)
        val usual = last?.let { food.again(it) }
        val amount = said.amount
        val state = asked ?: food.states.firstOrNull { it.kind == StateKind.Cooked && SaidMeasure.meansCooked(amount.unit, food) }
            ?: usual?.state ?: Portion.initial(food, settings.current().preferredState).state
        val measures = MeasureCatalog.forFood(food, state, foods.calibrations(food.key))
        SaidMeasure.find(food, state, amount, said.name, measures, last?.measureId)?.let { return it.of(food, state) }
        if (amount.isEmpty && before != null) {
            SaidMeasure.alongside(food, state, measures, before.portion.food, Counted(before.portion.measure, before.portion.quantity))?.let { return it.of(food, state) }
        }
        val normal = usual?.takeIf { it.state == state } ?: Portion.initial(food, state)
        return if (amount.number == null) normal else normal.copy(quantity = normal.quantity * amount.number!!)
    }

    private fun Counted.of(food: Food, state: FoodState) = Portion(food, state, measure, quantity)

    /** Finds foods as [FoodRepository.search] does, at once for words that were just looked up. */
    suspend fun search(name: String): SearchResults =
        synchronized(searched) { searched[name] } ?: foods.search(name).also { synchronized(searched) { searched[name] = it } }

    private companion object {
        const val REMEMBERED = 60
        const val CONSIDERED = 12
        const val OTHERS = 12

        /** The portion logged last time, with today's values for the food. */
        fun Food.again(entry: DiaryEntryEntity): Portion {
            val state = state(entry.stateLabel)
            val measures = MeasureCatalog.forFood(this, state)
            val measure = measures.find { it.id == entry.measureId }?.copy(grams = entry.grams / entry.quantity)
            val cooking = entry.cooking?.toPlan()?.cooking ?: Cooking()
            return if (measure != null) Portion(this, state, measure, entry.quantity, cooking) else Portion(this, state, measures.first(), entry.grams, cooking)
        }
    }
}
