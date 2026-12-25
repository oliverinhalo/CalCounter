package app.calcounter.ui.food

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.data.MealContents
import app.calcounter.data.Portion
import app.calcounter.data.SavedMealRepository.Companion.toFood
import app.calcounter.data.SavedMealRepository.Companion.toIngredients
import app.calcounter.data.db.CookingRecord
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.db.SavedMealItemEntity
import app.calcounter.data.isQuick
import app.calcounter.data.knownGrams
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
import app.calcounter.domain.Piece
import app.calcounter.domain.StateKind
import app.calcounter.domain.meantBy
import app.calcounter.ui.Target
import app.calcounter.ui.TargetWriter
import app.calcounter.ui.foods
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** @property plan null until the user says how it was cooked. */
data class CookingChoices(val type: CookedAs, val plan: CookingPlan? = null, val pastNewestFirst: List<CookingPlan> = emptyList(), val pantry: Map<String, Food> = emptyMap()) {
    val saucesUsedBeforeFirst: List<Addition>
        get() = (pastNewestFirst.flatMap { it.cooking.additions }.filter { it.role == AdditionRole.Sauce } +
            type.sauces.mapNotNull { pantry[CookingGuide.sauceKey(it)]?.let { sauce -> sauce.asAddition(AdditionRole.Sauce, CookingGuide.usualHelping(sauce)) } }).distinctBy { it.key }
}

