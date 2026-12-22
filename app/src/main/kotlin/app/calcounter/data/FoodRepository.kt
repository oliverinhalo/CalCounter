package app.calcounter.data

import app.calcounter.data.catalog.CatalogHit
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.CalibrationEntity
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.FavouriteEntity
import app.calcounter.data.db.OwnFoodEntity
import app.calcounter.data.db.toColumns
import app.calcounter.data.remote.OpenFoodFacts
import app.calcounter.domain.CommonNames
import app.calcounter.domain.Condition
import app.calcounter.domain.CookedAs
import app.calcounter.domain.CookingGuide
import app.calcounter.domain.CookingPlan
import app.calcounter.domain.CookingRules
import app.calcounter.domain.Food
import app.calcounter.domain.FoodRanker
import app.calcounter.domain.FoodState
import app.calcounter.domain.Provenance
import app.calcounter.domain.SearchCandidate
import app.calcounter.domain.SearchText
import app.calcounter.domain.StateKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * @property states the state that was asked for, by food key: "grilled" in "grilled salmon".
 * @property everyday keys of the staples and the user's own foods, as opposed to products and rarities.
 * @property kinds the brands and varieties that share a row with an everyday food, by its key.
 */
data class SearchResults(
    val foods: List<Food>,
    val correctedQuery: String? = null,
    val states: Map<String, FoodState> = emptyMap(),
    val everyday: Set<String> = emptySet(),
    val kinds: Map<String, List<Food>> = emptyMap(),
    /** True when nothing has all the words, so these are only the nearest. */
    val isPartial: Boolean = false,
)

