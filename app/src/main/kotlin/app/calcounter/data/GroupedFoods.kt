package app.calcounter.data

import app.calcounter.data.catalog.CatalogHit
import app.calcounter.domain.Food
import app.calcounter.domain.FoodRanker
import app.calcounter.domain.SearchText
import app.calcounter.domain.Synonyms
import kotlin.math.abs
import kotlin.math.max

/** One "Apple" instead of thirty shops' apples, which are in [kindsByStaple] under its key. */
data class GroupedFoods(val foods: List<Food>, val kindsByStaple: Map<String, List<Food>>)

/** Puts foods that hardly differ from a staple behind it, at the place of the best of them. */
fun List<Food>.sharingRows(stapleOf: (Food) -> Food?): GroupedFoods {
    val shared = mapNotNull { food -> stapleOf(food)?.let { it to food } }.groupBy({ it.first }, { it.second }).filterValues { it.size >= FEWEST_TO_SHARE }
    val foods = map { food -> stapleOf(food)?.takeIf { it in shared } ?: food }.distinctBy { it.key }
    return GroupedFoods(foods, shared.mapKeys { (staple, _) -> staple.key })
}

private const val FEWEST_TO_SHARE = 2

/** Whoever types "heinz beans" wants those, not whichever baked beans. */
fun brandsIn(words: List<String>, hits: List<CatalogHit>): List<String> {
    val brands = hits.map { hit -> SearchText.words(hit.food.brand.orEmpty()).map(Synonyms::canonical) }
    return words.filterIndexed { index, word ->
        val isStillTyped = index == words.lastIndex && word.length >= FoodRanker.SHORTEST_TELLING_BEGINNING
        val makers = brands.count { brand -> Synonyms.canonical(word) in brand || isStillTyped && brand.any { it.startsWith(word) } }
        makers > hits.size * LEAST_SHARE_OF_A_BRAND
    }
}

/** Some brand is called "Free Range", which doesn't make those words a brand among eggs. */
private const val LEAST_SHARE_OF_A_BRAND = 0.1

/** Somebody's "Cheese" without a brand helps nobody who can have the everyday one. It's still found by its barcode. */
fun Food.saysNoMoreThan(words: List<String>): Boolean {
    val said = words.map(Synonyms::canonical)
    return barcode != null && brand.isNullOrBlank() && SearchText.queryWords(name).all { Synonyms.canonical(it) in said }
}

/** Many products have a barcode for each size of pack, with figures that were typed in anew. The first of them stays. */
fun List<Food>.withoutCopies(): List<Food> {
    val shown = HashMap<Any, MutableList<Double>>()
    return filter { food ->
        if (food.barcode == null) return@filter true
        val brand = SearchText.words(food.brand.orEmpty()).toSet()
        val alike = shown.getOrPut(SearchText.words(food.name).toSet() - brand to brand) { mutableListOf() }
        val energy = food.defaultState.per100.kcal
        alike.none { abs(it - energy) <= max(LEAST_TELLING_KCAL, it * LEAST_TELLING_SHARE) }.also { isNew -> if (isNew) alike += energy }
    }
}

private const val LEAST_TELLING_KCAL = 10.0
private const val LEAST_TELLING_SHARE = 0.1
