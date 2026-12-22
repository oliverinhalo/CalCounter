package app.calcounter.ui.food

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.data.Portion
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.domain.Addition
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.Amounts
import app.calcounter.domain.CookedAs
import app.calcounter.domain.Cooking
import app.calcounter.domain.CookingGuide
import app.calcounter.domain.CookingGuide.asAddition
import app.calcounter.domain.CookingMethod
import app.calcounter.domain.CookingPlan
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasureCatalog
import app.calcounter.domain.StateKind
import app.calcounter.ui.Target
import app.calcounter.ui.TargetWriter
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/**
 * What the portion screen knows about cooking the food.
 *
 * @property plan null until the user says how it was cooked.
 * @property past how foods of this kind were cooked before, newest first.
 * @property pantry the fats, seasonings and sauces that can be added, by key.
 */
data class CookingChoices(val type: CookedAs, val plan: CookingPlan? = null, val past: List<CookingPlan> = emptyList(), val pantry: Map<String, Food> = emptyMap()) {
    /** Those used before with this kind of food come first. */
    val sauces: List<Addition>
        get() = (past.flatMap { it.cooking.additions }.filter { it.role == AdditionRole.Sauce } +
            type.sauces.mapNotNull { pantry[CookingGuide.sauceKey(it)]?.let { sauce -> sauce.asAddition(AdditionRole.Sauce, CookingGuide.sauceGrams(sauce)) } }).distinctBy { it.key }
}

