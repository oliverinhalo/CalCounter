package app.calcounter.data

import app.calcounter.data.SavedMealRepository.Companion.toFood
import app.calcounter.data.catalog.CatalogHit
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.CalibrationEntity
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.FavouriteEntity
import app.calcounter.data.db.FoodUse
import app.calcounter.data.db.OwnFoodEntity
import app.calcounter.data.db.SavedMealItemEntity
import app.calcounter.data.db.toColumns
import app.calcounter.data.remote.OpenFoodFacts
import app.calcounter.domain.Brands
import app.calcounter.domain.CommonNames
import app.calcounter.domain.Condition
import app.calcounter.domain.CookedAs
import app.calcounter.domain.CookingGuide
import app.calcounter.domain.CookingPlan
import app.calcounter.domain.CookingRules
import app.calcounter.domain.Expectation
import app.calcounter.domain.Food
import app.calcounter.domain.FoodRanker
import app.calcounter.domain.FoodState
import app.calcounter.domain.MeasureCatalog
import app.calcounter.domain.MostEaten
import app.calcounter.domain.Provenance
import app.calcounter.domain.SearchCandidate
import app.calcounter.domain.SearchText
import app.calcounter.domain.StateKind
import app.calcounter.domain.Synonyms
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * @property askedStates by food key, such as "grilled" for salmon after a search for "grilled salmon".
 * @property everydayKeys staples and the user's own foods, as opposed to products and rarities.
 * @property kindsByStaple the brands and varieties that share a row with an everyday food, by its key.
 */
data class SearchResults(
    val foods: List<Food>,
    val correctedQuery: String? = null,
    val askedStates: Map<String, FoodState> = emptyMap(),
    val everydayKeys: Set<String> = emptySet(),
    val kindsByStaple: Map<String, List<Food>> = emptyMap(),
    val hasOnlyNearMatches: Boolean = false,
)

/** @property grams what the whole meal weighs, or counts as where nobody knows. */
data class MealContents(val foods: List<DiaryEntryEntity>, val grams: Double) {
    fun inPortion(portionGrams: Double): List<DiaryEntryEntity> = foods.map { it.scaled(portionGrams / grams) }
}

