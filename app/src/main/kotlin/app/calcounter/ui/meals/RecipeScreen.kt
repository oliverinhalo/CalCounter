package app.calcounter.ui.meals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.SavedMealRepository.Companion.toItems
import app.calcounter.data.db.SavedMealEntity
import app.calcounter.domain.Amounts
import app.calcounter.domain.Recipe
import app.calcounter.domain.RecipeTextParser
import app.calcounter.domain.SharedLink
import app.calcounter.ui.add.MealDraft
import app.calcounter.ui.add.ReadActions
import app.calcounter.ui.add.ReadMeal
import app.calcounter.ui.add.ReadMealList
import app.calcounter.ui.components.AppField
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.FormCard
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.NumberField
import app.calcounter.ui.components.PageGutter
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.RollingFigure
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.SectionTitle
import app.calcounter.ui.components.asTallAsPrimary
import app.calcounter.ui.components.rememberTyping
import app.calcounter.ui.energy
import app.calcounter.ui.number
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import java.time.LocalDate
import kotlinx.coroutines.launch

/** @property leftOut ingredients with no amount or next to no energy, which aren't counted. */
data class RecipeState(
    val name: String, val servings: String, val leftOut: List<String> = emptyList(), val pageKcal: Double? = null,
    /** False while the ingredients are looked up. */
    val ready: Boolean = false,
) {
    val count: Double? get() = Amounts.parse(servings)?.takeIf { it > 0 }
}

/** Turns a recipe's list of ingredients into a saved meal, once whoever cooks it has looked it over. */
class RecipeViewModel(private val app: AppContainer, recipe: Recipe) : ViewModel() {
    val draft = MealDraft(app, inRecipe = true)
    var state by mutableStateOf(RecipeState(recipe.name, Amounts.format(recipe.servings), pageKcal = recipe.kcalPerServing))
        private set
    private var saved = false

    init {
        viewModelScope.launch {
            val read = app.mealReader.readIngredients(recipe.ingredients)
            draft.add(read.items)
            state = state.copy(leftOut = read.leftOut, ready = true)
        }
    }

    fun setName(name: String) {
        state = state.copy(name = name)
    }

    fun setServings(servings: String) {
        state = state.copy(servings = servings)
    }

    fun save(then: (Long) -> Unit) {
        if (saved) return
        saved = true
        val today = LocalDate.now()
        val now = System.currentTimeMillis()
        val items = draft.meal.known.mapNotNull { it.toEntry(today, 0, now) }.flatMap { it.toItems() }
        viewModelScope.launch { then(app.savedMeals.save(SavedMealEntity(name = state.name.trim(), servings = state.count ?: 1.0, cookedGrams = null, updatedAt = now), items)) }
    }
}

data class RecipeActions(
    val setName: (String) -> Unit = {}, val setServings: (String) -> Unit = {}, val items: ReadActions = ReadActions(),
    val save: () -> Unit = {}, val saveAndLog: () -> Unit = {}, val back: () -> Unit = {},
)

@Composable
fun RecipeScreen(viewModel: RecipeViewModel, onBack: () -> Unit, onSaved: (Long) -> Unit, onLog: (String) -> Unit) = RecipeContent(
    viewModel.state, viewModel.draft.meal,
    RecipeActions(
        viewModel::setName, viewModel::setServings, viewModel.draft.actions,
        save = { viewModel.save(onSaved) }, saveAndLog = { viewModel.save { onLog(SavedMealRepository.PREFIX + it) } }, back = onBack,
    ),
)

@Composable
fun RecipeContent(state: RecipeState, meal: ReadMeal, actions: RecipeActions) = Screen(
    "Recipe", actions.back, Modifier.imePadding(),
    bottom = {
        if (state.ready) Row(Modifier.padding(horizontal = CardMargin, vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
            val canSave = state.name.isNotBlank() && state.count != null && meal.known.isNotEmpty()
            SecondaryButton("Save", actions.save, Modifier.weight(1f).asTallAsPrimary(), enabled = canSave)
            PrimaryButton("Save and log", actions.saveAndLog, Modifier.weight(1.4f), enabled = canSave)
        }
    },
) {
    ReadMealList(
        meal, actions.items, Modifier.weight(1f),
        above = {
            item(key = "summary") { Summary(state, meal, actions) }
            if (meal.items.isNotEmpty()) item(key = "title") { SectionTitle("Ingredients", Modifier.padding(top = 8.dp)) }
        },
        below = {
            if (state.leftOut.isNotEmpty()) item(key = "left out") {
                Text(
                    "Not counted, as there's no amount or next to no energy: ${state.leftOut.joinToString(", ")}.",
                    Modifier.padding(horizontal = PageGutter, vertical = 14.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
private fun Summary(state: RecipeState, meal: ReadMeal, actions: RecipeActions) = FormCard {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val unit = LocalEnergyUnit.current
    AppField(state.name, actions.setName, "Name", Modifier.fillMaxWidth(), isError = state.name.isBlank(), keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done))
    NumberField(state.servings, actions.setServings, "Servings", Modifier.fillMaxWidth(), isError = state.count == null, imeAction = ImeAction.Done)
    Row {
        RollingFigure(unit.number(meal.kcal / (state.count ?: 1.0)), Figures.Large, Modifier.alignByBaseline())
        Text("${unit.label} a serving", Modifier.alignByBaseline().padding(start = 8.dp), style = MaterialTheme.typography.titleMedium, color = muted)
    }
    if (state.pageKcal != null) Text("The recipe itself says ${energy(state.pageKcal)}.", style = MaterialTheme.typography.bodyMedium, color = muted)
}

/** Takes a link to a recipe, or its ingredients as text. */
@Composable
fun ColumnScope.RecipeInput(onLink: (SharedLink) -> Unit, onRecipe: (Recipe) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var failed by rememberSaveable { mutableStateOf(false) }
    val change = { typed: String ->
        text = typed
        failed = false
    }
    Column(Modifier.padding(horizontal = Gutter), Arrangement.spacedBy(12.dp)) {
        Text("Meal from a recipe", style = MaterialTheme.typography.titleLarge)
        AppField(
            text, change, "Link, or ingredients with one on each line", Modifier.fillMaxWidth(), isError = failed,
            supporting = if (failed) "Needs a link, or at least two ingredients on lines of their own" else "Sharing a recipe page to CalCounter from your browser does the same.",
            typing = rememberTyping(text, change, longest = 8_000) { true }, lines = TextFieldLineLimits.MultiLine(4, 10),
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        PrimaryButton("Read it", {
            // The recipe first, because a copied one often says where it is from.
            val recipe = RecipeTextParser.parse(text)
            val link = SharedLink.parse(text)
            if (recipe != null) onRecipe(recipe) else if (link != null) onLink(link) else failed = true
        }, Modifier.fillMaxWidth(), enabled = text.isNotBlank())
    }
}
