package app.calcounter.ui.meals

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import app.calcounter.ui.components.ActionRow
import app.calcounter.ui.components.BottomSheet
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.CardPiece
import app.calcounter.ui.components.FoodLine
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.LogButton
import app.calcounter.ui.components.Menu
import app.calcounter.ui.components.MenuItem
import app.calcounter.ui.components.RowLine
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SectionTitle
import app.calcounter.ui.components.pictureOf
import app.calcounter.ui.food.FoodRow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryState(val meals: List<SavedMeal>, val foods: List<Food>)

class LibraryViewModel(private val app: AppContainer) : ViewModel(app.screenScope()) {
    val state: StateFlow<LibraryState?> = combine(app.savedMeals.observe(), app.foods.observeOwn(), ::LibraryState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun log(food: Food) {
        app.scope.launch { TargetWriter(app).add(app.mealReader.portion(food, SaidFood(food.name), null), Target.today()) }
    }

    fun newMeal(then: (Long) -> Unit) {
        viewModelScope.launch { then(app.savedMeals.save(SavedMealEntity(name = "", servings = 1.0, cookedGrams = null, updatedAt = 0), emptyList())) }
    }
}

data class LibraryNavigation(
    val meal: (Long) -> Unit, val food: (String) -> Unit, val newFood: () -> Unit, val link: (SharedLink) -> Unit = {}, val recipe: (Recipe) -> Unit = {},
    val recipePhoto: () -> Unit = {},
)

@Composable
fun LibraryScreen(viewModel: LibraryViewModel, navigation: LibraryNavigation) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state?.let { LibraryContent(it, navigation, viewModel::log) { viewModel.newMeal(navigation.meal) } }
}

private class NewThing(val name: String, val explained: String, @param:DrawableRes val icon: Int, val start: () -> Unit)

/** The ways to start are only explained while there's nothing to show yet. After that, what was made comes first. */
@Composable
fun LibraryContent(state: LibraryState, navigation: LibraryNavigation, onLog: (Food) -> Unit, onNewMeal: () -> Unit) {
    var fromRecipe by rememberSaveable { mutableStateOf(false) }
    val new = listOf(
        NewThing("New meal", "Put its ingredients together once, then log a portion in one tap.", R.drawable.ic_skillet, onNewMeal),
        NewThing("Meal from a recipe", "Take a photo of it, or paste its link, and the rest is worked out.", R.drawable.ic_download) { fromRecipe = true },
        NewThing("New food", "For something the search doesn't know. Scan or copy its label.", R.drawable.ic_edit, navigation.newFood),
    )
    val isEmpty = state.meals.isEmpty() && state.foods.isEmpty()
    Screen("Meals and foods", actions = { if (!isEmpty) NewMenu(new) }) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = if (isEmpty) 12.dp else 4.dp, bottom = 24.dp)) {
            if (isEmpty) item {
                Card {
                    new.forEachIndexed { index, thing ->
                        if (index > 0) RowLine()
                        ActionRow(thing.name, thing.start, body = thing.explained, icon = thing.icon)
                    }
                }
            }
            if (state.meals.isNotEmpty()) item { SectionTitle("Saved meals") }
            itemsIndexed(state.meals, key = { _, meal -> meal.key }) { index, meal -> CardPiece(index, state.meals.size) { MealRow(meal, { navigation.meal(meal.entity.id) }, onLog) } }
            if (state.foods.isNotEmpty()) item { SectionTitle("Your foods") }
            itemsIndexed(state.foods, key = { _, food -> food.key }) { index, food ->
                CardPiece(index, state.foods.size) { FoodRow(food, { navigation.food(food.key) }) { LogButton("Log ${food.name}") { onLog(food) } } }
            }
        }
    }
    if (fromRecipe) BottomSheet({ fromRecipe = false }) {
        RecipeInput({ fromRecipe = false; navigation.recipePhoto() }, { fromRecipe = false; navigation.link(it) }, { fromRecipe = false; navigation.recipe(it) })
    }
}

@Composable
private fun NewMenu(new: List<NewThing>) = Box {
    var open by remember { mutableStateOf(false) }
    IconAction(R.drawable.ic_add, "New meal or food", { open = true })
    Menu(open, { open = false }) { new.forEach { MenuItem(it.name, { open = false; it.start() }, it.icon) } }
}

@Composable
private fun MealRow(meal: SavedMeal, onOpen: () -> Unit, onLog: (Food) -> Unit) {
    val name = meal.entity.name.ifBlank { "Unnamed meal" }
    val food = meal.toFood()
    FoodLine(
        name, pictureOf(name), if (food == null) "No ingredients yet" else oneServingOf(meal.entity.servings), kcal = meal.perServing.kcal.takeIf { food != null },
        onClick = onOpen, clickLabel = "Open", end = food?.let { { LogButton("Log $name") { onLog(it) } } },
    )
}

private fun oneServingOf(servings: Double) = if (servings == 1.0) "One serving" else "1 of ${Amounts.format(servings)} servings"