class FoodRepository(
    private val database: DiaryDatabase,
    private val catalog: FoodCatalog,
    private val online: OpenFoodFacts,
    private val savedMeals: SavedMealRepository,
) {
    @Volatile private var knownBrands: Brands? = null

    suspend fun search(query: String): SearchResults = withContext(Dispatchers.Default) {
        val words = SearchText.queryWords(query)
        if (words.isEmpty()) return@withContext SearchResults(emptyList())
        val uses = database.diary().useCounts().associateBy { it.foodKey }
        val whole = find(words, uses)
        val (condition, rest) = Condition.split(words) ?: return@withContext whole
        val plain = find(rest, uses)
        val meant = CommonNames.likeliestKeys(rest)
        val states = LinkedHashMap(whole.askedStates)
        fun List<Food>.measuredLikeThat() = filter { food -> Condition.stateOf(food, condition)?.let { states[food.key] = it } != null }

        val measured = plain.foods.filter { FoodRanker.hasEveryWord(rest, it.name) || it.key in meant }.measuredLikeThat()
        whole.foods.measuredLikeThat()
        val isFoodOfItsOwn = whole.beginWithEverydayFoodNamed(words)
        val hasOnlyOtherStates = !isFoodOfItsOwn && plain.beginWithEverydayFoodNamed(rest) && measured.none { CommonNames.isMeantBy(rest, it) }
        val closest = plain.foods.filterIndexed { index, food -> index == 0 || food.key in meant }.takeIf { hasOnlyOtherStates }
            ?.firstNotNullOfOrNull { food -> Condition.closestStateOf(food, condition)?.let { food to it } }
        closest?.let { (food, state) -> states[food.key] = state }

        val inState = listOfNotNull(closest?.first) + measured
        val foods = if (isFoodOfItsOwn) whole.foods.take(1) + inState + whole.foods else inState + whole.foods
        SearchResults(
            foods.distinctBy { it.key }, whole.correctedQuery.takeIf { inState.isEmpty() }, states, whole.everydayKeys,
            whole.kindsByStaple.withKindsOf(plain.kindsByStaple), whole.hasOnlyNearMatches && inState.isEmpty(),
        )
    }

    /** "Roast chicken" is a food of its own, while "grilled salmon" is salmon that was weighed grilled. */
    private fun SearchResults.beginWithEverydayFoodNamed(words: List<String>): Boolean {
        val first = foods.firstOrNull() ?: return false
        return CommonNames.likeliestKeys(words).isNotEmpty() || first.key in everydayKeys && FoodRanker.hasEveryWord(words, first.name) && FoodRanker.isThatKind(words, first.name)
    }

    private class Expected(val food: Food, val isWordFinished: Boolean, val state: FoodState? = null)

    /** What the words are probably the beginning of: what's eaten often on this phone, then what most people eat. */
    private suspend fun expectedFrom(words: List<String>, uses: Map<String, FoodUse>): List<Expected> {
        val lastWord = Synonyms.canonical(words.last())
        fun hasLastWord(name: List<String>) = name.any { Synonyms.canonical(it) == lastWord }

        val habits = uses.values.filter { it.times >= FEWEST_TIMES_FOR_A_HABIT }.sortedByDescending { it.times }.map { it to SearchText.words("${it.name} ${it.brand.orEmpty()}") }
            .filter { (_, name) -> words.all { word -> name.any { it.startsWith(word) } } }.take(HABITS_EXPECTED)
            .mapNotNull { (use, name) -> get(use.foodKey)?.let { Expected(it, hasLastWord(name)) } }
        val everyday = MostEaten.beginningWith(words).take(EVERYDAY_FOODS_EXPECTED).mapNotNull { name -> catalog.get(name.key)?.let { Expected(it, hasLastWord(name.words), it.stateIn(name)) } }
        return (habits + everyday).distinctBy { it.food.key }
    }

    /** Toast is bread, but toasted. */
    private fun Food.stateIn(name: MostEaten.Name): FoodState? = Condition.split(name.words)?.let { (condition, _) -> Condition.stateOf(this, condition) }

    suspend fun everyday(names: List<MostEaten.Name>): SearchResults = withContext(Dispatchers.Default) {
        val found = names.mapNotNull { name -> catalog.get(name.key)?.let { it to it.stateIn(name) } }.distinctBy { (food, _) -> food.key }
        SearchResults(found.map { (food, _) -> food }, askedStates = found.mapNotNull { (food, state) -> state?.let { food.key to it } }.toMap())
    }

    private suspend fun find(words: List<String>, uses: Map<String, FoodUse>): SearchResults {
        val catalogue = catalog.search(words)
        val rankingWords = catalogue.corrected ?: words
        val isNameOfEverydayFood = catalogue.hits.any { it.likelihood >= 1.0 && FoodRanker.hasEveryWord(rankingWords, it.food.name) && FoodRanker.isThatKind(rankingWords, it.food.name) }
        val common = CommonNames.likeliestKeys(rankingWords).ifEmpty { CommonNames.knownFor(rankingWords) }
            .ifEmpty { if (isNameOfEverydayFood) emptyList() else CommonNames.likeliestKeysInRecipes(rankingWords) }
        val expected = expectedFrom(rankingWords, uses)
        val expectations = expected.withIndex().associate { (place, it) -> it.food.key to Expectation(place, isBehindFoodsOfThatName = !it.isWordFinished && common.isEmpty()) }

        val personal = (database.foods().allOwn().map { it.toFood() } + savedMeals.asFoods()).filter { food ->
            val text = SearchText.words("${food.name} ${food.brand.orEmpty()}")
            rankingWords.all { word -> text.any { it.startsWith(word) } }
        }
        val hasEveryday = common.isNotEmpty() || catalogue.hits.any { it.likelihood >= 1.0 && FoodRanker.hasEveryWord(rankingWords, it.food.name) }
        // Somebody's "Cheese" without a brand helps nobody who can have the everyday one. It's still found by its barcode.
        val hits = if (hasEveryday) catalogue.hits.filterNot { it.food.barcode != null && it.food.brand.isNullOrBlank() && it.food.key !in uses && it.food.saysNoMoreThan(rankingWords) } else catalogue.hits
        val candidates = common.mapNotNull { catalog.get(it) }.map { it to 1.0 } + personal.map { it to LIKELIHOOD_OF_OWN_FOOD } + hits.map { it.food to it.likelihood } +
            expected.map { it.food to if (it.food.barcode == null) 1.0 else LIKELIHOOD_OF_A_HABIT }
        val wantedBrand = brandsIn(rankingWords, catalogue.hits)
        val usualEnergy = FoodRanker.usualEnergy(catalogue.hits.map { it.food }.filter { it.barcode != null && FoodRanker.hasEveryWord(rankingWords, it.name) }.map { it.defaultState.per100.kcal })
        val ranked = candidates
            .distinctBy { it.first.key }
            .map { (food, likelihood) ->
                val placeInCommonNames = common.indexOf(food.key).takeIf { it >= 0 }
                val candidate = SearchCandidate(food.name, food.brand, likelihood, uses[food.key]?.times ?: 0, placeInCommonNames, expectations[food.key])
                val isOddOneOut = wantedBrand.isEmpty() && food.barcode != null && food.key !in uses && food.defaultState.per100.kcal !in usualEnergy
                food to FoodRanker.score(rankingWords, candidate) - if (isOddOneOut) LESS_FOR_AN_ODD_ONE_OUT else 0.0
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .withoutCopies()
        val everydayKeys = candidates.filter { it.second >= 1.0 }.map { it.first.key }.toSet()
        val own = uses.keys + personal.map { it.key }
        val everyday = ranked.firstOrNull { it.key in common || it.key in everydayKeys && FoodRanker.hasEveryWord(rankingWords, it.name) && FoodRanker.isThatKind(rankingWords, it.name) }
        val stapleOf = staplesOf(catalogue.hits, wantedBrand)
        val grouped = ranked.sharingRows { food ->
            if (food.key in own) null else stapleOf[food.key] ?: everyday?.takeIf { wantedBrand.isEmpty() && food.isJustABrandOf(it, rankingWords) }
        }
        val foods = grouped.foods.take(RESULT_LIMIT)
        return SearchResults(
            foods = moveRegularToTop(foods, rankingWords, common, uses),
            correctedQuery = catalogue.corrected?.joinToString(" "),
            askedStates = expected.mapNotNull { (it.state ?: return@mapNotNull null).let { state -> it.food.key to state } }.toMap(),
            everydayKeys = everydayKeys + grouped.kindsByStaple.keys,
            kindsByStaple = grouped.kindsByStaple,
            hasOnlyNearMatches = catalogue.hasOnlyNearMatches && common.isEmpty() && personal.isEmpty() && expected.isEmpty(),
        )
    }

    /** The everyday food that a brand or variety hardly differs from, by the key of that variety. */
    private suspend fun staplesOf(hits: List<CatalogHit>, wantedBrand: List<String>): Map<String, Food> {
        val staples = hits.mapNotNull { it.stapleKey }.distinct().mapNotNull { catalog.get(it) }.filter { FoodRanker.hasEveryWord(wantedBrand, it.name) }.associateBy { it.key }
        return hits.mapNotNull { hit -> staples[hit.stapleKey]?.let { hit.food.key to it } }.toMap()
    }

    private fun moveRegularToTop(ranked: List<Food>, words: List<String>, common: List<String>, uses: Map<String, FoodUse>): List<Food> {
        if (common.isEmpty()) return ranked
        fun times(key: String) = uses[key]?.times ?: 0
        val regular = ranked.filter { it.category != MIXED_DISH && FoodRanker.hasEveryWord(words, "${it.name} ${it.brand.orEmpty()}") }.maxByOrNull { times(it.key) } ?: return ranked
        val isRegular = times(regular.key) >= FEWEST_TIMES_FOR_A_HABIT && times(regular.key) > common.maxOf(::times)
        return if (isRegular) listOf(regular) + (ranked - regular) else ranked
    }

    /** What shops sell comes before what restaurants serve. */
    suspend fun kindsOf(staple: Food, foundFirst: List<Food>): List<Food> =
        (foundFirst.sortedBy { it.isFromMenu } + catalog.kindsBestKnownFirst(staple, KINDS_LIMIT)).distinctBy { it.key }.withoutCopies().take(KINDS_LIMIT)

    suspend fun brands(): Brands = knownBrands ?: Brands(catalog.brands()).also { knownBrands = it }

    /** What the user corrected counts for more than what is online. */
    suspend fun searchOnline(query: String): List<Food> = online.search(query).map { get(it.key) ?: it }

    suspend fun get(key: String): Food? = when {
        key.startsWith(SavedMealRepository.PREFIX) -> savedMeals.asFood(key)
        else -> database.foods().own(key)?.toFood() ?: catalog.get(key)
    }

    suspend fun getAll(keys: Collection<String>): Map<String, Food> = keys.mapNotNull { get(it) }.associateBy { it.key }

    /** For logging it once more: the amount from back then, with the figures the food has by now. An entry whose food is gone stays as it was. */
    suspend fun asTheyAreNow(entries: List<DiaryEntryEntity>): List<DiaryEntryEntity> = withContext(Dispatchers.Default) {
        val foods = getAll(entries.map { it.foodKey }.distinct())
        val ownSizes = database.foods().allCalibrations().groupBy { it.foodKey }.mapValues { (_, sizes) -> sizes.associate { it.measureId to it.grams } }
        entries.map { entry ->
            val portion = foods[entry.foodKey]?.asLoggedIn(entry, ownSizes[entry.foodKey].orEmpty()) ?: return@map entry
            portion.toEntry(LocalDate.ofEpochDay(entry.date), entry.mealId, entry.loggedAt).copy(id = entry.id)
        }
    }

    /** Null for anything but a saved meal. */
    suspend fun contentsOf(key: String): MealContents? = savedMeals.withKey(key)?.let { MealContents(asEntries(it.items), it.finishedGrams) }

    /** One for each, as if it had been logged by itself. */
    suspend fun asEntries(ingredients: List<SavedMealItemEntity>): List<DiaryEntryEntity> = withContext(Dispatchers.Default) {
        val foods = getAll(ingredients.map { it.foodKey }.distinct())
        ingredients.map { it.asEntry(foods[it.foodKey]) }
    }

    private fun SavedMealItemEntity.asEntry(known: Food?): DiaryEntryEntity {
        if (QuickCalories.isQuick(foodKey)) return QuickCalories.entry(QuickCalories.of(this), LocalDate.EPOCH, mealId = 0)
        val food = known?.takeIf { food -> food.states.any { it.label == stateLabel } } ?: toFood()
        val state = food.state(stateLabel)
        val measures = MeasureCatalog.forFood(food, state)
        val portion = Portion.again(food, state, measures, measures.find { it.label == measureLabel }?.id.orEmpty(), quantity, grams)
        return portion.toEntry(LocalDate.EPOCH, mealId = 0).copy(grams = grams, nutrients = nutrients)
    }

    /** @throws java.io.IOException when it isn't on the phone and there is no connection. */
    suspend fun byBarcode(raw: String): Food? {
        val codes = barcodeForms(raw)
        database.foods().byBarcode(codes)?.let { return it.toFood() }
        catalog.byBarcode(codes)?.let { return it }
        return online.productWithNutrition(raw)?.also { keepOffline(it) }
    }

    suspend fun keepOffline(food: Food) {
        if (food.key.startsWith(FoodCatalog.PRODUCT) && get(food.key) == null) save(food)
    }

    suspend fun save(food: Food) {
        database.foods().upsert(food.toEntity())
        savedMeals.correct(food)
    }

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

    suspend fun cookedBeforeNewestFirst(type: CookedAs): List<CookingPlan> =
        database.diary().lastCooked(REMEMBERED_COOKING).filter { CookedAs.byName(it.name) == type }.mapNotNull { it.cooking?.toPlan() }

    suspend fun cookingIngredients(): Map<String, Food> = getAll(CookingGuide.fats + CookingGuide.SALT + CookingGuide.PEPPER + CookingGuide.sauces)

    suspend fun lastUse(key: String): DiaryEntryEntity? = database.diary().lastUse(key)

    /** Whoever had oat milk in the last coffee has it in the next one too. */
    suspend fun usualState(food: Food, preferred: StateKind): FoodState =
        if (food.defaultState.kind == StateKind.WithMilk) food.state(database.diary().lastMilk()) else food.usualState(preferred)

    companion object {
        private const val LIKELIHOOD_OF_OWN_FOOD = 1.0
        private const val LESS_FOR_AN_ODD_ONE_OUT = 2.0
        private const val FEWEST_TIMES_FOR_A_HABIT = 2
        private const val LIKELIHOOD_OF_A_HABIT = 0.9
        private const val HABITS_EXPECTED = 3
        private const val EVERYDAY_FOODS_EXPECTED = 8
        private const val REMEMBERED_COOKING = 200
        private const val MIXED_DISH = "MR"
        private const val RESULT_LIMIT = 80
        private const val KINDS_LIMIT = 60

        /** The same product may be stored as UPC-A with 12 digits or as EAN-13 with a leading zero. */
        internal fun barcodeForms(raw: String): List<String> {
            val digits = raw.filter(Char::isDigit)
            return listOf(digits, digits.padStart(13, '0'), digits.trimStart('0')).filter { it.isNotEmpty() }.distinct()
        }

        /** Null if the food no longer comes in that state or size. */
        fun Food.asLoggedIn(entry: DiaryEntryEntity, ownGramsById: Map<String, Double>): Portion? {
            val state = states.find { it.label == entry.stateLabel } ?: return null
            val measures = MeasureCatalog.forFood(this, state, ownGramsById)
            if (entry.knownGrams == null && measures.none { it.id == entry.measureId }) return null
            val portion = Portion.again(this, state, measures, entry.measureId, entry.quantity, entry.grams)
            val plan = entry.cooking?.toPlan() ?: return portion
            return portion.copy(cooking = if (portion.rawGrams == plan.rawGrams) plan.cooking else plan.at(portion.rawGrams))
        }

        fun OwnFoodEntity.toFood(): Food = CookingRules.withCookedState(
            Food(
                key = key, name = name, brand = brand, barcode = barcode, category = category, isLiquid = isLiquid,
                states = listOf(FoodState(null, StateKind.AsEaten, per100.toDomain(), provenance = provenance)),
                servingGrams = servingGrams, servingLabel = servingLabel, packGrams = packGrams,
            ),
        )

        /** Leaves out a converted cooked state, which [toFood] works out again. */
        fun Food.toEntity() = OwnFoodEntity(
            key = key, name = name, brand = brand, barcode = barcode, category = category, isLiquid = isLiquid,
            provenance = defaultState.provenance.takeUnless { it == Provenance.Converted } ?: Provenance.Label,
            per100 = defaultState.per100.toColumns(),
            servingGrams = servingGrams, servingLabel = servingLabel, packGrams = packGrams, updatedAt = System.currentTimeMillis(),
        )
    }
}
