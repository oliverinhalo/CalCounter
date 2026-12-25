package app.calcounter.ui.add

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.data.Fits
import app.calcounter.data.MealOffer
import app.calcounter.data.Portion
import app.calcounter.data.QuickCalories
import app.calcounter.data.ReadItem
import app.calcounter.data.Suggestions
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.domain.EatingOut
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.HalfTyped
import app.calcounter.domain.Nutrients
import app.calcounter.domain.SaidFood
import app.calcounter.ui.Target
import app.calcounter.ui.TargetWriter
import app.calcounter.ui.food.StartingAmount
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Shelf(val label: String) { Usual("Usual"), Fits("What fits"), Favourites("Favourites"), Mine("My foods") }

enum class OnlineStatus { Idle, Searching, Failed, Done }

/**
 * @property portion what the plus logs: the amount that was typed, else the same as last time, else a normal helping.
 * @property kinds brands and varieties that this row stands for, of which [openKinds] are listed under it.
 */
data class Hit(val food: Food, val portion: Portion? = null, val kinds: List<Food> = emptyList(), val openKinds: List<Hit> = emptyList())

data class ReadMeal(val items: List<ReadItem>) {
    /** Words that weren't recognised are never guessed at. */
    val known: List<ReadItem> get() = items.filter { it !is ReadItem.Unknown }
    val found: List<ReadItem.Found> get() = items.filterIsInstance<ReadItem.Found>()
    val kcal: Double get() = known.sumOf { it.kcal }
}

val ReadItem.kcal: Double get() = nutrients?.kcal ?: 0.0

data class SearchState(
    val query: String = "",
    val answeredQuery: String = "",
    val food: String = query.trim(),
    val said: SaidFood = SaidFood(food),
    val results: List<Hit> = emptyList(),
    val meal: ReadMeal? = null,
    val corrected: String? = null,
    val online: List<Food> = emptyList(),
    val onlineStatus: OnlineStatus = OnlineStatus.Idle,
    val saysOnlyHowMuch: Boolean = false,
    val placeWithoutMenu: String? = null,
) {
    val isBlank: Boolean get() = query.isBlank()
}

/** The entry's id would change each time it's logged again. */
val DiaryEntryEntity.usualKey: String get() = "$foodKey|$stateLabel"

