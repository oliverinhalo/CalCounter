package app.calcounter.ui.add

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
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
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.add

enum class Shelf(val label: String) { Usual("Usual"), Fits("What fits"), Favourites("Favourites"), Mine("My foods") }

enum class OnlineStatus { Idle, Searching, Failed, Done }

/**
 * @property portion what the plus logs: the amount that was typed, else the same as last time, else a normal helping.
 * @property kinds brands and varieties that this row stands for.
 * @property openKinds those that are listed under it.
 */
data class Hit(val food: Food, val portion: Portion? = null, val kinds: List<Food> = emptyList(), val openKinds: List<Hit> = emptyList())

/** A line such as "2 eggs, toast with butter" read as a list of foods, with the changes made to it since. */
data class ReadMeal(val items: List<ReadItem>) {
    /** What can be logged. Words that weren't recognised are never guessed at. */
    val known: List<ReadItem> get() = items.filter { it !is ReadItem.Unknown }
    val kcal: Double get() = known.sumOf { it.kcal }
}

val ReadItem.kcal: Double
    get() = when (this) {
        is ReadItem.Found -> portion.nutrients.kcal
        is ReadItem.Calories -> kcal
        is ReadItem.Unknown -> 0.0
    }

data class SearchState(
    val query: String = "",
    /** The query the results belong to; differs from [query] for the few milliseconds a search takes. */
    val answered: String = "",
    /** The words that name the food: "chicken breast" in "180g chicken breast". */
    val food: String = query.trim(),
    val said: SaidFood = SaidFood(food),
    val results: List<Hit> = emptyList(),
    /** Set when the query names more than one food, or calories by themselves. */
    val meal: ReadMeal? = null,
    val corrected: String? = null,
    val online: List<Food> = emptyList(),
    val onlineStatus: OnlineStatus = OnlineStatus.Idle,
) {
    val isBlank: Boolean get() = query.isBlank()
}

/** Tells the rows of the usual foods apart. The entry's id would change each time it's logged again. */
val DiaryEntryEntity.usualKey: String get() = "$foodKey|$stateLabel"

