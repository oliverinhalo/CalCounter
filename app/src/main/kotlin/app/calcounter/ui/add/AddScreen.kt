package app.calcounter.ui.add

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.calcounter.R
import app.calcounter.data.Suggestions
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.domain.Food
import app.calcounter.ui.Target
import app.calcounter.ui.amountText
import app.calcounter.ui.components.ActionRow
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.SectionTitle
import app.calcounter.ui.components.StateTag
import app.calcounter.ui.energy
import app.calcounter.ui.food.FoodRow
import app.calcounter.ui.label
import app.calcounter.ui.shortName
import app.calcounter.ui.stateTag
import app.calcounter.ui.theme.Figures
import java.time.LocalDate
import kotlinx.coroutines.delay

data class AddNavigation(
    val back: () -> Unit,
    val portion: (Target, String) -> Unit,
    val scan: (Target) -> Unit,
    val photo: (Target) -> Unit,
    val newFood: (Target, String) -> Unit,
)

@Composable
fun AddScreen(viewModel: AddViewModel, focusSearch: Boolean, navigation: AddNavigation) {
    val target by viewModel.target.collectAsStateWithLifecycle()
    val meals by viewModel.meals.collectAsStateWithLifecycle()
    val search = viewModel.search
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val mealKcal by viewModel.mealKcal.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    // Offline results come first; the network is only used by itself when they're nearly empty.
    LaunchedEffect(search.answered) {
        if (search.answered.length < 3 || search.answered != search.query || search.results.size >= 3) return@LaunchedEffect
        // Open Food Facts allows ten searches a minute, so wait until the typing stops.
        delay(ONLINE_PAUSE_MS)
        viewModel.searchOnline()
    }
    AddContent(
        target, meals, search, shelves, suggestions, mealKcal, focusSearch, navigation,
        AddActions(
            query = viewModel::onQuery, setMeal = viewModel::setMeal, online = viewModel::searchOnline, logAgain = viewModel::logAgain,
            lastUse = viewModel::lastUse, open = { food -> viewModel.open(food, navigation.portion) },
        ),
    )
}

private const val ONLINE_PAUSE_MS = 700L

data class AddActions(
    val query: (String) -> Unit = {},
    val setMeal: (MealSlotEntity) -> Unit = {},
    val online: () -> Unit = {},
    val logAgain: (DiaryEntryEntity) -> Unit = {},
    val lastUse: (Food) -> DiaryEntryEntity? = { null },
    val open: (Food) -> Unit = {},
)

@Composable
fun AddContent(
    target: Target, meals: List<MealSlotEntity>, search: SearchState, shelves: ShelfState, suggestions: Suggestions?, mealKcal: Double,
    focusSearch: Boolean, navigation: AddNavigation, actions: AddActions,
) {
    var shelf by rememberSaveable { mutableStateOf(Shelf.Usual) }
    val list = rememberLazyListState()
    LaunchedEffect(search.answered) { list.scrollToItem(0) }
    Column(Modifier.fillMaxSize().imePadding()) {
        Header(target, meals, mealKcal, navigation.back, actions.setMeal)
        SearchField(search.query, actions.query, focusSearch)
        LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(bottom = 24.dp)) {
            if (search.isBlank) {
                item { Shortcuts(target, navigation) }
                if (suggestions != null) goesWith(suggestions, actions, navigation, target)
                item { ShelfChips(shelf) { shelf = it } }
                if (shelves.ready) shelf(shelf, shelves, actions, navigation, target)
            } else {
                results(search, actions) { navigation.newFood(target, search.query) }
            }
        }
    }
}

@Composable
private fun Header(target: Target, meals: List<MealSlotEntity>, mealKcal: Double, onBack: () -> Unit, onMeal: (MealSlotEntity) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(R.drawable.ic_arrow_back, "Back", onBack)
        if (target.isDiary) {
            Box(Modifier.weight(1f)) {
                Row(
                    Modifier.clickable(onClickLabel = "Change meal", role = Role.Button) { menu = true }.heightIn(min = 48.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(meals.find { it.id == target.mealId }?.name.orEmpty(), style = MaterialTheme.typography.titleLarge)
                    AppIcon(R.drawable.ic_expand_more, null)
                    if (target.day != LocalDate.now()) {
                        Text(target.day.label(), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                DropdownMenu(menu, { menu = false }) {
                    meals.forEach { meal -> DropdownMenuItem({ Text(meal.name) }, { menu = false; onMeal(meal) }) }
                }
            }
            if (mealKcal > 0) {
                Text(energy(mealKcal), style = Figures.Tiny, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onBack) { Text("Done") }
            }
        } else {
            Text("Add ingredients", Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.titleLarge)
            TextButton(onBack) { Text("Done") }
        }
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, focus: Boolean) {
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (focus && !focused) {
            focused = true
            requester.requestFocus()
        }
    }
    OutlinedTextField(
        query, onQuery,
        Modifier.fillMaxWidth().padding(horizontal = 14.dp).focusRequester(requester),
        placeholder = { Text("Food, brand or meal") },
        leadingIcon = { AppIcon(R.drawable.ic_search, null, tint = MaterialTheme.colorScheme.primary) },
        trailingIcon = { if (query.isNotEmpty()) IconAction(R.drawable.ic_close, "Clear", { onQuery(""); requester.requestFocus() }) },
        singleLine = true, shape = MaterialTheme.shapes.large,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = MaterialTheme.colorScheme.outline, focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedContainerColor = Color.Transparent,
        ),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
    )
}

@Composable
private fun Shortcuts(target: Target, navigation: AddNavigation) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SecondaryButton("Scan", { navigation.scan(target) }, icon = R.drawable.ic_barcode_scanner)
        if (target.isDiary) SecondaryButton("Photo", { navigation.photo(target) }, icon = R.drawable.ic_photo_camera)
        SecondaryButton("New food", { navigation.newFood(target, "") }, icon = R.drawable.ic_edit)
    }
}

