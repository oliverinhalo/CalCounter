package app.calcounter.ui.diary

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.calcounter.R
import app.calcounter.data.Suggestions
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.domain.Amounts
import app.calcounter.domain.Provenance
import app.calcounter.ui.amountText
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.DayRuler
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.MacroGoals
import app.calcounter.ui.components.SectionTitle
import app.calcounter.ui.components.StateTag
import app.calcounter.ui.components.extra
import app.calcounter.ui.cookingText
import app.calcounter.ui.energy
import app.calcounter.ui.label
import app.calcounter.ui.number
import app.calcounter.ui.shortName
import app.calcounter.ui.stateTag
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import app.calcounter.ui.value
import java.time.LocalDate
import kotlin.math.abs

/** What the diary can ask the rest of the app to do. */
data class DiaryNavigation(
    val add: (date: LocalDate, mealId: Long?, search: Boolean) -> Unit,
    val scan: (LocalDate) -> Unit,
    val photo: (LocalDate) -> Unit,
    val edit: (DiaryEntryEntity) -> Unit,
)

@Composable
fun DiaryScreen(viewModel: DiaryViewModel, navigation: DiaryNavigation) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    Box(Modifier.fillMaxSize()) {
        state?.let { DiaryContent(it, viewModel.actions(), navigation, suggestions) }
    }
}

data class DiaryActions(
    val show: (LocalDate) -> Unit = {},
    val delete: (DiaryEntryEntity) -> Unit = {},
    val repeatToday: (DiaryEntryEntity) -> Unit = {},
    val move: (DiaryEntryEntity, MealSlotEntity) -> Unit = { _, _ -> },
    val copyFrom: (LocalDate, Long?) -> Unit = { _, _ -> },
    val saveAsMeal: (String, List<DiaryEntryEntity>) -> Unit = { _, _ -> },
    val toggleRemaining: () -> Unit = {},
    val add: (DiaryEntryEntity, Long) -> Unit = { _, _ -> },
)

private fun DiaryViewModel.actions() = DiaryActions(::show, ::delete, ::repeatToday, ::move, ::copyFrom, ::saveAsMeal, ::toggleRemaining, ::add)

@Composable
fun DiaryContent(state: DiaryState, actions: DiaryActions, navigation: DiaryNavigation, suggestions: Suggestions? = null) {
    Column(Modifier.fillMaxSize()) {
        DateBar(state, actions)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "summary") { Summary(state, actions.toggleRemaining) }
            state.meals.forEach { meal ->
                item(key = "meal-${meal.slot.id}", contentType = "meal") {
                    MealHeader(meal, state, actions) { navigation.add(state.date, meal.slot.id, false) }
                }
                items(meal.entries, key = { it.id }, contentType = { "entry" }) { entry ->
                    EntryRow(entry, state, actions, onClick = { navigation.edit(entry) }, modifier = Modifier.animateItem())
                }
                if (suggestions != null && suggestions.date == state.date && suggestions.mealId == meal.slot.id) {
                    item(key = "goes-with", contentType = "goes-with") { GoesWith(suggestions, { actions.add(it, meal.slot.id) }, Modifier.animateItem()) }
                }
            }
        }
        AddBar(
            onSearch = { navigation.add(state.date, null, true) },
            onScan = { navigation.scan(state.date) },
            onPhoto = { navigation.photo(state.date) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateBar(state: DiaryState, actions: DiaryActions) {
    var picking by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(R.drawable.ic_chevron_left, "Previous day", { actions.show(state.date.minusDays(1)) })
        Text(
            state.date.label(state.today),
            Modifier.clickable(onClickLabel = "Choose a date", role = Role.Button) { picking = true }
                .heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 4.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        IconAction(R.drawable.ic_chevron_right, "Next day", { actions.show(state.date.plusDays(1)) })
        Box(Modifier.weight(1f))
        if (state.date != state.today) TextButton({ actions.show(state.today) }) { Text("Today") }
        Box {
            IconAction(R.drawable.ic_more_vert, "More", { menu = true })
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text("Copy all of ${state.date.minusDays(1).label(state.today).replaceFirstChar { it.lowercase() }}") }, {
                    menu = false
                    actions.copyFrom(state.date.minusDays(1), null)
                }, leadingIcon = { AppIcon(R.drawable.ic_content_copy, null) })
            }
        }
    }
    if (picking) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = state.date.toEpochDay() * DAY_MS)
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton({
                    picking = false
                    picker.selectedDateMillis?.let { actions.show(LocalDate.ofEpochDay(it / DAY_MS)) }
                }) { Text("Show day") }
            },
            dismissButton = { TextButton({ picking = false }) { Text("Cancel") } },
        ) { DatePicker(picker) }
    }
}

private const val DAY_MS = 86_400_000L

