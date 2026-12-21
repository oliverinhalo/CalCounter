package app.calcounter.data

import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.CalibrationEntity
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.FavouriteEntity
import app.calcounter.data.db.OwnFoodEntity
import app.calcounter.data.db.toColumns
import app.calcounter.data.remote.OpenFoodFacts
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

data class SearchResults(val foods: List<Food>, val correctedQuery: String? = null)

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
        val catalogue = catalog.search(query)
        val rankingWords = catalogue.correctedQuery?.let(SearchText::queryWords) ?: words

        val personal = (database.foods().allOwn().map { it.toFood() } + savedMeals.asFoods()).filter { food ->
            val text = SearchText.words("${food.name} ${food.brand.orEmpty()}")
            rankingWords.all { word -> text.any { it.startsWith(word) } }
        }
        val candidates = personal.map { it to PERSONAL_PRIOR } + catalogue.hits.map { it.food to it.prior }
        val ranked = candidates
            .distinctBy { it.first.key }
            .map { (food, prior) -> food to FoodRanker.score(rankingWords, SearchCandidate(food.name, food.brand, prior, uses[food.key] ?: 0)) }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinctBy(::looksTheSame)
            .take(RESULT_LIMIT)
        SearchResults(ranked, catalogue.correctedQuery)
    }

    /** Open Food Facts holds many copies of popular products; showing one of each is enough. */
    private fun looksTheSame(food: Food): Any =
        if (food.barcode == null) food.key
        else Triple(SearchText.words(food.name).toSet(), SearchText.words(food.brand.orEmpty()), (food.defaultState.per100.kcal / 10).toInt())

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

    suspend fun calibrate(foodKey: String, measureId: String, grams: Double?) {
        if (grams == null) database.foods().deleteCalibration(foodKey, measureId)
        else database.foods().upsert(CalibrationEntity(foodKey, measureId, grams))
    }

    suspend fun lastUse(key: String): DiaryEntryEntity? = database.diary().lastUse(key)

    companion object {
        private const val PERSONAL_PRIOR = 1.0
        private const val RESULT_LIMIT = 80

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