data class ShelfState(
    val usual: List<DiaryEntryEntity> = emptyList(),
    val favourites: List<Food> = emptyList(),
    val mine: List<Food> = emptyList(),
    /** False until the lists have been read, so an empty message never flashes up. */
    val ready: Boolean = false,
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AddViewModel(private val app: AppContainer, initial: Target, query: String) : ViewModel() {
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

    /** What is already in the meal being added to. */
    private val inMeal = _target.flatMapLatest { target ->
        if (target.isDiary) app.diary.observeDay(target.day).map { rows -> target to rows.filter { it.mealId == target.mealId } } else flowOf(target to emptyList())
    }.distinctUntilChanged()

    val mealKcal: StateFlow<Double> = inMeal.map { (_, entries) -> entries.sumOf { it.nutrients.kcal } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0.0)

    /** What goes with the last food added. */
    val suggestions: StateFlow<Suggestions?> = inMeal.mapLatest { (target, entries) -> app.predictor.suggest(target.day, target.mealId, entries) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val shelves: StateFlow<ShelfState> = resolved.filterNotNull().flatMapLatest { mealId ->
        combine(
            app.diary.observeUsual(mealId).inSteadyOrder(),
            app.foods.observeFavouriteKeys(),
            app.savedMeals.observe(),
            app.foods.observeOwn(),
        ) { usual, favourites, saved, own ->
            ShelfState(usual, favourites.mapNotNull { app.foods.get(it) }, saved.mapNotNull { it.toFood() } + own, ready = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShelfState())

    /** What there is still room for. */
    val fits: StateFlow<Fits?> = _target.flatMapLatest { target -> if (target.isDiary && target.mealId != 0L) app.whatFits.observe(target.day, target.mealId) else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The usual meal, while there is nothing in this one yet. */
    val offer: StateFlow<MealOffer?> = inMeal.map { (target, entries) -> target.takeIf { it.isDiary && it.mealId != 0L && entries.isEmpty() } }
        .distinctUntilChanged().mapLatest { target -> target?.let { app.diary.offer(it.mealId, it.day) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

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

    /** Adds a spoken sentence to what is there already. It can say that it's for another meal or day, too. */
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

    /** Corrections to what was read, by the words they belong to. They outlast more typing. */
    private val corrections = mutableMapOf<SaidFood, ReadItem>()
    private val removed = mutableSetOf<SaidFood>()

    /** The text that was asked to be searched for as it stands, instead of being read as several foods. */
    private var whole: String? = null

    /** Runs on every keystroke. A search takes milliseconds, so waiting for a pause would only make it feel slower. */
    fun onQuery(query: String) {
        searching?.cancel()
        searchingOnline?.cancel()
        search = search.copy(query = query, food = query.trim(), online = emptyList(), onlineStatus = OnlineStatus.Idle)
        if (search.isBlank) {
            corrections.clear()
            removed.clear()
            whole = null
            search = SearchState(query)
            return
        }
        searching = viewModelScope.launch { search = answer(query) }
    }

    private suspend fun answer(query: String): SearchState {
        val read = if (query == whole) emptyList() else app.mealReader.read(query, inRecipe)
        if (read.size > 1 || read.singleOrNull() is ReadItem.Calories) {
            return SearchState(query, query, meal = ReadMeal(read.filter { it.said !in removed }.map { corrections[it.said] ?: it }))
        }
        val said = read.singleOrNull()?.said ?: SaidFood(query)
        val found = app.mealReader.search(said.name)
        val hits = withPortions(found.foods, said, found.states).map { it.copy(kinds = found.kinds[it.food.key].orEmpty()) }
        return SearchState(query, query, if (said.amount.isEmpty) query.trim() else said.name, said, hits, corrected = found.correctedQuery)
    }

    private suspend fun withPortions(foods: List<Food>, said: SaidFood, states: Map<String, FoodState> = emptyMap()): List<Hit> =
        foods.mapIndexed { index, food -> Hit(food, if (index < COUNTED) app.mealReader.portion(food, said, states[food.key], inRecipe = inRecipe) else null) }

    /** Lists the brands and varieties behind a food, or puts them away again. */
    fun toggleKinds(hit: Hit) {
        val asked = search
        viewModelScope.launch {
            val open = if (hit.openKinds.isEmpty()) withPortions(app.foods.kindsOf(hit.food, hit.kinds), asked.said) else emptyList()
            if (search.answered != asked.answered) return@launch
            search = search.copy(results = search.results.map { if (it.food.key == hit.food.key) it.copy(openKinds = open) else it })
        }
    }

    /** For "fish and chips from the shop" and the like, which can also be the name of one product. */
    fun searchWhole() {
        whole = search.query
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

    fun logMeal() {
        val target = _target.value
        val now = System.currentTimeMillis()
        val entries = search.meal?.known.orEmpty().mapNotNull { it.toEntry(target.day, target.mealId, now) }
        if (entries.isEmpty()) return
        viewModelScope.launch { writer.addAll(entries, target) }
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
            } catch (_: SerializationException) {
                search = search.copy(onlineStatus = OnlineStatus.Failed)
            }
        }
    }

    fun logAgain(entry: DiaryEntryEntity) {
        viewModelScope.launch { writer.add(entry, _target.value) }
    }

    /** Logs a search result as it is shown, and clears the field for the next food. */
    fun log(portion: Portion) {
        // A second tap can arrive before the row is gone.
        if (search.isBlank) return
        viewModelScope.launch { writer.add(portion, _target.value) }
        onQuery("")
    }

    fun take(offer: MealOffer) {
        if (offer === taken) return
        taken = offer
        viewModelScope.launch { writer.addAll(offer.entries, _target.value) }
    }

    fun logCalories(name: String, nutrients: Nutrients) {
        val target = _target.value
        viewModelScope.launch { writer.add(QuickCalories.entry(name, nutrients, target.day, target.mealId), target) }
    }

    /** Online results have to be stored before the portion screen can open them by key. */
    fun open(food: Food, portion: Portion?, then: (Target, String, StartingAmount?) -> Unit) {
        viewModelScope.launch {
            app.foods.keep(food)
            then(_target.first(), food.key, portion?.let(StartingAmount::of))
        }
    }

    private companion object {
        /** How many results get an amount. The rest are rarely looked at. */
        const val COUNTED = 24

        /** Keeps foods where they are while the list is on screen, so that nothing moves under a finger about to tap. */
        fun Flow<List<DiaryEntryEntity>>.inSteadyOrder(): Flow<List<DiaryEntryEntity>> =
            runningFold(emptyList<DiaryEntryEntity>()) { shown, latest ->
                val places = shown.withIndex().associate { (index, entry) -> entry.usualKey to index }
                latest.sortedBy { places[it.usualKey] ?: Int.MAX_VALUE }
            }.drop(1)
    }
}