data class PortionState(
    val food: Food,
    val state: FoodState,
    val measures: List<Measure>,
    val measure: Measure,
    val amount: String,
    val target: Target,
    val meals: List<MealSlotEntity> = emptyList(),
    val entryToChange: DiaryEntryEntity? = null,
    val ingredientToChange: SavedMealItemEntity? = null,
    val calibrations: Map<String, Double> = emptyMap(),
    /** Null for food that isn't cooked at home. */
    val cooking: CookingChoices? = null,
    /** Null for an ingredient. */
    val kcalLeftBefore: Double? = null,
    /** Null for anything but a saved meal. */
    val contents: MealContents? = null,
) {
    val isChange: Boolean get() = entryToChange != null || ingredientToChange != null
    val quantity: Double? get() = Amounts.sum(amount)

    private val withoutAdditions: Portion? get() = quantity?.let { Portion(food, state, measure, it) }?.takeIf { it.grams <= MAX_GRAMS }

    /** The uncooked weight, or the last one that made sense while the amount is being retyped. */
    val rawGrams: Double get() = withoutAdditions?.rawGrams ?: cooking?.plan?.rawGrams ?: 0.0

    val cookingOfThisAmount: Cooking? get() = cooking?.plan?.at(rawGrams)
    val portion: Portion? get() = withoutAdditions?.copy(cooking = cookingOfThisAmount ?: Cooking())

    /** What this much of a saved meal is made of. */
    val foodsInPortion: List<DiaryEntryEntity>? get() = contents?.let { contents -> portion?.let { contents.inPortion(it.grams) } }

    val kcalLeftAfter: Double? get() = kcalLeftBefore?.let { before -> portion?.let { before - it.nutrients.kcal } }

    /** The number typed, when it reads like a weight from the scale but is about to be counted in breasts or bowls. */
    val probablyGrams: Double?
        get() = quantity?.takeIf { !measure.isWeight && food.isWeightKnown && it >= 10 && (it >= 50 || it * measure.grams > 2_500) }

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
 * @property measure its id, or its label in a saved meal, which doesn't store the id.
 * @property grams for when the food no longer has that measure, or 0 if nobody knows them.
 */
@Serializable
data class StartingAmount(val state: String?, val measure: String, val quantity: Double, val grams: Double, val cooking: CookingRecord? = null) {
    companion object {
        fun of(portion: Portion) = StartingAmount(portion.state.label, portion.measure.id, portion.quantity, portion.knownGrams ?: 0.0, portion.cookingRecord())
        fun of(entry: DiaryEntryEntity) = StartingAmount(entry.stateLabel, entry.measureId, entry.quantity, entry.grams)
        fun of(ingredient: SavedMealItemEntity) = StartingAmount(ingredient.stateLabel, ingredient.measureLabel, ingredient.quantity, ingredient.grams)
    }
}

sealed interface PortionScreenState {
    data object Loading : PortionScreenState
    data object Missing : PortionScreenState
    data class Ready(val value: PortionState) : PortionScreenState
}

class PortionViewModel(
    private val app: AppContainer, private val key: String, target: Target, private val entryId: Long, private val startingAmount: StartingAmount? = null,
) : ViewModel(app.screenScope()) {
    private val writer = TargetWriter(app)

    /** Makes a second tap do nothing, so that the food isn't logged twice. */
    private var isClosing = false

    /** Compose state rather than a flow, which would reach the amount field a frame late and undo fast typing. */
    var state by mutableStateOf<PortionScreenState>(PortionScreenState.Loading)
        private set

    val isFavourite: StateFlow<Boolean> = app.foods.observeFavouriteKeys().map { key in it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        viewModelScope.launch {
            val entry = if (target.isDiary && entryId != 0L) app.diary.entry(entryId) else null
            val ingredient = if (target.isDiary) null else app.savedMeals.get(target.savedMealId)?.items?.find { it.id == entryId }
            val previous = entry ?: app.foods.lastUse(key)
            // Photo estimates and deleted foods live on only where they were used.
            val food = app.foods.get(key) ?: previous?.takeIf { !it.isQuick }?.toFood() ?: ingredient?.toFood()
            if (food == null) {
                state = PortionScreenState.Missing
                return@launch
            }
            val resolved = if (entry != null) target.copy(date = entry.date, mealId = entry.mealId) else target.copy(mealId = writer.meal(target)?.id ?: 0)
            val kcalLeftBefore = async { if (resolved.isDiary) app.whatFits.kcalLeft(resolved.day) + (entry?.nutrients?.kcal ?: 0.0) else null }
            val cooking = CookedAs.of(food)?.let { type ->
                // Read before the screen opens, so the first tap on a pan already knows the oil that goes with it.
                val pantry = async { app.foods.cookingIngredients() }
                // What an ingredient was cooked in is an ingredient of its own.
                val plan = if (ingredient == null) (startingAmount?.cooking ?: previous?.cooking)?.toPlan() else null
                CookingChoices(type, plan, pastNewestFirst = app.foods.cookedBeforeNewestFirst(type), pantry = pantry.await())
            }
            val contents = app.foods.contentsOf(key)
            val amount = ingredient?.let(StartingAmount::of) ?: entry?.let(StartingAmount::of) ?: startingAmount ?: previous?.let(StartingAmount::of)
            state = PortionScreenState.Ready(
                start(food, amount, resolved).copy(
                    entryToChange = entry, ingredientToChange = ingredient, meals = app.diary.meals(), cooking = cooking, kcalLeftBefore = kcalLeftBefore.await(), contents = contents,
                ),
            )
            app.foods.observeCalibrations(key).collect { calibrations -> edit { it.with(calibrations = calibrations) } }
        }
    }

    private suspend fun start(food: Food, amount: StartingAmount?, target: Target): PortionState {
        if (amount == null) {
            val initial = Portion.initial(food, app.foods.usualState(food, app.settings.current().preferredState))
            return PortionState(food, initial.state, MeasureCatalog.forFood(food, initial.state), initial.measure, Amounts.format(initial.quantity), target)
        }
        val state = food.state(amount.state)
        val measures = MeasureCatalog.forFood(food, state)
        val measure = measures.find { it.id == amount.measure || it.label == amount.measure }
        val portion = Portion.again(food, state, measures, measure?.id.orEmpty(), amount.quantity, amount.grams)
        val isSameMeasure = portion.measure == measure
        return PortionState(food, state, measures, portion.measure, if (isSameMeasure) Amounts.format(portion.quantity) else Amounts.grams(portion.quantity), target)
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

    fun convertToOtherState() = edit { current ->
        val (state, grams) = current.equivalent ?: return@edit current
        val switched = current.with(state = state).withoutDoubleFat()
        switched.copy(measure = switched.measures.first(), amount = Amounts.grams(grams))
    }

    fun setAmount(amount: String) = edit { current ->
        val typed = Amounts.sum(amount)
        current.copy(amount = amount, measure = if (typed == null) current.measure else current.measures.meantBy(typed, current.measure))
    }

    fun setMeasure(measure: Measure) = edit { current ->
        if (measure.id == current.measure.id) return@edit current
        current.copy(measure = measure, amount = if (measure.isWeight) Amounts.grams(current.portion?.grams ?: 100.0) else "1")
    }

    fun countInGrams() = edit { it.copy(measure = it.measures.first()) }

    private fun cook(change: PortionState.(CookingChoices) -> CookingPlan?) = edit { current ->
        val choices = current.cooking ?: return@edit current
        current.copy(cooking = choices.copy(plan = current.change(choices)))
    }

    /** Choosing the same one again clears it. */
    fun setMethod(method: CookingMethod) = cook { choices ->
        val sauces = cookingOfThisAmount?.additions.orEmpty().filter { it.role == AdditionRole.Sauce }
        val base = if (choices.plan?.cooking?.method == method) CookingPlan(Cooking(), rawGrams)
        else CookingGuide.plan(choices.type, method, state, rawGrams, choices.pastNewestFirst, choices.pantry)
        base.copy(cooking = base.cooking.copy(additions = base.cooking.additions + sauces)).takeUnless { it.cooking.isEmpty }
    }

    fun setSplash(splash: Boolean) = cook { CookingPlan((cookingOfThisAmount ?: Cooking()).copy(splash = splash), rawGrams) }

    /** No grams takes it out again. */
    fun setAddition(addition: Addition) = cook { CookingPlan((cookingOfThisAmount ?: Cooking()).with(addition), rawGrams).takeUnless { it.cooking.isEmpty } }

    fun removeFat() = cook { CookingPlan((cookingOfThisAmount ?: Cooking()).without(AdditionRole.Fat), rawGrams) }

    fun setFat(food: Food) = cook { choices ->
        val method = choices.plan?.cooking?.method
        val grams = CookingGuide.gramsOfChosenFat(food.key, choices.type, method, state, rawGrams, cookingOfThisAmount)
        CookingPlan((cookingOfThisAmount ?: Cooking()).with(food.asAddition(AdditionRole.Fat, grams)), rawGrams)
    }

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
        close(then) {
            val entry = current.entryToChange
            val ingredient = current.ingredientToChange
            when {
                entry != null -> app.diary.update(portion.toEntry(current.target.day, current.target.mealId, entry.loggedAt).copy(id = entry.id))
                ingredient != null -> app.savedMeals.replaceItem(ingredient.mealId, ingredient.id, portion.toEntry(current.target.day, mealId = 0).toIngredients())
                else -> writer.add(portion, current.target)
            }
        }
    }

    /** Leaves each food of a saved meal to be changed by itself, while the meal stays as it was saved. */
    fun saveSeparately(then: () -> Unit) {
        val current = (state as? PortionScreenState.Ready)?.value ?: return
        val separate = current.foodsInPortion ?: return
        close(then) {
            val entry = current.entryToChange
            val ingredient = current.ingredientToChange
            when {
                entry != null -> {
                    val ids = app.diary.replace(entry.copy(mealId = current.target.mealId), separate)
                    app.messages.show("Split ${entry.name} into ${foods(separate.size)}", "Undo") {
                        app.diary.undoDelete(entry)
                        app.diary.deleteAll(ids, LocalDate.ofEpochDay(entry.date))
                    }
                }
                ingredient != null -> app.savedMeals.replaceItem(ingredient.mealId, ingredient.id, separate.flatMap { it.toIngredients() })
                else -> writer.addAll(separate, current.target)
            }
        }
    }

    /** @param work outlives this screen, which closes straight away. */
    private fun close(then: () -> Unit, work: suspend () -> Unit) {
        if (isClosing) return
        isClosing = true
        app.scope.launch { work() }
        then()
    }

    fun delete(then: () -> Unit) {
        val entry = (state as? PortionScreenState.Ready)?.value?.entryToChange ?: return
        close(then) {
            app.diary.delete(entry)
            app.messages.show("Removed ${entry.name}", "Undo") { app.diary.undoDelete(entry) }
        }
    }

    /** For entries whose food has since been deleted. */
    private fun DiaryEntryEntity.toFood(): Food {
        val one = knownGrams?.div(quantity) ?: 100.0
        return Food(
            key = foodKey, name = name, brand = brand, isLiquid = isLiquid,
            states = listOf(FoodState(stateLabel, stateKind, foodNutrients.toDomain() * (100 / (one * quantity)), provenance = provenance)),
            pieces = listOf(Piece(measureLabel, one)).filter { measureId.startsWith(Measure.PIECE) },
            servingGrams = one.takeIf { measureId == Measure.SERVING },
            isWeightKnown = knownGrams != null,
        )
    }

    private companion object {
        const val SAUCES_FOUND = 20
    }
}