/** One place to find any food: the shipped catalogue, the user's own foods, saved meals and online lookups. */
class FoodRepository(
    private val database: DiaryDatabase,
    private val catalog: FoodCatalog,
    private val online: OpenFoodFacts,
    private val savedMeals: SavedMealRepository,
) {
    suspend fun search(query: String): SearchResults = withContext(Dispatchers.Default) {
        val words = SearchText.queryWords(query)
        if (words.isEmpty()) return@withContext SearchResults(emptyList())
        val uses = database.diary().useCounts().associate { it.foodKey to it.times }
        val whole = find(words, uses)
        val (condition, rest) = Condition.split(words) ?: return@withContext whole
        // "Grilled salmon" is salmon weighed grilled, unless there's an everyday food by that whole name, like roast chicken.
        val described = CommonNames.of(words).isNotEmpty() ||
            whole.foods.firstOrNull()?.let { it.key in whole.everyday && FoodRanker.covers(words, it.name) && FoodRanker.isThatKind(words, it.name) } == true
        val states = LinkedHashMap<String, FoodState>()
        val undescribed = find(rest, uses)
        val inState = undescribed.foods.filter { food ->
            Condition.state(food, condition)?.takeIf { FoodRanker.covers(rest, food.name) || food.key in CommonNames.of(rest) }?.let { states[food.key] = it } != null
        }
        whole.foods.forEach { food -> Condition.state(food, condition)?.let { states[food.key] = it } }
        val foods = if (described) whole.foods.take(1) + inState + whole.foods else inState + whole.foods
        SearchResults(foods.distinctBy { it.key }, whole.correctedQuery.takeIf { inState.isEmpty() }, states, whole.everyday, whole.kinds + undescribed.kinds, whole.isPartial && inState.isEmpty())
    }

    private suspend fun find(words: List<String>, uses: Map<String, Int>): SearchResults {
        val catalogue = catalog.search(words)
        val rankingWords = catalogue.corrected ?: words
        val common = CommonNames.of(rankingWords)

        val personal = (database.foods().allOwn().map { it.toFood() } + savedMeals.asFoods()).filter { food ->
            val text = SearchText.words("${food.name} ${food.brand.orEmpty()}")
            rankingWords.all { word -> text.any { it.startsWith(word) } }
        }
        val candidates = common.mapNotNull { catalog.get(it) }.map { it to 1.0 } + personal.map { it to PERSONAL_PRIOR } + catalogue.hits.map { it.food to it.prior }
        val ranked = candidates
            .distinctBy { it.first.key }
            .map { (food, prior) ->
                val candidate = SearchCandidate(food.name, food.brand, prior, uses[food.key] ?: 0, common.indexOf(food.key).takeIf { it >= 0 })
                food to FoodRanker.score(rankingWords, candidate)
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinctBy(::looksTheSame)
        val grouped = group(ranked, catalogue.hits.filter { it.food.key !in uses }, brandsIn(rankingWords, catalogue.hits))
        val foods = grouped.foods.take(RESULT_LIMIT)
        return SearchResults(
            foods = regularFirst(foods, rankingWords, common, uses),
            correctedQuery = catalogue.corrected?.joinToString(" "),
            everyday = candidates.filter { it.second >= 1.0 }.map { it.first.key }.toSet() + grouped.kinds.keys,
            kinds = grouped.kinds,
            isPartial = catalogue.isPartial && common.isEmpty() && personal.isEmpty(),
        )
    }

    /** @param brands words that ask for one maker, whose products then keep their own rows. */
    private suspend fun group(ranked: List<Food>, hits: List<CatalogHit>, brands: List<String>): GroupedFoods {
        val staples = hits.mapNotNull { it.kindOf }.distinct().mapNotNull { catalog.get(it) }.filter { FoodRanker.covers(brands, it.name) }.associateBy { it.key }
        val stapleOf = hits.mapNotNull { hit -> staples[hit.kindOf]?.let { hit.food.key to it } }.toMap()
        return ranked.groupKinds { stapleOf[it.key] }
    }

    /** Whoever always has oat milk means that by "milk", whatever everyone else means. */
    private fun regularFirst(ranked: List<Food>, words: List<String>, common: List<String>, uses: Map<String, Int>): List<Food> {
        if (common.isEmpty()) return ranked
        fun times(key: String) = uses[key] ?: 0
        val regular = ranked.filter { it.category != MIXED_DISH && FoodRanker.covers(words, "${it.name} ${it.brand.orEmpty()}") }.maxByOrNull { times(it.key) } ?: return ranked
        val isRegular = times(regular.key) >= REGULAR && times(regular.key) > common.maxOf(::times)
        return if (isRegular) listOf(regular) + (ranked - regular) else ranked
    }

    /** Open Food Facts holds many copies of popular products; showing one of each is enough. */
    private fun looksTheSame(food: Food): Any =
        if (food.barcode == null) food.key
        else Triple(SearchText.words(food.name).toSet(), SearchText.words(food.brand.orEmpty()), (food.defaultState.per100.kcal / 10).toInt())

    /** The brands and varieties of [staple]: those that were searched for, then the best known. */
    suspend fun kindsOf(staple: Food, searchedFor: List<Food>): List<Food> =
        (searchedFor + catalog.kindsOf(staple, KINDS_LIMIT)).distinctBy(::looksTheSame).take(KINDS_LIMIT)

    suspend fun searchOnline(query: String): List<Food> = online.search(query)

    suspend fun get(key: String): Food? = when {
        key.startsWith(SavedMealRepository.PREFIX) -> savedMeals.asFood(key)
        else -> database.foods().own(key)?.toFood() ?: catalog.get(key)
    }

    suspend fun getAll(keys: Collection<String>): Map<String, Food> = keys.mapNotNull { get(it) }.associateBy { it.key }

    /** Looks on the phone first and online only when that fails. Throws IOException when offline and unknown. */
    suspend fun byBarcode(raw: String): Food? {
        val codes = barcodeForms(raw)
        database.foods().byBarcode(codes)?.let { return it.toFood() }
        catalog.byBarcode(codes)?.let { return it }
        return online.product(raw)?.also { keep(it) }
    }

    /** Stores an online product so it works offline from now on. */
    suspend fun keep(food: Food) {
        if (food.key.startsWith(FoodCatalog.PRODUCT) && catalog.get(food.key) == null) save(food)
    }

    suspend fun save(food: Food) = database.foods().upsert(food.toEntity())

    suspend fun deleteOwn(key: String) = database.foods().deleteOwn(key)

    fun observeOwn(): Flow<List<Food>> = database.foods().observeOwn().map { rows -> rows.map { it.toFood() } }

    fun observeFavouriteKeys(): Flow<List<String>> = database.foods().observeFavourites().map { rows -> rows.map { it.foodKey } }

    suspend fun setFavourite(key: String, favourite: Boolean) {
        if (favourite) database.foods().insert(FavouriteEntity(key, System.currentTimeMillis())) else database.foods().deleteFavourite(key)
    }

    fun observeCalibrations(key: String): Flow<Map<String, Double>> =
        database.foods().observeCalibrations(key).map { rows -> rows.associate { it.measureId to it.grams } }

    suspend fun calibrations(key: String): Map<String, Double> = database.foods().calibrations(key).associate { it.measureId to it.grams }

    suspend fun calibrate(foodKey: String, measureId: String, grams: Double?) {
        if (grams == null) database.foods().deleteCalibration(foodKey, measureId)
        else database.foods().upsert(CalibrationEntity(foodKey, measureId, grams))
    }

    /** How foods of one kind were cooked before, newest first. */
    suspend fun cookedBefore(type: CookedAs): List<CookingPlan> =
        database.diary().lastCooked(REMEMBERED_COOKING).filter { CookedAs.byName(it.name) == type }.mapNotNull { it.cooking?.toPlan() }

    /** The fats, seasonings and sauces that cooking adds, by key. */
    suspend fun pantry(): Map<String, Food> = getAll(CookingGuide.fats + CookingGuide.SALT + CookingGuide.PEPPER + CookingGuide.sauces)

    suspend fun lastUse(key: String): DiaryEntryEntity? = database.diary().lastUse(key)

    companion object {
        private const val PERSONAL_PRIOR = 1.0
        private const val REGULAR = 2
        private const val REMEMBERED_COOKING = 200
        private const val MIXED_DISH = "MR"
        private const val RESULT_LIMIT = 80
        private const val KINDS_LIMIT = 60

        /** The same product may be stored as UPC-A (12 digits) or EAN-13 with a leading zero. */
        internal fun barcodeForms(raw: String): List<String> {
            val digits = raw.filter(Char::isDigit)
            return listOf(digits, digits.padStart(13, '0'), digits.trimStart('0')).filter { it.isNotEmpty() }.distinct()
        }

        fun OwnFoodEntity.toFood(): Food = CookingRules.withCookedState(
            Food(
                key = key, name = name, brand = brand, barcode = barcode, category = category, isLiquid = isLiquid,
                states = listOf(FoodState(null, StateKind.AsEaten, per100.toDomain(), provenance = provenance)),
                servingGrams = servingGrams, servingLabel = servingLabel, packGrams = packGrams,
            ),
        )

        /** Only the state printed on the pack is stored; a converted cooked state is worked out again when read. */
        fun Food.toEntity() = OwnFoodEntity(
            key = key, name = name, brand = brand, barcode = barcode, category = category, isLiquid = isLiquid,
            provenance = defaultState.provenance.takeUnless { it == Provenance.Converted } ?: Provenance.Label,
            per100 = defaultState.per100.toColumns(),
            servingGrams = servingGrams, servingLabel = servingLabel, packGrams = packGrams, updatedAt = System.currentTimeMillis(),
        )
    }
}
