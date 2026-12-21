package app.calcounter.ui.food

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.data.Portion
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.domain.Amounts
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasureCatalog
import app.calcounter.domain.StateKind
import app.calcounter.ui.Target
import app.calcounter.ui.TargetWriter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PortionState(
    val food: Food,
    val state: FoodState,
    val measures: List<Measure>,
    val measure: Measure,
    /** What is typed in the amount box; may be briefly empty or half-written. */
    val amount: String,
    val target: Target,
    val meals: List<MealSlotEntity> = emptyList(),
    /** Set when changing something already in the diary. */
    val editing: DiaryEntryEntity? = null,
    val calibrations: Map<String, Double> = emptyMap(),
) {
    val quantity: Double? get() = Amounts.parse(amount)
    val portion: Portion? get() = quantity?.let { Portion(food, state, measure, it) }?.takeIf { it.grams <= MAX_GRAMS }

    /** The number typed, when it reads like a weight from the scale but is about to be counted in breasts or bowls. */
    val probablyGrams: Double?
        get() = quantity?.takeIf { !measure.isWeight && it >= 10 && (it >= 50 || it * measure.grams > 2_500) }

    /** The same food weighed the other way, such as 75 g dry for 150 g boiled. */
    val equivalent: Pair<FoodState, Double>?
        get() {
            val grams = portion?.grams ?: return null
            if (!food.hasCookingChoice) return null
            val opposite = if (state.kind == StateKind.Cooked) StateKind.Uncooked else StateKind.Cooked
            return food.states.filter { it.kind == opposite }.firstNotNullOfOrNull { other -> food.convertGrams(grams, state, other)?.let { other to it } }
        }

    companion object {
        const val MAX_GRAMS = 20_000.0
    }
}

sealed interface PortionScreenState {
    data object Loading : PortionScreenState
    data object Missing : PortionScreenState
    data class Ready(val value: PortionState) : PortionScreenState
}

class PortionViewModel(private val app: AppContainer, private val key: String, target: Target, private val entryId: Long) : ViewModel() {
    private val writer = TargetWriter(app)

    /** Set once saving or deleting starts, so a second tap can't log the food twice. */
    private var closing = false
    private val _state = MutableStateFlow<PortionScreenState>(PortionScreenState.Loading)
    val state: StateFlow<PortionScreenState> = _state

    val isFavourite: StateFlow<Boolean> = app.foods.observeFavouriteKeys().map { key in it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        viewModelScope.launch {
            val entry = if (entryId != 0L) app.diary.entry(entryId) else null
            val previous = entry ?: app.foods.lastUse(key)
            // Photo estimates and deleted foods live on only in the diary.
            val food = app.foods.get(key) ?: previous?.toFood()
            if (food == null) {
                _state.value = PortionScreenState.Missing
                return@launch
            }
            val resolved = if (entry != null) target.copy(date = entry.date, mealId = entry.mealId) else target.copy(mealId = writer.meal(target)?.id ?: 0)
            _state.value = PortionScreenState.Ready(start(food, previous, resolved).copy(editing = entry, meals = app.diary.meals()))
            app.foods.observeCalibrations(key).collect { calibrations -> edit { it.with(calibrations = calibrations) } }
        }
    }

    private suspend fun start(food: Food, previous: DiaryEntryEntity?, target: Target): PortionState {
        val preferred = app.settings.current().preferredState
        val state = previous?.let { food.state(it.stateLabel) }
            ?: food.states.takeIf { food.hasCookingChoice }?.firstOrNull { it.kind == preferred }
            ?: food.defaultState
        val measures = MeasureCatalog.forFood(food, state)
        val remembered = previous?.let { measures.find { measure -> measure.id == it.measureId } }
        if (previous != null) {
            // If the measure no longer exists, the weight still does.
            return PortionState(food, state, measures, remembered ?: measures.first(), Amounts.format(if (remembered != null) previous.quantity else previous.grams), target)
        }
        val pieces = measures.filter { it.id.startsWith("piece:") }
        val natural = pieces.firstOrNull { it.label.startsWith("Medium") } ?: pieces.firstOrNull() ?: measures.firstOrNull { it.id == "serving" }
        return PortionState(food, state, measures, natural ?: measures.first(), if (natural != null) "1" else "100", target)
    }

    private fun edit(change: (PortionState) -> PortionState) = _state.update { current ->
        if (current is PortionScreenState.Ready) PortionScreenState.Ready(change(current.value)) else current
    }

    private fun PortionState.with(state: FoodState = this.state, calibrations: Map<String, Double> = this.calibrations): PortionState {
        val measures = MeasureCatalog.forFood(food, state, calibrations)
        val same = measures.find { it.id == measure.id }
        val base = copy(state = state, measures = measures, calibrations = calibrations)
        return if (same != null) base.copy(measure = same) else base.copy(measure = measures.first(), amount = Amounts.grams(portion?.grams ?: 100.0))
    }

    /** Keeps the number: the user is saying how the weighed food was, not asking for a conversion. */
    fun setState(state: FoodState) = edit { it.with(state = state) }

    /** Switches to the other state and converts, for "I have 150 g cooked, what was that dry?". */
    fun useEquivalent() = edit { current ->
        val (state, grams) = current.equivalent ?: return@edit current
        val switched = current.with(state = state)
        switched.copy(measure = switched.measures.first(), amount = Amounts.grams(grams))
    }

    fun setAmount(amount: String) = edit { it.copy(amount = amount) }

    fun setMeasure(measure: Measure) = edit { current ->
        if (measure.id == current.measure.id) return@edit current
        current.copy(measure = measure, amount = if (measure.isWeight) Amounts.grams(current.portion?.grams ?: 100.0) else "1")
    }

    /** Keeps the number and counts it in grams. */
    fun useAsGrams() = edit { it.copy(measure = it.measures.first()) }

    fun setMeal(meal: MealSlotEntity) = edit { it.copy(target = it.target.copy(mealId = meal.id)) }

    fun setFavourite(favourite: Boolean) {
        viewModelScope.launch { app.foods.setFavourite(key, favourite) }
    }

    fun calibrate(measure: Measure, grams: Double?) {
        viewModelScope.launch { app.foods.calibrate(key, measure.id, grams) }
    }

    fun save(then: () -> Unit) {
        val current = (_state.value as? PortionScreenState.Ready)?.value ?: return
        val portion = current.portion ?: return
        if (closing) return
        closing = true
        // Outlives this screen, which closes straight away.
        app.scope.launch {
            val editing = current.editing
            if (editing == null) {
                writer.add(portion, current.target)
            } else {
                val changed = portion.toEntry(current.target.day, current.target.mealId, editing.loggedAt)
                app.diary.update(changed.copy(id = editing.id))
            }
        }
        then()
    }

    fun delete(then: () -> Unit) {
        val entry = (_state.value as? PortionScreenState.Ready)?.value?.editing ?: return
        if (closing) return
        closing = true
        app.scope.launch {
            app.diary.delete(entry)
            app.messages.show("Removed ${entry.name}", "Undo") { app.diary.restore(entry) }
        }
        then()
    }

    /** Rebuilds a food from what was logged, for entries whose food has since been deleted. */
    private fun DiaryEntryEntity.toFood() = Food(
        key = foodKey, name = name, brand = brand, isLiquid = isLiquid,
        states = listOf(FoodState(stateLabel, stateKind, nutrients.toDomain() * (100 / grams), provenance = provenance)),
        servingGrams = (grams / quantity).takeIf { measureId == "serving" },
    )
}
