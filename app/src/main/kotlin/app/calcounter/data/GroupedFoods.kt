package app.calcounter.data

import app.calcounter.data.catalog.CatalogHit
import app.calcounter.domain.Food
import app.calcounter.domain.FoodRanker
import app.calcounter.domain.SearchText
import app.calcounter.domain.Synonyms

/**
 * Search results in which near-identical foods share a row: one "Apple" instead of thirty shops' apples.
 *
 * @property kinds the brands and varieties behind an everyday food, by its key.
 */
data class GroupedFoods(val foods: List<Food>, val kinds: Map<String, List<Food>>)

/**
 * Puts brands and varieties behind the everyday food they hardly differ from, at the place of the best of them.
 *
 * @param stapleOf the everyday food that a food may share a row with, or null when it needs its own.
 */
fun List<Food>.groupKinds(stapleOf: (Food) -> Food?): GroupedFoods {
    val shared = mapNotNull { food -> stapleOf(food)?.let { it to food } }.groupBy({ it.first }, { it.second }).filterValues { it.size >= FEWEST_TO_SHARE }
    val foods = map { food -> stapleOf(food)?.takeIf { it in shared } ?: food }.distinctBy { it.key }
    return GroupedFoods(foods, shared.mapKeys { (staple, _) -> staple.key })
}

private const val FEWEST_TO_SHARE = 2

/** The words that name a maker. Whoever types "heinz beans" wants those, not whichever baked beans. */
fun brandsIn(words: List<String>, hits: List<CatalogHit>): List<String> {
    val brands = hits.map { hit -> SearchText.words(hit.food.brand.orEmpty()).map(Synonyms::canonical) }
    return words.filterIndexed { index, word ->
        val isStillTyped = index == words.lastIndex && word.length >= FoodRanker.TELLING_LENGTH
        val makers = brands.count { brand -> Synonyms.canonical(word) in brand || isStillTyped && brand.any { it.startsWith(word) } }
        makers > hits.size * SHARE_OF_A_MAKER
    }
}

/** Some brand or other is called "Free Range", which doesn't make those words a brand among eggs. */
private const val SHARE_OF_A_MAKER = 0.1
