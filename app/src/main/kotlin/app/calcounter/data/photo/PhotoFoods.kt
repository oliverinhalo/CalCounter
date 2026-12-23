package app.calcounter.data.photo

import android.graphics.Bitmap
import app.calcounter.data.FoodRepository
import app.calcounter.data.MealReader
import app.calcounter.data.Portion
import app.calcounter.data.ReadItem
import app.calcounter.data.SavedMealRepository
import app.calcounter.domain.Brands
import app.calcounter.domain.CommonNames
import app.calcounter.domain.Condition
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasurePrecision
import app.calcounter.domain.PackText
import app.calcounter.domain.PhotoQuestion
import app.calcounter.domain.PhotoSize
import app.calcounter.domain.PrintedBrand
import app.calcounter.domain.ProductMatch
import app.calcounter.domain.Provenance
import app.calcounter.domain.SaidFood
import app.calcounter.domain.SearchText
import app.calcounter.domain.SeenFood
import app.calcounter.domain.StateKind
import app.calcounter.domain.TextBox
import app.calcounter.domain.isCalled
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn

/**
 * @property step what is being done, until it's finished.
 * @property problem why the photo helped less than it should have.
 */
data class PhotoFindings(val items: List<ReadItem>, val step: String? = null, val problem: String? = null)

/** Telling what a food is, is hard for a model and easy for a person. So the photo only has to add the brands and sizes to what was named. */
class PhotoFoods(private val meals: MealReader, private val foods: FoodRepository, private val estimator: suspend () -> PhotoEstimator) {
    private class Match(val index: Int, val brand: PrintedBrand, val score: Double, val productsBestFirst: List<Food>)

    fun find(photo: Bitmap, printed: suspend () -> List<TextBox>, named: String, plateCm: Int): Flow<PhotoFindings> = channelFlow {
        val said = meals.read(named)
        send(PhotoFindings(said, "Reading the packs"))
        val print = PackText(printed())
        val withBrands = recognise(said, emptyMap(), print)
        send(PhotoFindings(withBrands, "Looking at the photo"))
        val asked = said.indices.filter { said[it] !is ReadItem.Calories }
        try {
            val seen = estimator().estimate(photo, PhotoQuestion(asked.map { said[it].said.name }, plateCm, print.largestFirst)) { step -> trySend(PhotoFindings(withBrands, step)) }
            val items = if (said.isEmpty()) identify(seen, print) else recognise(said, seen.mapNotNull { food -> food.number?.let { asked.getOrNull(it - 1) }?.let { it to food } }.toMap(), print)
            send(PhotoFindings(items))
        } catch (e: EstimateException) {
            send(PhotoFindings(withBrands, problem = e.message))
        }
    }.flowOn(Dispatchers.Default)

    private suspend fun identify(seen: List<SeenFood>, print: PackText): List<ReadItem> {
        val items = mutableListOf<ReadItem>()
        val named = seen.filter { it.name != null }
        named.forEach { food -> items += identify(food, items.count { it.said.name == food.name }) }
        return recognise(items, named.withIndex().associate { it.index to it.value }, print)
    }

    private suspend fun identify(seen: SeenFood, timesBefore: Int): ReadItem {
        val name = seen.name.orEmpty()
        val item = meals.find(SaidFood(name, timesSaidBefore = timesBefore))
        val estimated = seen.per100 ?: return item
        if (item is ReadItem.Found && item.portion.food.stateLike(seen).per100.kcal.isNear(estimated.kcal)) return item
        val state = if (seen.isCooked == true) FoodState("Cooked", StateKind.Cooked, estimated, provenance = Provenance.Estimated) else FoodState(null, StateKind.AsEaten, estimated, provenance = Provenance.Estimated)
        val food = Food(key = "photo:" + name.lowercase(), name = name.replaceFirstChar(Char::uppercase), states = listOf(state))
        val others = when (item) {
            is ReadItem.Found -> listOf(item.portion.food) + item.othersLikeliestFirst
            is ReadItem.Unknown -> item.nearest
            is ReadItem.Calories -> emptyList()
        }
        return ReadItem.Found(item.said, Portion(food, state, Measure(Measure.GRAMS, "g", 1.0, MeasurePrecision.Rough), seen.grams ?: 100.0), others, isAmountGuessed = true)
    }

    private suspend fun recognise(items: List<ReadItem>, seenByIndex: Map<Int, SeenFood>, print: PackText): List<ReadItem> {
        val known = foods.brands()
        val printed = print.brands(known)
        val matches = items.flatMapIndexed { index, item -> matches(index, item, seenByIndex[index], print, printed, known) }.sortedByDescending { it.score }
        val result = items.toMutableList()
        val waiting = items.indices.toMutableSet()
        val unclaimed = printed.toMutableList()
        for (match in matches) {
            val pack = if (match.brand.box == null) match.brand else unclaimed.firstOrNull { it.name == match.brand.name } ?: continue
            if (!waiting.remove(match.index)) continue
            unclaimed -= pack
            result[match.index] = withProduct(items[match.index], match, seenByIndex[match.index], print.weightOn(match.productsBestFirst.first(), pack, printed))
        }
        waiting.forEach { index -> seenByIndex[index]?.let { result[index] = withSeenSize(items[index], it) } }
        return result
    }

