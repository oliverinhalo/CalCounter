package app.calcounter.ui.meals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import app.calcounter.ui.components.ActionRow
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.SectionTitle
import app.calcounter.ui.energy
import app.calcounter.ui.food.FoodRow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryState(val meals: List<SavedMeal>, val foods: List<Food>)

class LibraryViewModel(private val app: AppContainer) : ViewModel() {
    val state: StateFlow<LibraryState?> = combine(app.savedMeals.observe(), app.foods.observeOwn(), ::LibraryState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun newMeal(then: (Long) -> Unit) {
        viewModelScope.launch { then(app.savedMeals.save(SavedMealEntity(name = "", servings = 1.0, cookedGrams = null, updatedAt = 0), emptyList())) }
    }
}

data class LibraryNavigation(val meal: (Long) -> Unit, val log: (String) -> Unit, val food: (String) -> Unit, val newFood: () -> Unit)

@Composable
fun LibraryScreen(viewModel: LibraryViewModel, navigation: LibraryNavigation) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state?.let { LibraryContent(it, navigation) { viewModel.newMeal(navigation.meal) } }
}

@Composable
fun LibraryContent(state: LibraryState, navigation: LibraryNavigation, onNewMeal: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text("Meals and foods", Modifier.padding(horizontal = Gutter, vertical = 14.dp), style = MaterialTheme.typography.titleLarge)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (state.meals.isEmpty() && state.foods.isEmpty()) {
                item {
                    EmptyState(
                        "Keep what you eat often",
                        "Build a meal once and log it in two taps. Weigh the pot after cooking and any portion you serve from it will be right.",
                    )
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = Gutter), Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("New meal", onNewMeal, Modifier.weight(1f), icon = R.drawable.ic_skillet)
                    SecondaryButton("New food", navigation.newFood, Modifier.weight(1f), icon = R.drawable.ic_edit)
                }
            }
            if (state.meals.isNotEmpty()) item { SectionTitle("Saved meals", Modifier.padding(top = 12.dp)) }
            items(state.meals, key = { "meal-${it.entity.id}" }) { meal ->
                Row {
                    ActionRow(
                        meal.entity.name.ifBlank { "Unnamed meal" }, { navigation.meal(meal.entity.id) }, Modifier.weight(1f),
                        body = if (meal.items.isEmpty()) "No ingredients yet" else "${energy(meal.perServing.kcal)} a serving, ${servings(meal.entity.servings)}",
                    )
                    if (meal.items.isNotEmpty()) IconAction(R.drawable.ic_add, "Log ${meal.entity.name}", { navigation.log(meal.key) }, Modifier.padding(end = 8.dp, top = 4.dp))
                }
            }
            if (state.foods.isNotEmpty()) item { SectionTitle("Your foods", Modifier.padding(top = 12.dp)) }
            items(state.foods, key = { it.key }) { food ->
                FoodRow(food, { navigation.food(food.key) }) { IconAction(R.drawable.ic_add, "Log ${food.name}", { navigation.log(food.key) }) }
            }
        }
    }
}

internal fun servings(count: Double) = if (count == 1.0) "makes 1" else "makes ${Amounts.format(count)}"
