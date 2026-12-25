package app.calcounter.data

import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.domain.HalfTyped
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasurePrecision
import app.calcounter.domain.MostEaten
import app.calcounter.domain.PlateItem
import app.calcounter.domain.SaidAmount
import app.calcounter.domain.SaidFood
import app.calcounter.domain.SearchText
import app.calcounter.domain.StateKind

/** Reads a meal after every letter. What has only begun is guessed from what it could become, and from the food before it. */
class TypedMealReader(private val reader: MealReader, private val foods: FoodRepository, private val predictor: FoodPredictor) {
    suspend fun read(typed: String, inRecipe: Boolean = false): List<ReadItem> {
        val said = withoutJoinBegun(HalfTyped.withoutCookingBegun(HalfTyped.withoutAmountBegun(HalfTyped.withoutSharersBegun(typed))))
        val items = reader.read(said, inRecipe)
        return if (said == typed && !inRecipe) withWhatGoesWithTheRest(items) else items
    }

    /** "Porridge w" is still porridge. "Chicken w" could be wings. */
    private suspend fun withoutJoinBegun(typed: String): String {
        val end = HalfTyped.joinAtEnd(typed)?.takeUnless { HalfTyped.endsWithAmount(it.before) } ?: return typed
        val food = reader.read(end.before).lastOrNull()?.said?.name ?: return typed
        val words = SearchText.queryWords("$food ${end.begun}")
        val couldBeAFood = words.lastOrNull() == end.begun && (MostEaten.beginningWith(words).isNotEmpty() || !isEveryday(food))
        return if (couldBeAFood) typed else end.before
    }

    private suspend fun isEveryday(name: String) = MostEaten.isWholeName(SearchText.queryWords(name)) || reader.isEverydayName(name)

    /** "Steak and c" is on its way to chips, and never to more steak. */
    private suspend fun withWhatGoesWithTheRest(items: List<ReadItem>): List<ReadItem> {
        val last = items.lastOrNull() as? ReadItem.Found ?: return items
        val before = items.dropLast(1).filterIsInstance<ReadItem.Found>().map { it.portion.food }
        val words = SearchText.queryWords(last.said.name)
        if (before.isEmpty() || words.isEmpty() || MostEaten.isWholeName(words)) return items
        val found = last.portion.food
        val food = predictor.likeliestNamed(words, before.map { PlateItem(it.key, it.name) })?.let { foods.get(it) }
            ?: (listOf(found) + last.othersLikeliestFirst).firstOrNull { other -> before.none { it.key == other.key } }
        if (food == null || food.key == found.key) return items
        val state = foods.everyday(MostEaten.beginningWith(words).filter { it.key == food.key }).askedStates[food.key]
        return items.dropLast(1) + reader.choose(last, food, state = state, before = items[items.lastIndex - 1])
    }

    /** "A bowl of c" is on its way to cornflakes, and "a glass of o" to orange juice. */
    suspend fun search(said: SaidFood): SearchResults {
        val found = reader.search(said.name)
        val words = SearchText.queryWords(said.name)
        if (said.amount.isEmpty || MostEaten.isWholeName(words)) return found
        val likely = foods.everyday(MostEaten.beginningWith(words, among = MostEaten.saidWith(said.amount)))
        return found.copy(foods = (likely.foods + found.foods).distinctBy { it.key }, askedStates = found.askedStates + likely.askedStates)
    }

    /** What [amount] is likely about: what was last logged like that from [usual], then what most people have like that. 180 g is chicken, and hardly ever dry oats. */
    suspend fun search(amount: SaidAmount, usual: List<DiaryEntryEntity>): SearchResults {
        val everyday = foods.everyday(MostEaten.saidWith(amount))
        val own = usual.filter { it.isCountedLike(amount) }.mapNotNull { entry -> foods.get(entry.foodKey)?.let { it to entry.grams } }
        val likely = own + everyday.foods.map { it to Portion.initial(it, StateKind.Uncooked).grams }
        val weight = amount.grams.takeIf { amount.unit == null }
        val (sensible, unusual) = likely.distinctBy { (food, _) -> food.key }.partition { (_, usualWeight) -> weight == null || weight.isAbout(usualWeight) }
        return everyday.copy(foods = (sensible + unusual).map { (food, _) -> food }.take(MOST_SHOWN), askedStates = everyday.askedStates - own.map { (food, _) -> food.key }.toSet())
    }

    private fun Double.isAbout(usual: Double) = this in usual / MOST_TIMES_THE_USUAL..usual * MOST_TIMES_THE_USUAL

    private fun DiaryEntryEntity.isCountedLike(amount: SaidAmount): Boolean {
        val measure = Measure(measureId, measureLabel, grams, MeasurePrecision.Exact)
        val unit = amount.unit
        return when {
            unit != null -> unit in SearchText.words(measureLabel)
            amount.grams != null -> measure.isWeight && isLiquid == amount.isPoured
            else -> measure.isPiece
        }
    }

    private companion object {
        const val MOST_SHOWN = 20
        const val MOST_TIMES_THE_USUAL = 2.0
    }
}
