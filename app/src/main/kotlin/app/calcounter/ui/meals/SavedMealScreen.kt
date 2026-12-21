package app.calcounter.ui.meals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.data.SavedMeal
import app.calcounter.data.db.SavedMealItemEntity
import app.calcounter.domain.Amounts
import app.calcounter.ui.components.AppBar
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.MacroLine
import app.calcounter.ui.components.NumberField
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.SectionTitle
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.number
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Every change is stored as it is made, so there is nothing to lose and no save button to forget. */
class SavedMealViewModel(private val app: AppContainer, private val id: Long) : ViewModel() {
    private val writing = Mutex()

    val state: StateFlow<SavedMeal?> = app.savedMeals.observe().map { all -> all.find { it.entity.id == id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun change(edit: (SavedMeal) -> SavedMeal) {
        app.scope.launch {
            writing.withLock {
                val changed = edit(app.savedMeals.get(id) ?: return@withLock)
                app.savedMeals.save(changed.entity, changed.items)
            }
        }
    }

    fun setName(name: String) = change { it.copy(entity = it.entity.copy(name = name.trim())) }

    fun setServings(servings: Double) = change { it.copy(entity = it.entity.copy(servings = servings)) }

    fun setCookedGrams(grams: Double?) = change { it.copy(entity = it.entity.copy(cookedGrams = grams)) }

    fun remove(item: SavedMealItemEntity) {
        change { meal -> meal.copy(items = meal.items.filter { it.id != item.id }) }
        app.messages.show("Removed ${item.name}", "Undo") { app.savedMeals.addItems(id, listOf(item)) }
    }

    fun delete(then: () -> Unit) {
        val meal = state.value ?: return
        app.scope.launch {
            app.savedMeals.delete(id)
            app.messages.show("Deleted ${meal.entity.name.ifBlank { "meal" }}", "Undo") { app.savedMeals.save(meal.entity.copy(id = 0), meal.items) }
        }
        then()
    }

    /** Drops a meal that was started and never filled in. */
    fun onLeave() {
        app.scope.launch {
            val meal = app.savedMeals.get(id) ?: return@launch
            if (meal.items.isEmpty() && meal.entity.name.isBlank()) app.savedMeals.delete(id)
        }
    }
}

data class SavedMealActions(
    val setName: (String) -> Unit = {}, val setServings: (Double) -> Unit = {}, val setCookedGrams: (Double?) -> Unit = {},
    val remove: (SavedMealItemEntity) -> Unit = {}, val delete: () -> Unit = {}, val addItem: () -> Unit = {}, val log: () -> Unit = {}, val back: () -> Unit = {},
)

@Composable
fun SavedMealScreen(viewModel: SavedMealViewModel, onBack: () -> Unit, onAddItem: () -> Unit, onLog: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val leave = {
        viewModel.onLeave()
        onBack()
    }
    BackHandler(onBack = leave)
    state?.let { meal ->
        SavedMealContent(
            meal,
            SavedMealActions(
                viewModel::setName, viewModel::setServings, viewModel::setCookedGrams, viewModel::remove, { viewModel.delete(onBack) },
                onAddItem, { onLog(meal.key) }, leave,
            ),
        )
    }
}

@Composable
fun SavedMealContent(meal: SavedMeal, actions: SavedMealActions) {
    var name by rememberSaveable { mutableStateOf(meal.entity.name) }
    var servings by rememberSaveable { mutableStateOf(Amounts.format(meal.entity.servings)) }
    var cooked by rememberSaveable { mutableStateOf(meal.entity.cookedGrams?.let(Amounts::format).orEmpty()) }
    LaunchedEffect(name) { if (name.trim() != meal.entity.name) actions.setName(name) }
    Column(Modifier.fillMaxSize().imePadding()) {
        AppBar("Saved meal", actions.back) { IconAction(R.drawable.ic_delete, "Delete this meal", actions.delete) }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
            item(key = "name") {
                OutlinedTextField(
                    name, { name = it }, Modifier.fillMaxWidth().padding(horizontal = Gutter), label = { Text("Name") }, singleLine = true,
                    shape = MaterialTheme.shapes.small, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                )
            }
            item(key = "title") { SectionTitle("Ingredients", Modifier.padding(top = 10.dp)) }
            if (meal.items.isEmpty()) item(key = "empty") { EmptyState("What goes in it?", "Add each ingredient with the weight you use. Raw and cooked weights both work.") }
            itemsIndexed(meal.items, key = { _, item -> item.id }) { index, item ->
                if (index > 0) HorizontalDivider(Modifier.padding(horizontal = Gutter), color = MaterialTheme.colorScheme.outlineVariant)
                Item(item) { actions.remove(item) }
            }
            item(key = "add") {
                SecondaryButton("Add ingredient", actions.addItem, Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 10.dp), icon = R.drawable.ic_add)
            }
            if (meal.items.isNotEmpty()) item(key = "yield") {
                Column(Modifier.padding(horizontal = Gutter, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Once it's made", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumberField(
                            servings, { text -> servings = text; Amounts.parse(text)?.let(actions.setServings) }, "Servings", Modifier.weight(1f),
                            isError = Amounts.parse(servings) == null,
                        )
                        NumberField(
                            cooked, { text -> cooked = text; actions.setCookedGrams(Amounts.parse(text)) }, "Cooked weight", Modifier.weight(1f),
                            suffix = "g", imeAction = ImeAction.Done,
                        )
                    }
                    Text(
                        if (meal.entity.cookedGrams == null) "Ingredients weigh ${Amounts.grams(meal.ingredientGrams)} g. Weigh the finished dish, without the pan, and you can log portions straight from the pot."
                        else "Portions are worked out from the finished ${Amounts.grams(meal.finishedGrams)} g, not the ${Amounts.grams(meal.ingredientGrams)} g that went in.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row {
                        Text(LocalEnergyUnit.current.number(meal.perServing.kcal), Modifier.alignByBaseline(), style = Figures.Large)
                        Text(
                            "${LocalEnergyUnit.current.label} a serving", Modifier.alignByBaseline().padding(start = 8.dp),
                            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    MacroLine(meal.perServing)
                }
            }
        }
        if (meal.items.isNotEmpty()) PrimaryButton("Log this meal", actions.log, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp))
    }
}

@Composable
private fun Item(item: SavedMealItemEntity, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = Gutter, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                listOfNotNull("${Amounts.grams(item.grams)} g", item.stateLabel?.lowercaseFirst()).joinToString(" "),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(LocalEnergyUnit.current.number(item.nutrients.kcal), style = Figures.Small)
        IconAction(R.drawable.ic_close, "Remove ${item.name}", onRemove)
    }
}
