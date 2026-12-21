package app.calcounter.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.domain.Food
import app.calcounter.domain.SearchText
import app.calcounter.ui.Target
import app.calcounter.ui.TargetWriter
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

enum class Shelf(val label: String) { Usual("Usual"), Favourites("Favourites"), Mine("My meals and foods") }

enum class OnlineStatus { Idle, Searching, Failed, Done }

data class SearchState(
    val query: String = "",
    /** The query the results belong to; differs from [query] for the few milliseconds a search takes. */
    val answered: String = "",
    val results: List<Food> = emptyList(),
    val corrected: String? = null,
    val online: List<Food> = emptyList(),
    val onlineStatus: OnlineStatus = OnlineStatus.Idle,
) {
    val isBlank: Boolean get() = SearchText.queryWords(query).isEmpty()
}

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
    private var searching: Job? = null
    private var searchingOnline: Job? = null

    private val _target = MutableStateFlow(initial)
    val target: StateFlow<Target> = _target

    private val _search = MutableStateFlow(SearchState())
    val search: StateFlow<SearchState> = _search

    val meals: StateFlow<List<MealSlotEntity>> =
        app.diary.observeMeals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val resolved = MutableStateFlow<Long?>(null)

    /** The latest entry for every food in the list, for one-tap logging. */
    private val lastUses = MutableStateFlow<Map<String, DiaryEntryEntity>>(emptyMap())

    /** Energy already in the meal being added to. */
    val mealKcal: StateFlow<Double> = _target.flatMapLatest { target ->
        if (target.isDiary) app.diary.observeDay(target.day).map { rows -> rows.filter { it.mealId == target.mealId }.sumOf { it.nutrients.kcal } }
        else flowOf(0.0)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0.0)

    val shelves: StateFlow<ShelfState> = resolved.filterNotNull().flatMapLatest { mealId ->
        combine(
            app.diary.observeUsual(mealId),
            app.foods.observeFavouriteKeys(),
            app.savedMeals.observe(),
            app.foods.observeOwn(),
        ) { usual, favourites, saved, own ->
            ShelfState(usual, favourites.mapNotNull { app.foods.get(it) }, saved.mapNotNull { it.toFood() } + own, ready = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShelfState())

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

    /** Runs on every keystroke. A search takes milliseconds, so waiting for a pause would only make it feel slower. */
    fun onQuery(query: String) {
        searching?.cancel()
        searchingOnline?.cancel()
        _search.update { it.copy(query = query, online = emptyList(), onlineStatus = OnlineStatus.Idle) }
        if (_search.value.isBlank) {
            _search.update { SearchState(query) }
            return
        }
        searching = viewModelScope.launch {
            val found = app.foods.search(query)
            lastUses.value = found.foods.mapNotNull { food -> app.foods.lastUse(food.key)?.let { food.key to it } }.toMap()
            _search.update { it.copy(answered = query, results = found.foods, corrected = found.correctedQuery) }
        }
    }

    fun searchOnline() {
        val query = _search.value.query
        if (_search.value.onlineStatus == OnlineStatus.Searching) return
        searchingOnline = viewModelScope.launch {
            _search.update { it.copy(onlineStatus = OnlineStatus.Searching) }
            try {
                val known = _search.value.results.map { it.key }.toSet()
                val found = app.foods.searchOnline(query).filter { it.key !in known }
                _search.update { it.copy(online = found, onlineStatus = OnlineStatus.Done) }
            } catch (_: IOException) {
                _search.update { it.copy(onlineStatus = OnlineStatus.Failed) }
            } catch (_: SerializationException) {
                _search.update { it.copy(onlineStatus = OnlineStatus.Failed) }
            }
        }
    }

    fun lastUse(food: Food): DiaryEntryEntity? = lastUses.value[food.key]

    fun logAgain(entry: DiaryEntryEntity) {
        viewModelScope.launch { writer.add(entry, _target.value) }
    }

    /** Online results have to be stored before the portion screen can open them by key. */
    fun open(food: Food, then: (Target, String) -> Unit) {
        viewModelScope.launch {
            app.foods.keep(food)
            then(_target.first(), food.key)
        }
    }
}
