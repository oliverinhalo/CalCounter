package app.calcounter.ui.meals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.data.SavedMeal
import app.calcounter.data.db.SavedMealEntity
import app.calcounter.domain.Amounts
import app.calcounter.domain.Food
import app.calcounter.domain.Recipe
import app.calcounter.domain.SaidFood
import app.calcounter.domain.SharedLink
import app.calcounter.ui.Target
import app.calcounter.ui.TargetWriter
import app.calcounter.ui.components.BottomSheet
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.CardPiece
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.FoodLine
import app.calcounter.ui.components.LogButton
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.SectionTitle
import app.calcounter.ui.components.pictureOf
import app.calcounter.ui.food.FoodRow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.add

data class LibraryState(val meals: List<SavedMeal>, val foods: List<Food>)

class LibraryViewModel(private val app: AppContainer) : ViewModel() {
    val state: StateFlow<LibraryState?> = combine(app.savedMeals.observe(), app.foods.observeOwn(), ::LibraryState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Logs the usual amount, or one serving of a meal that is new. */
    fun log(food: Food) {
        viewModelScope.launch { TargetWriter(app).add(app.mealReader.portion(food, SaidFood(food.name), null), Target.today()) }
    }

    fun newMeal(then: (Long) -> Unit) {
        viewModelScope.launch { then(app.savedMeals.save(SavedMealEntity(name = "", servings = 1.0, cookedGrams = null, updatedAt = 0), emptyList())) }
    }
}

data class LibraryNavigation(val meal: (Long) -> Unit, val food: (String) -> Unit, val newFood: () -> Unit, val link: (SharedLink) -> Unit = {}, val recipe: (Recipe) -> Unit = {})

@Composable
fun LibraryScreen(viewModel: LibraryViewModel, navigation: LibraryNavigation) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state?.let { LibraryContent(it, navigation, viewModel::log) { viewModel.newMeal(navigation.meal) } }
}

@Composable
fun LibraryContent(state: LibraryState, navigation: LibraryNavigation, onLog: (Food) -> Unit, onNewMeal: () -> Unit) = Screen("Meals and foods") {
    var fromRecipe by rememberSaveable { mutableStateOf(false) }
    if (fromRecipe) BottomSheet({ fromRecipe = false }) {
        RecipeInput({ fromRecipe = false; navigation.link(it) }, { fromRecipe = false; navigation.recipe(it) })
    }
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = CardMargin), Arrangement.spacedBy(10.dp)) {
                SecondaryButton("New meal", onNewMeal, Modifier.weight(1f), icon = R.drawable.ic_skillet)
                SecondaryButton("New food", navigation.newFood, Modifier.weight(1f), icon = R.drawable.ic_edit)
            }
            SecondaryButton("Meal from a recipe", { fromRecipe = true }, Modifier.fillMaxWidth().padding(start = CardMargin, end = CardMargin, top = 10.dp), icon = R.drawable.ic_download)
        }
        if (state.meals.isEmpty() && state.foods.isEmpty()) {
            item {
                EmptyState(
                    "Keep what you eat often",
                    "Build a meal once and log it in one tap. Weigh the pot after cooking and any portion you serve from it will be right.",
                )
            }
        }
        if (state.meals.isNotEmpty()) item { SectionTitle("Saved meals", Modifier.padding(top = 8.dp)) }
        itemsIndexed(state.meals, key = { _, meal -> meal.key }) { index, meal -> CardPiece(index, state.meals.size) { MealRow(meal, { navigation.meal(meal.entity.id) }, onLog) } }
        if (state.foods.isNotEmpty()) item { SectionTitle("Your foods", Modifier.padding(top = 8.dp)) }
        itemsIndexed(state.foods, key = { _, food -> food.key }) { index, food ->
            CardPiece(index, state.foods.size) { FoodRow(food, { navigation.food(food.key) }) { LogButton("Log ${food.name}") { onLog(food) } } }
        }
    }
}

@Composable
private fun MealRow(meal: SavedMeal, onOpen: () -> Unit, onLog: (Food) -> Unit) {
    val name = meal.entity.name.ifBlank { "Unnamed meal" }
    val food = meal.toFood()
    FoodLine(
        name, pictureOf(name), if (food == null) "No ingredients yet" else "One serving, ${servings(meal.entity.servings)}", kcal = meal.perServing.kcal.takeIf { food != null },
        onClick = onOpen, clickLabel = "Open", end = food?.let { { LogButton("Log $name") { onLog(it) } } },
    )
}

internal fun servings(count: Double) = if (count == 1.0) "makes 1" else "makes ${Amounts.format(count)}"