data class PortionState(
    val food: Food,
    val state: FoodState,
    val measures: List<Measure>,
    val measure: Measure,
    /** What is typed in the amount box: a number or a sum, or for a moment nothing or half of it. */
    val amount: String,
    val target: Target,
    val meals: List<MealSlotEntity> = emptyList(),
    /** Set when changing something already in the diary. */
    val editing: DiaryEntryEntity? = null,
    val calibrations: Map<String, Double> = emptyMap(),
    /** Null for food that isn't cooked at home. */
    val cooking: CookingChoices? = null,
    /** The energy left for the day before this food. Null for an ingredient. */
    val room: Double? = null,
) {
    val quantity: Double? get() = Amounts.sum(amount)

    /** The food alone. */
    private val plain: Portion? get() = quantity?.let { Portion(food, state, measure, it) }?.takeIf { it.grams <= MAX_GRAMS }

    /** The uncooked weight, or the last one that made sense while the amount is being retyped. */
    val rawGrams: Double get() = plain?.rawGrams ?: cooking?.plan?.raw ?: 0.0

    /** What was added, in proportion to the amount on the plate. */
    val cooked: Cooking? get() = cooking?.plan?.at(rawGrams)
    val portion: Portion? get() = plain?.copy(cooking = cooked ?: Cooking())

    /** The energy left for the day after it. */
    val leaves: Double? get() = room?.let { room -> portion?.let { room - it.nutrients.kcal } }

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

/**
 * What the portion screen starts with, when that isn't simply the same as last time: the amount typed in the search, or that
 * of the row that was tapped.
 *
 * @property grams the weight, for when the food no longer has that measure.
 */
@Serializable
data class StartingAmount(val state: String?, val measure: String, val quantity: Double, val grams: Double) {
    companion object {
        fun of(portion: Portion) = StartingAmount(portion.state.label, portion.measure.id, portion.quantity, portion.grams)
        fun of(entry: DiaryEntryEntity) = StartingAmount(entry.stateLabel, entry.measureId, entry.quantity, entry.grams)
    }
}

sealed interface PortionScreenState {
    data object Loading : PortionScreenState
    data object Missing : PortionScreenState
    data class Ready(val value: PortionState) : PortionScreenState
}

class PortionViewModel(
    private val app: AppContainer, private val key: String, target: Target, private val entryId: Long, private val startingAmount: StartingAmount? = null,
) : ViewModel() {
    private val writer = TargetWriter(app)

    /** Set once saving or deleting starts, so a second tap can't log the food twice. */
    private var closing = false

    /** Compose state rather than a flow, which would reach the amount field a frame late and undo fast typing. */
    var state by mutableStateOf<PortionScreenState>(PortionScreenState.Loading)
        private set

    val isFavourite: StateFlow<Boolean> = app.foods.observeFavouriteKeys().map { key in it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        viewModelScope.launch {
            val entry = if (entryId != 0L) app.diary.entry(entryId) else null
            val previous = entry ?: app.foods.lastUse(key)
            // Photo estimates and deleted foods live on only in the diary.
            val food = app.foods.get(key) ?: previous?.takeIf { it.grams > 0 }?.toFood()
            if (food == null) {
                state = PortionScreenState.Missing
                return@launch
            }
            val resolved = if (entry != null) target.copy(date = entry.date, mealId = entry.mealId) else target.copy(mealId = writer.meal(target)?.id ?: 0)
            val room = async { if (resolved.isDiary) app.whatFits.left(resolved.day) + (entry?.nutrients?.kcal ?: 0.0) else null }
            val cooking = CookedAs.of(food)?.let { type ->
                // Read before the screen opens, so the first tap on a pan already knows the oil that goes with it.
                val pantry = async { app.foods.getAll(CookingGuide.fats + CookingGuide.SALT + CookingGuide.PEPPER + CookingGuide.sauces) }
                CookingChoices(type, plan = previous?.cooking?.toPlan(), past = app.diary.cookedBefore(type), pantry = pantry.await())
            }
            val amount = entry?.let(StartingAmount::of) ?: startingAmount ?: previous?.let(StartingAmount::of)
            state = PortionScreenState.Ready(start(food, amount, resolved).copy(editing = entry, meals = app.diary.meals(), cooking = cooking, room = room.await()))
            app.foods.observeCalibrations(key).collect { calibrations -> edit { it.with(calibrations = calibrations) } }
        }
    }

    private suspend fun start(food: Food, amount: StartingAmount?, target: Target): PortionState {
        if (amount == null) {
            val initial = Portion.initial(food, app.settings.current().preferredState)
            return PortionState(food, initial.state, MeasureCatalog.forFood(food, initial.state), initial.measure, Amounts.format(initial.quantity), target)
        }
        val state = food.state(amount.state)
        val measures = MeasureCatalog.forFood(food, state)
        val remembered = measures.find { it.id == amount.measure }
        // If the measure no longer exists, the weight still does.
        return PortionState(food, state, measures, remembered ?: measures.first(), if (remembered != null) Amounts.format(amount.quantity) else Amounts.grams(amount.grams), target)
    }

    private fun edit(change: (PortionState) -> PortionState) {
        val current = state
        if (current is PortionScreenState.Ready) state = PortionScreenState.Ready(change(current.value))
    }

    private fun PortionState.with(state: FoodState = this.state, calibrations: Map<String, Double> = this.calibrations): PortionState {
        val measures = MeasureCatalog.forFood(food, state, calibrations)
        val same = measures.find { it.id == measure.id }
        val base = copy(state = state, measures = measures, calibrations = calibrations)
        return if (same != null) base.copy(measure = same) else base.copy(measure = measures.first(), amount = Amounts.grams(portion?.grams ?: 100.0))
    }

    /** Keeps the number: the user is saying how the weighed food was, not asking for a conversion. */
    fun setState(state: FoodState) = edit { it.with(state = state).withoutDoubleFat() }

    /** Values measured on fried food already hold the oil, so it mustn't be added again. */
    private fun PortionState.withoutDoubleFat(): PortionState {
        val plan = cooking?.plan ?: return this
        return if (CookingGuide.includesFat(state)) copy(cooking = cooking.copy(plan = plan.copy(cooking = plan.cooking.without(AdditionRole.Fat)))) else this
    }

    /** Switches to the other state and converts, for "I have 150 g cooked, what was that dry?". */
    fun useEquivalent() = edit { current ->
        val (state, grams) = current.equivalent ?: return@edit current
        val switched = current.with(state = state).withoutDoubleFat()
        switched.copy(measure = switched.measures.first(), amount = Amounts.grams(grams))
    }

    fun setAmount(amount: String) = edit { it.copy(amount = amount) }

    fun setMeasure(measure: Measure) = edit { current ->
        if (measure.id == current.measure.id) return@edit current
        current.copy(measure = measure, amount = if (measure.isWeight) Amounts.grams(current.portion?.grams ?: 100.0) else "1")
    }

    /** Keeps the number and counts it in grams. */
    fun useAsGrams() = edit { it.copy(measure = it.measures.first()) }

    private fun cook(change: PortionState.(CookingChoices) -> CookingPlan?) = edit { current ->
        val choices = current.cooking ?: return@edit current
        current.copy(cooking = choices.copy(plan = current.change(choices)))
    }

    /** Fills in what usually goes with [method], keeping the sauces. Choosing the same one again clears it. */
    fun setMethod(method: CookingMethod) = cook { choices ->
        val sauces = cooked?.additions.orEmpty().filter { it.role == AdditionRole.Sauce }
        val base = if (choices.plan?.cooking?.method == method) CookingPlan(Cooking(), rawGrams)
        else CookingGuide.plan(choices.type, method, state, rawGrams, choices.past, choices.pantry)
        base.copy(cooking = base.cooking.copy(additions = base.cooking.additions + sauces)).takeUnless { it.cooking.isEmpty }
    }

    fun setSplash(splash: Boolean) = cook { CookingPlan((cooked ?: Cooking()).copy(splash = splash), rawGrams) }

    /** Adds or changes one thing. No grams takes it out again. */
    fun setAddition(addition: Addition) = cook { CookingPlan((cooked ?: Cooking()).with(addition), rawGrams).takeUnless { it.cooking.isEmpty } }

    fun removeFat() = cook { CookingPlan((cooked ?: Cooking()).without(AdditionRole.Fat), rawGrams) }

    /** Keeps the amount when one fat is swapped for another. */
    fun setFat(food: Food) = cook { choices ->
        val method = choices.plan?.cooking?.method
        val grams = cooked?.find(AdditionRole.Fat)?.grams
            ?: CookingGuide.suggest(AdditionRole.Fat, choices.type, method, state, rawGrams).takeIf { it > 0 }
            ?: TEASPOON_OF_FAT
        CookingPlan((cooked ?: Cooking()).with(food.asAddition(AdditionRole.Fat, grams)), rawGrams)
    }

    /** For a sauce the guide doesn't know, such as a brand from the shop. */
    suspend fun findSauces(query: String): List<Food> = app.foods.search(query).foods.take(SAUCES_FOUND)

    fun setMeal(meal: MealSlotEntity) = edit { it.copy(target = it.target.copy(mealId = meal.id)) }

    fun setFavourite(favourite: Boolean) {
        viewModelScope.launch { app.foods.setFavourite(key, favourite) }
    }

    fun calibrate(measure: Measure, grams: Double?) {
        viewModelScope.launch { app.foods.calibrate(key, measure.id, grams) }
    }

    fun save(then: () -> Unit) {
        val current = (state as? PortionScreenState.Ready)?.value ?: return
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
        val entry = (state as? PortionScreenState.Ready)?.value?.editing ?: return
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
        states = listOf(FoodState(stateLabel, stateKind, foodNutrients.toDomain() * (100 / grams), provenance = provenance)),
        servingGrams = (grams / quantity).takeIf { measureId == "serving" },
    )

    private companion object {
        const val TEASPOON_OF_FAT = 4.5
        const val SAUCES_FOUND = 20
    }
}