@Composable
private fun Summary(state: DiaryState, onToggle: () -> Unit) {
    val unit = LocalEnergyUnit.current
    val eaten = state.total.kcal
    val goal = state.settings.goalKcal.toDouble()
    val left = goal - eaten
    val remaining = state.settings.showRemaining
    val figure = unit.number(if (remaining) abs(left) else eaten)
    val caption = when {
        !remaining -> "${unit.label} eaten of ${unit.number(goal)}"
        left < 0 -> "${unit.label} over"
        else -> "${unit.label} left"
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(interactionSource = null, indication = null, onClickLabel = if (remaining) "Show eaten" else "Show left", onClick = onToggle)
                .semantics(mergeDescendants = true) {},
        ) {
            AnimatedContent(figure, transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(80)) }, modifier = Modifier.alignByBaseline(), label = "energy") {
                Text(it, style = Figures.Display, color = if (remaining && left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            }
            Text(caption, Modifier.alignByBaseline().padding(start = 10.dp).weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DayRuler(
            parts = state.meals.map { unit.value(it.total.kcal) }, goal = unit.value(goal),
            description = "${unit.number(eaten)} of ${unit.number(goal)} ${unit.label} eaten",
        )
        MacroGoals(state.total, state.settings.goals)
        if (state.settings.extraNutrients.isNotEmpty() && !state.isEmpty) {
            Text(
                state.settings.extraNutrients.sorted().joinToString("   ") { which ->
                    "${which.label} ${state.total.extra(which)?.let { Amounts.nutrient(it) + " g" } ?: "not stated"}"
                },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MealHeader(meal: DiaryMeal, state: DiaryState, actions: DiaryActions, onAdd: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    val yesterday = state.date.minusDays(1)
    Column {
        HorizontalDivider(Modifier.padding(horizontal = Gutter), color = MaterialTheme.colorScheme.outlineVariant)
        SectionTitle(meal.slot.name, Modifier.padding(top = 4.dp)) {
            if (meal.entries.isNotEmpty()) {
                Text(energy(meal.total.kcal), style = Figures.Tiny, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconAction(R.drawable.ic_more_vert, "${meal.slot.name} options", { menu = true })
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Copy from ${yesterday.label(state.today).replaceFirstChar { it.lowercase() }}") }, {
                        menu = false
                        actions.copyFrom(yesterday, meal.slot.id)
                    }, leadingIcon = { AppIcon(R.drawable.ic_content_copy, null) })
                    if (meal.entries.isNotEmpty()) {
                        DropdownMenuItem({ Text("Save as a meal") }, {
                            menu = false
                            naming = true
                        }, leadingIcon = { AppIcon(R.drawable.ic_bookmark_add, null) })
                    }
                }
            }
            IconAction(R.drawable.ic_add, "Add to ${meal.slot.name}", onAdd)
        }
    }
    if (naming) {
        NameDialog(
            title = "Save as a meal", initial = "", confirm = "Save",
            onDismiss = { naming = false },
            onConfirm = { naming = false; actions.saveAsMeal(it, meal.entries) },
        )
    }
}

@Composable
fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true) },
        confirmButton = { TextButton({ onConfirm(name.trim()) }, enabled = name.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(entry: DiaryEntryEntity, state: DiaryState, actions: DiaryActions, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    val swipe = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        swipe, modifier = modifier, enableDismissFromStartToEnd = false,
        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) actions.delete(entry) },
        backgroundContent = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = Gutter), Alignment.CenterEnd) {
                AppIcon(R.drawable.ic_delete, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) {
        Box(Modifier.background(MaterialTheme.colorScheme.surface)) {
            Row(
                Modifier.fillMaxWidth()
                    .combinedClickable(
                        onClickLabel = "Edit", onLongClickLabel = "More options", onClick = onClick,
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            menu = true
                        },
                    )
                    .semantics { customActions = listOf(CustomAccessibilityAction("Delete") { actions.delete(entry); true }) }
                    .padding(horizontal = Gutter, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(entry.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(entry.amountText(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        entry.stateTag()?.let { StateTag(it, entry.stateKind) }
                        if (entry.provenance == Provenance.Estimated) {
                            Text("estimate", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    entry.cookingText()?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text(LocalEnergyUnit.current.number(entry.nutrients.kcal), Modifier.padding(start = 12.dp), style = Figures.Small, textAlign = TextAlign.End)
            }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text("Log again today") }, { menu = false; actions.repeatToday(entry) }, leadingIcon = { AppIcon(R.drawable.ic_history, null) })
                state.meals.filter { it.slot.id != entry.mealId }.forEach { other ->
                    DropdownMenuItem({ Text("Move to ${other.slot.name}") }, { menu = false; actions.move(entry, other.slot) })
                }
                DropdownMenuItem({ Text("Delete") }, { menu = false; actions.delete(entry) }, leadingIcon = { AppIcon(R.drawable.ic_delete, null) })
            }
        }
    }
}

/** The likeliest next foods. A tap adds one, with the usual message to undo it. */
@Composable
private fun GoesWith(suggestions: Suggestions, onAdd: (DiaryEntryEntity) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    Column(modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            "Goes with ${suggestions.after.name.shortName()}", Modifier.padding(horizontal = Gutter),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            suggestions.foods.forEach { (entry) ->
                AssistChip(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        onAdd(entry)
                    },
                    label = { Text("${entry.name}, ${Amounts.grams(entry.grams)} ${if (entry.isLiquid) "ml" else "g"}") },
                    modifier = Modifier.semantics { contentDescription = "Add ${entry.name}, ${entry.amountText()}" },
                    leadingIcon = { AppIcon(R.drawable.ic_add, null, Modifier.size(18.dp)) }, shape = MaterialTheme.shapes.small,
                )
            }
        }
    }
}

/** Search, scan and photo, always within reach of a thumb. */
@Composable
private fun AddBar(onSearch: () -> Unit, onScan: () -> Unit, onPhoto: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(top = 4.dp, bottom = 8.dp),
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
    ) {
        Row(Modifier.height(58.dp).padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clickable(role = Role.Button, onClick = onSearch).height(58.dp).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppIcon(R.drawable.ic_search, null, tint = MaterialTheme.colorScheme.primary)
                Text("Add food", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconAction(R.drawable.ic_barcode_scanner, "Scan a barcode or label", onScan)
            IconAction(R.drawable.ic_photo_camera, "Estimate from a photo", onPhoto)
        }
    }
}