    private suspend fun matches(index: Int, item: ReadItem, seen: SeenFood?, print: PackText, printed: List<PrintedBrand>, known: Brands): List<Match> {
        if (item is ReadItem.Calories) return emptyList()
        val usual = (item as? ReadItem.Found)?.portion?.food
        val isBrandSaid = CommonNames.likeliestKeys(SearchText.queryWords(item.said.name)).isEmpty()
        val certain = known.findIn(item.said.name).firstOrNull()?.takeIf { isBrandSaid } ?: seen?.onPack?.let(known::findIn)?.firstOrNull()
        val brands = if (certain != null) listOf(printed.find { it.name == certain } ?: PrintedBrand(certain, null)) else printed.distinctBy { it.name }
        val words = print.words + SearchText.words(seen?.onPack.orEmpty())
        return brands.mapNotNull { brand ->
            val match = ProductMatch(item.said.name, usual, brand.name, words) { print.weightOn(it, brand, printed) }
            val scored = productsOf(brand.name, item.said.name, seen?.onPack).mapNotNull { food -> match.score(food)?.takeIf { it >= 0 }?.let { food to it } }.sortedByDescending { it.second }
            scored.firstOrNull()?.let { (_, score) -> Match(index, brand, if (certain != null) score + CERTAIN else score, scored.map { it.first }) }
        }
    }

    private fun PackText.weightOn(product: Food, brand: PrintedBrand, all: List<PrintedBrand>): Double? = weightBeside(brand, all) { product.isCalled(SearchText.words(it)) }

    private suspend fun productsOf(brand: String, name: String, onPack: String?): List<Food> {
        val withoutBrand = (SearchText.words(name) - SearchText.words(brand).toSet()).joinToString(" ")
        val moreThanBrand = onPack?.takeIf { SearchText.words(it).size > SearchText.words(brand).size }
        return listOfNotNull(moreThanBrand, "$brand $withoutBrand", brand).flatMap { meals.search(it).foods }.distinctBy { it.key }.filter { !it.key.startsWith(SavedMealRepository.PREFIX) }
    }

    private suspend fun withProduct(item: ReadItem, match: Match, seen: SeenFood?, printedGrams: Double?): ReadItem {
        val product = match.productsBestFirst.first()
        val chosen = meals.choose(item, product)
        val found = chosen.copy(othersLikeliestFirst = (match.productsBestFirst.drop(1).take(OTHER_PRODUCTS) + chosen.othersLikeliestFirst).distinctBy { it.key })
        if (!item.said.amount.isEmpty) return found
        val measures = meals.measures(product, found.portion.state)
        printedGrams?.let { PhotoSize.ofPack(product, measures, it) }?.let { return meals.withAmount(found, it).copy(isSizeFromPack = true) }
        if (seen?.grams != null) return withSeenSize(found, seen)
        val usualGrams = (item as? ReadItem.Found)?.portion?.grams
        val isAmountKnown = !product.isWeightKnown || found.portion.grams != GRAMS_WHEN_NOTHING_IS_KNOWN || usualGrams == null
        return if (isAmountKnown) found else meals.withAmount(found, PhotoSize.nearest(measures, usualGrams, usualGrams..usualGrams)).copy(isAmountGuessed = true)
    }

    private suspend fun withSeenSize(item: ReadItem, seen: SeenFood): ReadItem {
        val grams = seen.grams
        if (item !is ReadItem.Found || !item.said.amount.isEmpty || grams == null) return item
        val food = item.portion.food
        if (!food.isWeightKnown) return item
        val shown = food.stateLike(seen)
        if (!isBelievable(kcal = shown.per100.kcal * grams / 100, usualKcal = item.portion.nutrients.kcal)) return item
        val isStateSaid = item.said.cooking != null || Condition.split(SearchText.queryWords(item.said.name)) != null
        val inShownState = if (isStateSaid) item else item.copy(portion = item.portion.copy(state = shown))
        val state = inShownState.portion.state
        // The scale of the estimate is what the photo shows, which is the cooked weight even of something that is logged raw.
        val perShownGram = food.convertGrams(1.0, shown, state) ?: 1.0
        val likely = seen.likelyGrams?.let { it.start * perShownGram..it.endInclusive * perShownGram } ?: (grams * perShownGram).let { it..it }
        return meals.withAmount(inShownState, PhotoSize.nearest(meals.measures(food, state), grams * perShownGram, likely)).copy(isAmountGuessed = true)
    }

    /** A small model sometimes takes a bag of crisps for a kilogram. */
    private fun isBelievable(kcal: Double, usualKcal: Double) = usualKcal < NEXT_TO_NOTHING_KCAL || kcal in usualKcal / FAR_FROM_USUAL..usualKcal * FAR_FROM_USUAL

    private fun Food.stateLike(seen: SeenFood): FoodState {
        if (!hasCookingChoice) return defaultState
        val kind = if (seen.isCooked == false) StateKind.Uncooked else StateKind.Cooked
        val states = states.filter { it.kind == kind }
        return if (seen.per100 == null) states.first() else states.minBy { abs(it.per100.kcal - seen.per100!!.kcal) }
    }

    private fun Double.isNear(estimated: Double) = abs(this - estimated) <= maxOf(30.0, 0.4 * estimated)

    private companion object {
        const val CERTAIN = 10.0
        const val OTHER_PRODUCTS = 8
        const val NEXT_TO_NOTHING_KCAL = 10.0
        const val FAR_FROM_USUAL = 6.0
        const val GRAMS_WHEN_NOTHING_IS_KNOWN = 100.0
    }
}
