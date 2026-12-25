package app.calcounter.ui.meals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.data.QuickCalories
import app.calcounter.data.SavedMeal
import app.calcounter.data.SavedMealRepository.Companion.toIngredients
import app.calcounter.data.db.SavedMealItemEntity
import app.calcounter.data.isQuick
import app.calcounter.domain.Amounts
import app.calcounter.domain.Nutrients
import app.calcounter.ui.components.AppField
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.CardPiece
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.FoodLine
import app.calcounter.ui.components.FormCard
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.MacroLine
import app.calcounter.ui.components.NumberField
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.RollingFigure
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.SectionTitle
import app.calcounter.ui.components.SideBySide
import app.calcounter.ui.components.SumField
import app.calcounter.ui.components.pictureOf
import app.calcounter.ui.countText
import app.calcounter.ui.diary.QuickCaloriesSheet
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.nameForMealOf
import app.calcounter.ui.number
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import java.time.LocalDate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Stores every change as it is made, so there is no save button to forget. */
class SavedMealViewModel(private val app: AppContainer, private val id: Long) : ViewModel(app.screenScope()) {
    val state: StateFlow<SavedMeal?> = app.savedMeals.observe().map { all -> all.find { it.entity.id == id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun change(edit: (SavedMeal) -> SavedMeal) {
        // Undispatched keeps the order in which letters were typed.
        app.scope.launch(start = CoroutineStart.UNDISPATCHED) { app.savedMeals.change(id, edit) }
    }

    fun setName(name: String) = change { it.copy(entity = it.entity.copy(name = name.trim())) }

    fun setServings(servings: Double) = change { it.copy(entity = it.entity.copy(servings = servings)) }

    fun setCookedGrams(grams: Double?) = change { it.copy(entity = it.entity.copy(cookedGrams = grams)) }

    fun remove(item: SavedMealItemEntity) {
        change { meal -> meal.copy(items = meal.items.filter { it.id != item.id }) }
        app.messages.show("Removed ${item.name}", "Undo") { app.savedMeals.addItems(id, listOf(item), before = item.position) }
    }

    fun changeCalories(item: SavedMealItemEntity, name: String, nutrients: Nutrients) {
        val changed = QuickCalories.entry(name, nutrients, LocalDate.now(), mealId = 0).toIngredients()
        app.scope.launch { app.savedMeals.replaceItem(id, item.id, changed) }
    }

    fun delete(then: () -> Unit) {
        val meal = state.value ?: return
        app.scope.launch {
            app.savedMeals.delete(id)
            app.messages.show("Deleted ${meal.entity.name.ifBlank { "meal" }}", "Undo") { app.savedMeals.save(meal.entity, meal.items) }
        }
        then()
    }

    /** A meal left without a name is named after its ingredients. Without those, it's not kept. */
    private suspend fun finish() = app.savedMeals.change(id) { meal ->
        when {
            meal.entity.name.isNotBlank() -> meal
            meal.items.isEmpty() -> null
            else -> meal.copy(entity = meal.entity.copy(name = nameForMealOf(meal.items.map { it.name to it.nutrients.kcal })))
        }
    }

    fun leave() {
        app.scope.launch { finish() }
    }

    fun finishAndThen(then: () -> Unit) {
        viewModelScope.launch {
            finish()
            then()
        }
    }
}

data class SavedMealActions(
    val setName: (String) -> Unit = {}, val setServings: (Double) -> Unit = {}, val setCookedGrams: (Double?) -> Unit = {},
    val remove: (SavedMealItemEntity) -> Unit = {}, val changeAmount: (SavedMealItemEntity) -> Unit = {}, val changeCalories: (SavedMealItemEntity, String, Nutrients) -> Unit = { _, _, _ -> },
    val delete: () -> Unit = {}, val addItem: () -> Unit = {}, val log: () -> Unit = {}, val back: () -> Unit = {},
)

@Composable
fun SavedMealScreen(viewModel: SavedMealViewModel, onBack: () -> Unit, onAddItem: () -> Unit, onChangeItem: (SavedMealItemEntity) -> Unit, onLog: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val leave = {
        viewModel.leave()
        onBack()
    }
    BackHandler(onBack = leave)
    state?.let { meal ->
        SavedMealContent(
            meal,
            SavedMealActions(
                viewModel::setName, viewModel::setServings, viewModel::setCookedGrams, viewModel::remove, onChangeItem, viewModel::changeCalories,
                { viewModel.delete(onBack) }, onAddItem, { viewModel.finishAndThen { onLog(meal.key) } }, leave,
            ),
        )
    }
}

@Composable
fun SavedMealContent(meal: SavedMeal, actions: SavedMealActions) {
    var name by rememberSaveable { mutableStateOf(meal.entity.name) }
    var servings by rememberSaveable { mutableStateOf(Amounts.format(meal.entity.servings)) }
    var cooked by rememberSaveable { mutableStateOf(meal.entity.cookedGrams?.let(Amounts::format).orEmpty()) }
    var changingCalories by remember { mutableStateOf<SavedMealItemEntity?>(null) }
    // Logging a meal without a name gives it one, which is there on the way back.
    LaunchedEffect(Unit) { if (name.isBlank()) name = meal.entity.name }
    Screen(
        "Saved meal", actions.back, Modifier.imePadding(), actions = { IconAction(R.drawable.ic_delete, "Delete this meal", actions.delete) },
        bottom = { if (meal.items.isNotEmpty()) PrimaryButton("Log this meal", actions.log, Modifier.fillMaxWidth().padding(horizontal = CardMargin, vertical = 10.dp)) },
    ) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp)) {
            item(key = "name") { FormCard { AppField(name, { name = it; actions.setName(it) }, "Name", Modifier.fillMaxWidth(), keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done)) } }
            item(key = "title") { SectionTitle("Ingredients", Modifier.padding(top = 8.dp)) }
            if (meal.items.isEmpty()) item(key = "empty") { EmptyState("What goes in it?", "Add each ingredient with the weight you use. Raw and cooked weights both work.") }
            itemsIndexed(meal.items, key = { _, item -> item.id }) { index, item ->
                CardPiece(index, meal.items.size, Modifier.animateItem()) {
                    Item(item, onOpen = { if (QuickCalories.isQuick(item.foodKey)) changingCalories = item else actions.changeAmount(item) }, onRemove = { actions.remove(item) })
                }
            }
            item(key = "add") { SecondaryButton("Add ingredient", actions.addItem, Modifier.fillMaxWidth().padding(horizontal = CardMargin, vertical = 12.dp), icon = R.drawable.ic_add) }
            if (meal.items.isNotEmpty()) item(key = "yield") {
                FormCard {
                    Text("How much it makes", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    SideBySide(
                        { NumberField(servings, { text -> servings = text; Amounts.parse(text)?.let(actions.setServings) }, "Servings", it, isError = Amounts.parse(servings) == null) },
                        { SumField(cooked, { text -> cooked = text; actions.setCookedGrams(Amounts.sum(text)) }, "Cooked weight", it, "g") },
                    )
                    Text(
                        when {
                            !meal.isWeightKnown -> "Not all of this has a weight. Weigh the finished dish to log portions by weight."
                            meal.entity.cookedGrams == null -> "Weigh the finished dish to log portions by weight."
                            else -> "A portion is a share of the finished ${Amounts.grams(meal.finishedGrams)} g."
                        },
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row {
                        RollingFigure(LocalEnergyUnit.current.number(meal.perServing.kcal), Figures.Large, Modifier.alignByBaseline())
                        Text(
                            "${LocalEnergyUnit.current.label} a serving", Modifier.alignByBaseline().padding(start = 8.dp),
                            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    MacroLine(meal.perServing)
                }
            }
        }
    }
    changingCalories?.let { item ->
        QuickCaloriesSheet({ changingCalories = null }, item.name, item.nutrients.toDomain(), "Save calories") { newName, nutrients ->
            changingCalories = null
            actions.changeCalories(item, newName, nutrients)
        }
    }
}

@Composable
private fun Item(item: SavedMealItemEntity, onOpen: () -> Unit, onRemove: () -> Unit) {
    val amount = when {
        QuickCalories.isQuick(item.foodKey) -> "Calories only"
        item.grams > 0 -> "${Amounts.grams(item.grams)} g"
        else -> countText(item.quantity, item.measureLabel)
    }
    FoodLine(
        item.name, pictureOf(item.name, item.stateLabel), listOfNotNull(amount, item.stateLabel?.lowercaseFirst()).joinToString(" "),
        kcal = item.nutrients.kcal, onClick = onOpen, clickLabel = "Change the amount",
    ) { CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) { IconAction(R.drawable.ic_close, "Remove ${item.name}", onRemove) } }
}