@Composable
private fun ShelfChips(selected: Shelf, onSelect: (Shelf) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Shelf.entries.forEach { shelf ->
            FilterChip(shelf == selected, { onSelect(shelf) }, { Text(shelf.label) }, shape = MaterialTheme.shapes.small)
        }
    }
}

/** The likeliest next foods, one tap away. */
private fun LazyListScope.goesWith(suggestions: Suggestions, actions: AddActions, navigation: AddNavigation, target: Target) {
    item(key = "goes-with") {
        SectionTitle("Goes with ${suggestions.after.name.shortName()}")
    }
    items(suggestions.foods, key = { "with-${it.entry.foodKey}" }) { food ->
        UsualRow(food.entry, { navigation.portion(target, food.entry.foodKey) }, { actions.logAgain(food.entry) }, Modifier.animateItem())
    }
    item(key = "goes-with-end") { HorizontalDivider(Modifier.padding(horizontal = Gutter, vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant) }
}

private fun LazyListScope.shelf(shelf: Shelf, state: ShelfState, actions: AddActions, navigation: AddNavigation, target: Target) {
    when (shelf) {
        Shelf.Usual -> if (state.usual.isEmpty()) {
            item { EmptyState("Nothing here yet", "Foods you log appear here with the same amount, ready to add again in one tap.") }
        } else {
            items(state.usual, key = { it.id }) { entry -> UsualRow(entry, { navigation.portion(target, entry.foodKey) }, { actions.logAgain(entry) }) }
        }
        Shelf.Favourites -> if (state.favourites.isEmpty()) {
            item { EmptyState("No favourites yet", "Tap the star on any food to keep it here.") }
        } else {
            items(state.favourites, key = { it.key }) { food -> FoodRow(food, { actions.open(food) }) }
        }
        Shelf.Mine -> if (state.mine.isEmpty()) {
            item { EmptyState("No meals or foods of your own yet", "Save a meal from the diary, or add a food from its label or a link.") }
        } else {
            // A meal can't contain itself, so saved meals are left out while one is being put together.
            items(state.mine.filter { target.isDiary || !it.key.startsWith("meal:") }, key = { it.key }) { food -> FoodRow(food, { actions.open(food) }) }
        }
    }
}

/** A food logged before: tapping the row changes the amount, the plus logs the same again. */
@Composable
private fun UsualRow(entry: DiaryEntryEntity, onOpen: () -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickable(onClickLabel = "Change amount", role = Role.Button, onClick = onOpen).heightIn(min = 60.dp)
            .padding(start = Gutter, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(entry.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    "${entry.amountText()}, ${energy(entry.nutrients.kcal)}", Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                entry.stateTag()?.let { StateTag(it, entry.stateKind) }
            }
        }
        LogAgain(entry, onAdd)
    }
}

@Composable
private fun LogAgain(entry: DiaryEntryEntity, onAdd: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    IconAction(R.drawable.ic_add, "Add ${entry.name}, ${entry.amountText()}", {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        onAdd()
    })
}

private fun LazyListScope.results(search: SearchState, actions: AddActions, onNewFood: () -> Unit) {
    if (search.corrected != null) {
        item(key = "corrected") {
            Text("Showing results for “${search.corrected}”", Modifier.padding(horizontal = Gutter, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    items(search.results, key = { it.key }, contentType = { "food" }) { food ->
        FoodRow(food, { actions.open(food) }) {
            actions.lastUse(food)?.let { LogAgain(it) { actions.logAgain(it) } }
        }
    }
    if (search.online.isNotEmpty()) {
        item(key = "online-title") { Text("Online", Modifier.padding(horizontal = Gutter, vertical = 10.dp), style = MaterialTheme.typography.titleSmall) }
        items(search.online, key = { "online-${it.key}" }, contentType = { "food" }) { food -> FoodRow(food, { actions.open(food) }) }
    }
    item(key = "more") {
        when (search.onlineStatus) {
            OnlineStatus.Idle -> ActionRow("Search online too", actions.online, icon = R.drawable.ic_search)
            OnlineStatus.Searching -> Row(Modifier.padding(horizontal = Gutter, vertical = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                Text("Searching online")
            }
            OnlineStatus.Failed -> ActionRow("Online search didn't work", actions.online, body = "Check your connection, then tap to try again.", icon = R.drawable.ic_cloud_off)
            OnlineStatus.Done -> if (search.online.isEmpty()) {
                Text("Nothing more found online.", Modifier.padding(horizontal = Gutter, vertical = 14.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    item(key = "new") { ActionRow("Create “${search.query.trim()}”", onNewFood, body = "Type in the values from its label", icon = R.drawable.ic_edit) }
}