data class ShelfState(
    val usual: List<DiaryEntryEntity> = emptyList(),
    val favourites: List<Hit> = emptyList(),
    val mine: List<Hit> = emptyList(),
    val ready: Boolean = false,
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AddViewModel(private val app: AppContainer, initial: Target, query: String) : ViewModel(app.screenScope()) {
    private val writer = TargetWriter(app)
    private val inRecipe = !initial.isDiary
    private var searching: Job? = null
    private var searchingOnline: Job? = null

    private val _target = MutableStateFlow(initial)
    val target: StateFlow<Target> = _target

    /** Compose state rather than a flow, which would reach the search field a frame late and undo fast typing. */
    var search by mutableStateOf(SearchState())
        private set

    val meals: StateFlow<List<MealSlotEntity>> =
        app.diary.observeMeals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val resolved = MutableStateFlow<Long?>(null)

    private val targetWithEntries = _target.flatMapLatest { target ->
        if (target.isDiary) app.diary.observeDay(target.day).map { rows -> target to rows.filter { it.mealId == target.mealId } } else flowOf(target to emptyList())
    }.distinctUntilChanged()

    val mealKcal: StateFlow<Double> = targetWithEntries.map { (_, entries) -> entries.sumOf { it.nutrients.kcal } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0.0)

    val suggestions: StateFlow<Suggestions?> = targetWithEntries.mapLatest { (target, entries) -> app.predictor.suggest(target.day, target.mealId, entries) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** For a meal that is being typed. Foods that are taken from here don't count, as the others would move under a finger about to tap. */
    val goesWithTyped: StateFlow<Suggestions?> =
        combine(targetWithEntries, snapshotFlow { search.meal?.found.orEmpty().filter { it.said !in tapped }.map { it.portion } }.distinctUntilChanged(), ::Pair).mapLatest { (logged, typed) ->
            val (target, entries) = logged
            if (typed.isEmpty() || !target.isDiary) null else app.predictor.whatGoesWith(target.day, target.mealId, entries + typed.map { it.toEntry(target.day, target.mealId) })
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val shelves: StateFlow<ShelfState> = resolved.filterNotNull().flatMapLatest { mealId ->
        combine(
            app.diary.observeUsual(mealId).inSteadyOrder(),
            app.foods.observeFavouriteKeys(),
            app.savedMeals.observe(),
            app.foods.observeOwn(),
        ) { usual, favourites, saved, own ->
            // A meal can't contain itself.
            val meals = if (inRecipe) emptyList() else saved.mapNotNull { it.toFood() }
            ShelfState(app.foods.asTheyAreNow(usual), favourites.mapNotNull { app.foods.get(it) }.map { withUsualAmount(it) }, (meals + own).map { withUsualAmount(it) }, ready = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShelfState())

    private suspend fun withUsualAmount(food: Food) = Hit(food, app.mealReader.portion(food, SaidFood(food.name), null, inRecipe = inRecipe))

    val fits: StateFlow<Fits?> = _target.flatMapLatest { target -> if (target.isDiary && target.mealId != 0L) app.whatFits.observe(target.day, target.mealId) else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val offers: StateFlow<List<MealOffer>> = targetWithEntries.map { (target, entries) -> target.takeIf { it.isDiary && it.mealId != 0L && entries.isEmpty() } }
        .distinctUntilChanged().mapLatest { target -> target?.let { app.mealOffers.forEmptyMeal(it.mealId, it.day) }.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** By the words they belong to, so that they outlast more typing. */
    private val corrections = mutableMapOf<SaidFood, ReadItem>()
    private val removed = mutableSetOf<SaidFood>()

    /** Foods of the meal that weren't typed. */
    private val tapped = mutableMapOf<SaidFood, ReadItem.Found>()

    private var searchedAsOneFood: String? = null

    /** The offer taken last, so that a double tap doesn't log the meal twice. After an undo it is offered anew. */
    private var taken: MealOffer? = null

    init {
        viewModelScope.launch {
            val meal = writer.meal(initial)
            if (meal != null) _target.update { it.copy(mealId = meal.id) }
            resolved.value = meal?.id ?: 0
        }
        if (query.isNotBlank()) onQuery(query)
    }

    fun setMeal(meal: MealSlotEntity) {
        _target.update { it.copy(mealId = meal.id) }
        resolved.value = meal.id
    }

    fun hear(said: String) {
        viewModelScope.launch {
            val place = app.voiceLog.place(said, _target.value) ?: return@launch
            if (!inRecipe) {
                _target.value = Target(place.day.toEpochDay(), place.meal.id)
                resolved.value = place.meal.id
            }
            val foods = listOf(search.query.trim().trimEnd(','), place.foods).filter { it.isNotBlank() }
            onQuery(foods.joinToString(", "))
        }
    }

    /** Runs on every keystroke. A search takes milliseconds, so waiting for a pause would only make it feel slower. */
    fun onQuery(query: String) {
        searching?.cancel()
        searchingOnline?.cancel()
        app.problems.note("Search", query)
        search = search.copy(query = query, food = query.trim(), online = emptyList(), onlineStatus = OnlineStatus.Idle)
        if (search.isBlank) {
            corrections.clear()
            removed.clear()
            tapped.clear()
            searchedAsOneFood = null
            search = SearchState(query)
            return
        }
        searching = viewModelScope.launch { search = answer(query) }
    }

    private suspend fun answer(query: String): SearchState {
        HalfTyped.amountAlone(query)?.let { amount ->
            val said = SaidFood(name = "", amount)
            val found = app.typedMealReader.search(amount, shelves.value.usual)
            return SearchState(query, query, said = said, results = withPortions(found.foods, said, found.askedStates), saysOnlyHowMuch = true)
        }
        val order = if (inRecipe) null else EatingOut.orderIn(query)
        if (order?.chain != null && order.food.isEmpty()) return SearchState(query, query, placeWithoutMenu = order.chain)
        val read = if (query == searchedAsOneFood) emptyList() else app.typedMealReader.read(query, inRecipe)
        val alongside = tapped.values.filter { food -> read.none { it is ReadItem.Found && it.portion.food.key == food.portion.food.key } }
        if (read.size > 1 || read.singleOrNull() is ReadItem.Calories || (read.isNotEmpty() && alongside.isNotEmpty())) {
            val meal = ReadMeal((read + alongside).filter { it.said !in removed }.map { corrections[it.said] ?: it })
            return SearchState(query, query, meal = meal, placeWithoutMenu = order?.chain.takeIf { meal.found.isNotEmpty() })
        }
        val said = read.singleOrNull()?.said ?: SaidFood(query)
        val found = app.typedMealReader.search(said)
        val hits = withPortions(found.foods, said, found.askedStates).map { it.copy(kinds = found.kindsByStaple[it.food.key].orEmpty()) }
        return SearchState(query, query, if (said.amount.isEmpty) query.trim() else said.name, said, hits, corrected = found.correctedQuery, placeWithoutMenu = order?.chain)
    }

    private suspend fun withPortions(foods: List<Food>, said: SaidFood, states: Map<String, FoodState> = emptyMap()): List<Hit> =
        foods.mapIndexed { index, food -> Hit(food, if (index < RESULTS_WITH_AN_AMOUNT) app.mealReader.portion(food, said, states[food.key], inRecipe = inRecipe) else null) }

    fun toggleKinds(hit: Hit) {
        val asked = search
        viewModelScope.launch {
            val open = if (hit.openKinds.isEmpty()) withPortions(app.foods.kindsOf(hit.food, hit.kinds), asked.said) else emptyList()
            if (search.answeredQuery != asked.answeredQuery) return@launch
            search = search.copy(results = search.results.map { if (it.food.key == hit.food.key) it.copy(openKinds = open) else it })
        }
    }

    /** "Mac and cheese" can also be the name of one product. */
    fun searchAsOneFood() {
        searchedAsOneFood = search.query
        onQuery(search.query)
    }

    val items = readActions(app, inRecipe, ::correct, ::remove)

    private fun correct(item: ReadItem, correction: ReadItem) {
        corrections[item.said] = correction
        search = search.copy(meal = search.meal?.let { meal -> ReadMeal(meal.items.map { if (it.said == item.said) correction else it }) })
    }

    private fun remove(item: ReadItem) {
        removed += item.said
        val left = search.meal?.items.orEmpty().filter { it.said != item.said }
        if (left.isEmpty()) onQuery("") else search = search.copy(meal = ReadMeal(left))
    }

    fun addToTyped(suggested: DiaryEntryEntity, isWanted: Boolean) {
        val there = search.meal?.found?.find { it.portion.food.key == suggested.foodKey }
        if (!isWanted) there?.let(::remove)
        if (!isWanted || there != null) return
        viewModelScope.launch {
            val food = app.foods.get(suggested.foodKey) ?: return@launch
            val said = SaidFood(food.name)
            val portion = app.mealReader.portion(food, said, null, before = search.meal?.found?.lastOrNull())
            val meal = search.meal?.takeIf { meal -> meal.found.none { it.portion.food.key == food.key } } ?: return@launch
            val item = ReadItem.Found(said, portion, emptyList())
            corrections -= said
            removed -= said
            tapped[said] = item
            search = search.copy(meal = ReadMeal(meal.items + item))
        }
    }

    fun logMeal() {
        val target = _target.value
        val now = System.currentTimeMillis()
        val entries = search.meal?.known.orEmpty().mapNotNull { it.toEntry(target.day, target.mealId, now) }
        if (entries.isEmpty()) return
        val suggested = goesWithTyped.value?.takeIf { shown -> entries.any { it.foodKey == shown.goesWith.foodKey } }
        save(target) {
            if (suggested != null) app.predictor.learn(suggested, entries.map { it.foodKey })
            addAll(entries, it)
        }
        onQuery("")
    }

    fun searchOnline() {
        val query = search.food
        if (search.onlineStatus == OnlineStatus.Searching) return
        searchingOnline = viewModelScope.launch {
            search = search.copy(onlineStatus = OnlineStatus.Searching)
            try {
                val known = search.results.map { it.food.key }.toSet()
                val found = app.foods.searchOnline(query).filter { it.key !in known }
                search = search.copy(online = found, onlineStatus = OnlineStatus.Done)
            } catch (_: IOException) {
                search = search.copy(onlineStatus = OnlineStatus.Failed)
            } catch (_: IllegalArgumentException) {
                search = search.copy(onlineStatus = OnlineStatus.Failed)
            }
        }
    }

    fun logAgain(entry: DiaryEntryEntity) = save { add(entry, it) }

    fun logFromShelf(portion: Portion) = save { add(portion, it) }

    fun log(portion: Portion) {
        // A second tap can arrive before the row is gone.
        if (search.isBlank) return
        save { add(portion, it) }
        onQuery("")
    }

    fun take(offer: MealOffer) {
        if (offer === taken) return
        taken = offer
        save { addAll(offer.entries, it) }
    }

    fun logCalories(name: String, nutrients: Nutrients) {
        save { add(QuickCalories.entry(name, nutrients, it.day, it.mealId), it) }
    }

    /** Finishes even when the screen closes straight after the tap. */
    private fun save(target: Target = _target.value, write: suspend TargetWriter.(Target) -> Unit) {
        app.scope.launch { writer.write(target) }
    }

    /** Online results have to be stored before the portion screen can open them by key. */
    fun open(food: Food, portion: Portion?, then: (Target, String, StartingAmount?) -> Unit) {
        viewModelScope.launch {
            app.foods.keepOffline(food)
            then(_target.first(), food.key, portion?.let(StartingAmount::of))
        }
    }

    private companion object {
        const val RESULTS_WITH_AN_AMOUNT = 24

        /** Keeps foods where they are while the list is on screen, so that nothing moves under a finger about to tap. */
        fun Flow<List<DiaryEntryEntity>>.inSteadyOrder(): Flow<List<DiaryEntryEntity>> =
            runningFold(emptyList<DiaryEntryEntity>()) { shown, latest ->
                val places = shown.withIndex().associate { (index, entry) -> entry.usualKey to index }
                latest.sortedBy { places[it.usualKey] ?: Int.MAX_VALUE }
            }.drop(1)
    }
}
