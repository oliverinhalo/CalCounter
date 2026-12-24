package app.calcounter.ui.diary

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.calcounter.R
import app.calcounter.data.GoalOffer
import app.calcounter.data.MealOffer
import app.calcounter.data.Suggestions
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.isQuick
import app.calcounter.data.knownGrams
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.data.settings.ViewStyle
import app.calcounter.domain.Amounts
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Provenance
import app.calcounter.ui.amountText
import app.calcounter.ui.body.BodyActions
import app.calcounter.ui.body.TrackerCard
import app.calcounter.ui.components.AppDialog
import app.calcounter.ui.components.AppField
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.BottomSheet
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.DayBar
import app.calcounter.ui.components.FoodLine
import app.calcounter.ui.components.FoodPlate
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.LogButton
import app.calcounter.ui.components.MacroColumns
import app.calcounter.ui.components.MacroText
import app.calcounter.ui.components.Menu
import app.calcounter.ui.components.MenuItem
import app.calcounter.ui.components.PageGutter
import app.calcounter.ui.components.Panel
import app.calcounter.ui.components.RollingFigure
import app.calcounter.ui.components.RowLine
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.components.extra
import app.calcounter.ui.components.isRoomTight
import app.calcounter.ui.components.pictureOf
import app.calcounter.ui.components.pressScale
import app.calcounter.ui.components.softShadow
import app.calcounter.ui.components.tags
import app.calcounter.ui.components.usualPlateSize
import app.calcounter.ui.cookingText
import app.calcounter.ui.energy
import app.calcounter.ui.foodNames
import app.calcounter.ui.label
import app.calcounter.ui.labelInSentence
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.number
import app.calcounter.ui.offerTitle
import app.calcounter.ui.shortName
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import app.calcounter.ui.theme.LocalLook
import app.calcounter.ui.value
import app.calcounter.ui.weightText
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

data class DiaryNavigation(
    val add: (date: LocalDate, mealId: Long?, search: Boolean) -> Unit,
    val scan: (LocalDate) -> Unit,
    val photo: (LocalDate) -> Unit,
    val edit: (DiaryEntryEntity) -> Unit,
    val speak: (LocalDate) -> Unit = {},
    val goals: () -> Unit = {},
)

@Composable
fun DiaryScreen(viewModel: DiaryViewModel, navigation: DiaryNavigation) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val offers by viewModel.offersForEmptyMeals.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    Box(Modifier.fillMaxSize()) {
        state?.let { DiaryContent(it, viewModel.actions(), navigation, suggestions, offers) }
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
    val take: (MealOffer) -> Unit = {},
    val changeCalories: (DiaryEntryEntity, String, Nutrients) -> Unit = { _, _, _ -> },
    val setView: (ViewStyle) -> Unit = {},
    val deleteAll: (List<DiaryEntryEntity>) -> Unit = {},
    val place: (List<DiaryEntryEntity>, Place) -> Unit = { _, _ -> },
    val scale: (List<DiaryEntryEntity>, Double) -> Unit = { _, _ -> },
    val answer: (GoalOffer, GoalOffer.Option?) -> Unit = { _, _ -> },
    val body: BodyActions = BodyActions(),
)

private fun DiaryViewModel.actions() =
    DiaryActions(::show, ::delete, ::repeatToday, ::move, ::copyFrom, ::saveAsMeal, ::toggleRemaining, ::add, ::take, ::changeCalories, ::setView, ::deleteAll, ::place, ::scale, ::answer, body.actions())

/** @param initiallyChosen for pictures of the screen. */
@Composable
fun DiaryContent(
    state: DiaryState, actions: DiaryActions, navigation: DiaryNavigation, suggestions: Suggestions? = null, offers: Map<Long, MealOffer> = emptyMap(), initiallyChosen: List<Long>? = null,
) {
    val list = rememberLazyListState()
    val minimal = LocalLook.current.isMinimal
    val bigFigureEnds = with(LocalDensity.current) { (if (minimal) 64.dp else 130.dp).roundToPx() }
    val tellsInBar by remember(bigFigureEnds) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > bigFigureEnds } }
    var changing by remember { mutableStateOf<DiaryEntryEntity?>(null) }
    val open = { entry: DiaryEntryEntity -> if (entry.isQuick) changing = entry else navigation.edit(entry) }
    var chosen by rememberSaveable(state.date) { mutableStateOf(initiallyChosen) }
    val isFuture = state.date > state.today
    val selection = chosen?.let { ids -> Selection(state.meals.flatMap { it.entries }.filter { it.id in ids }) { chosen = it } }
    BackHandler(enabled = selection != null) { chosen = null }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (selection == null) DateBar(state, actions, tellsInBar) { chosen = emptyList() } else SelectionBar(selection)
        Box(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 100.dp), verticalArrangement = Arrangement.spacedBy(if (minimal) 4.dp else 12.dp)) {
                item(key = "summary") { Summary(state, actions) }
                if (state.goalOffer != null && state.date == state.today && selection == null) {
                    item(key = "goal") { GoalCard(state.goalOffer, state.settings, { actions.answer(state.goalOffer, it) }, navigation.goals) }
                }
                items(state.meals, key = { it.slot.id }, contentType = { "meal" }) { meal ->
                    val next = suggestions?.takeIf { it.date == state.date && it.mealId == meal.slot.id && !minimal && selection == null }
                    val offer = offers[meal.slot.id].takeIf { meal.entries.isEmpty() && !minimal && selection == null }
                    MealCard(meal, state, actions, open, next, offer, selection, { chosen = listOf(it.id) }) { navigation.add(state.date, meal.slot.id, false) }
                }
                if (selection == null && !isFuture && state.settings.trackers.isNotEmpty()) {
                    item(key = "body") { TrackerCard(state.date, state.today, state.body, state.settings, actions.body) }
                }
            }
            if (selection != null) SelectionActions(selection, state, actions, Modifier.align(Alignment.BottomCenter))
            else AddBar(
                Modifier.align(Alignment.BottomCenter), onSearch = { navigation.add(state.date, null, true) }, onSpeak = { navigation.speak(state.date) },
                onScan = { navigation.scan(state.date) }, onPhoto = { navigation.photo(state.date) },
            )
        }
    }
    changing?.let { entry ->
        QuickCaloriesSheet({ changing = null }, entry.name, entry.nutrients.toDomain(), "Save calories", onDelete = { changing = null; actions.delete(entry) }) { name, nutrients ->
            changing = null
            actions.changeCalories(entry, name, nutrients)
        }
    }
}

@Composable
private fun DateBar(state: DiaryState, actions: DiaryActions, tellsEnergy: Boolean, onSelect: () -> Unit) {
    val look = LocalLook.current
    var picking by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    Panel {
        Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            // The full view has the days in a strip instead.
            if (look.isMinimal) IconAction(R.drawable.ic_chevron_left, "Previous day", { actions.show(state.date.minusDays(1)) })
            Row(
                Modifier.padding(start = if (look.isMinimal) 0.dp else PageGutter - 10.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Choose a date", role = Role.Button) { picking = true }
                    .heightIn(min = 48.dp).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(state.date.label(state.today), style = MaterialTheme.typography.titleLarge)
                if (!look.isMinimal) AppIcon(R.drawable.ic_expand_more, null)
            }
            if (look.isMinimal) IconAction(R.drawable.ic_chevron_right, "Next day", { actions.show(state.date.plusDays(1)) })
            Box(Modifier.weight(1f), Alignment.CenterEnd) {
                // Named in full, because the row's own version slides sideways.
                androidx.compose.animation.AnimatedVisibility(tellsEnergy, enter = fadeIn(), exit = fadeOut()) {
                    val (figure, caption) = state.headline(LocalEnergyUnit.current)
                    Text("$figure $caption", style = Figures.Tiny, color = look.onPanel, maxLines = 1)
                }
            }
            if (state.date != state.today) TextAction("Today", { actions.show(state.today) }, colour = look.onPanel)
            Box {
                IconAction(R.drawable.ic_more_vert, "More", { menu = true })
                Menu(menu, { menu = false }) {
                    val before = state.date.minusDays(1)
                    MenuItem("Copy all of ${before.label(state.today).lowercaseFirst()}", { menu = false; actions.copyFrom(before, null) }, R.drawable.ic_content_copy)
                    if (!state.isEmpty) MenuItem("Select foods", { menu = false; onSelect() }, R.drawable.ic_check)
                    MenuItem(
                        if (look.isMinimal) "Show pictures" else "Show just numbers",
                        { menu = false; actions.setView(if (look.isMinimal) ViewStyle.Full else ViewStyle.Minimal) }, R.drawable.ic_visibility,
                    )
                }
            }
        }
    }
    if (picking) DayPicker(state.date, "Show day", { picking = false }) { picking = false; actions.show(it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPicker(date: LocalDate, confirm: String, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val picker = rememberDatePickerState(initialSelectedDateMillis = date.toEpochDay() * DAY_MS)
    val colours = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
    DatePickerDialog(
        onDismissRequest = onDismiss, shape = MaterialTheme.shapes.extraLarge, tonalElevation = 0.dp, colors = colours,
        confirmButton = { TextAction(confirm, { picker.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(it / DAY_MS)) } }) },
        dismissButton = { TextAction("Cancel", onDismiss, colour = MaterialTheme.colorScheme.onSurfaceVariant) },
    ) { DatePicker(picker, colors = colours) }
}

private const val DAY_MS = 86_400_000L

private fun DiaryState.headline(unit: EnergyUnit): Pair<String, String> {
    val left = goalKcal - total.kcal
    return when {
        !settings.showRemaining -> unit.number(total.kcal) to "${unit.label} eaten"
        left < 0 -> unit.number(-left) to "${unit.label} over"
        else -> unit.number(left) to "${unit.label} left"
    }
}

@Composable
private fun Summary(state: DiaryState, actions: DiaryActions) {
    val look = LocalLook.current
    val unit = LocalEnergyUnit.current
    val goal = state.goalKcal
    val (figure, caption) = state.headline(unit)
    val isOver = state.settings.showRemaining && state.total.kcal > goal
    Panel(endsInLip = true) {
        Column(Modifier.padding(horizontal = PageGutter).padding(bottom = if (look.isMinimal) 10.dp else 16.dp), Arrangement.spacedBy(if (look.isMinimal) 6.dp else 16.dp)) {
            if (!look.isMinimal) DayStrip(state, actions.show)
            FlowRow(
                Modifier.fillMaxWidth()
                    .clickable(interactionSource = null, indication = null, onClickLabel = if (state.settings.showRemaining) "Show eaten" else "Show left", onClick = actions.toggleRemaining)
                    .semantics(mergeDescendants = true) {},
                Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.Bottom,
            ) {
                RollingFigure(figure, Figures.Hero, colour = if (isOver) look.panelOver else look.onPanel)
                Column(Modifier.padding(bottom = 11.dp)) {
                    Text(caption, style = MaterialTheme.typography.titleMedium)
                    val exercise = goal - state.goals.kcal
                    Text("of ${unit.number(goal)}" + if (exercise > 0) "\n${unit.number(exercise)} from exercise" else "", style = MaterialTheme.typography.bodyMedium, color = look.onPanelMuted)
                }
            }
            if (!look.isMinimal) {
                DayBar(
                    parts = state.meals.map { unit.value(it.total.kcal) }, goal = unit.value(goal),
                    description = "${unit.number(state.total.kcal)} of ${unit.number(goal)} ${unit.label} eaten",
                )
            }
            NutrientTotals(state)
        }
    }
}

/** The numbers open to show the foods behind them. */
@Composable
private fun NutrientTotals(state: DiaryState) {
    val look = LocalLook.current
    var opened by remember { mutableStateOf<DayNutrient?>(null) }
    fun opens(which: DayNutrient) = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Show the foods", role = Role.Button) { opened = which }
    if (look.isMinimal) MacroText(state.total, state.goals, opens(DayNutrient.Protein).padding(vertical = 4.dp))
    else MacroColumns(state.total, state.goals, onPanel = true) { opens(DayNutrient.entries[it]) }
    val extras = state.settings.extraNutrients.sorted()
    if (extras.isNotEmpty() && !state.isEmpty) {
        Text(
            extras.joinToString("   ") { which -> "${which.label} ${state.total.extra(which)?.let { Amounts.nutrient(it) + " g" } ?: "not stated"}" },
            opens(DayNutrient.entries.first { it.label == extras.first().label }), look.onPanelMuted, style = MaterialTheme.typography.bodyMedium,
        )
    }
    opened?.let { which ->
        BottomSheet({ opened = null }) {
            DayNutrients(if (state.date == state.today) "Nutrients" else "Nutrients, ${state.date.labelInSentence(state.today)}", state.meals.flatMap { it.entries }, state.goals, which)
        }
    }
}

/** A swipe goes to the seven days before or after. */
@Composable
private fun DayStrip(state: DiaryState, onShow: (LocalDate) -> Unit) {
    val look = LocalLook.current
    var dragged by remember { mutableFloatStateOf(0f) }
    val enough = with(LocalDensity.current) { 56.dp.toPx() }
    val swipe = Modifier.draggable(
        rememberDraggableState { dragged += it }, Orientation.Horizontal, onDragStarted = { dragged = 0f },
        onDragStopped = { if (abs(dragged) > enough) onShow(state.date.plusDays(if (dragged < 0) DAYS_IN_STRIP else -DAYS_IN_STRIP)) },
    )
    Row(Modifier.fillMaxWidth().then(swipe).selectableGroup(), Arrangement.SpaceBetween) {
        firstDayInStrip(state.date, state.today).let { first -> (0 until DAYS_IN_STRIP).map(first::plusDays) }.forEach { day ->
            val chosen = day == state.date
            val week = state.week[day] ?: WeekDay()
            val share by animateFloatAsState((week.eatenKcal / state.settings.goalKcalOn(day, week.exerciseKcal).coerceAtLeast(1.0)).toFloat(), spring(stiffness = 220f), label = "day")
            val description = "${day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.UK)} ${day.dayOfMonth}, ${energy(week.eatenKcal)}"
            Column(
                Modifier.weight(1f, fill = false).clip(RoundedCornerShape(14.dp)).selectable(chosen, role = Role.Tab) { onShow(day) }.clearAndSetSemantics { contentDescription = description; this.selected = chosen }
                    .padding(horizontal = 3.dp, vertical = 2.dp),
                Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally,
            ) {
                Text(day.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.UK), style = MaterialTheme.typography.labelSmall, color = look.onPanelMuted)
                Box(
                    Modifier.widthIn(max = 38.dp).fillMaxWidth().aspectRatio(1f).drawBehind {
                        val line = 3.5.dp.toPx()
                        val stroke = Stroke(line, cap = StrokeCap.Round)
                        val inset = Offset(line / 2, line / 2)
                        val ring = Size(size.width - line, size.height - line)
                        if (chosen) drawCircle(look.panelFill, size.minDimension / 2 - line * 1.5f)
                        drawArc(look.panelTrack, 0f, 360f, false, inset, ring, style = stroke)
                        if (share > 0.01f) drawArc(if (share > 1.1f) look.panelOver else look.panelFill, -90f, 360f * share.coerceAtMost(1f), false, inset, ring, style = stroke)
                    },
                    Alignment.Center,
                ) {
                    val ink = if (chosen) look.panel else if (day > state.today) look.onPanelMuted else look.onPanel
                    Text("${day.dayOfMonth}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = ink)
                }
            }
        }
    }
}

@Composable
private fun MealCard(
    meal: DiaryMeal, state: DiaryState, actions: DiaryActions, onOpen: (DiaryEntryEntity) -> Unit, suggestions: Suggestions?, offer: MealOffer?,
    selection: Selection?, onSelect: (DiaryEntryEntity) -> Unit, onAdd: () -> Unit,
) {
    Card {
        // Inside the card, because animating the size also clips, and that would cut off the shadow.
        Column(Modifier.animateContentSize(spring(stiffness = 500f))) {
            if (selection == null) MealHeader(meal, state, actions, onAdd) else SelectionHeader(meal, selection)
            meal.entries.forEachIndexed { index, entry ->
                key(entry.id) {
                    if (index > 0 && !LocalLook.current.isMinimal) RowLine(Modifier.padding(start = 52.dp))
                    EntryRow(entry, state, actions, selection, { onSelect(entry) }) { onOpen(entry) }
                }
            }
            if (offer != null) OfferRow(offer, meal.slot.name, state.today) { actions.take(offer) }
            if (suggestions != null) GoesWith(suggestions) { actions.add(it, meal.slot.id) }
            if (!LocalLook.current.isMinimal && (meal.entries.isNotEmpty() || offer != null)) Box(Modifier.size(6.dp))
        }
    }
}

@Composable
private fun MealHeader(meal: DiaryMeal, state: DiaryState, actions: DiaryActions, onAdd: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val minimal = LocalLook.current.isMinimal
    Row(Modifier.fillMaxWidth().padding(start = Gutter - 6.dp, end = 4.dp, top = if (minimal) 6.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Open", role = Role.Button) { menu = true }
                    .semantics { heading(); contentDescription = "${meal.slot.name} options" }.heightIn(min = 48.dp).padding(start = 6.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(meal.slot.name, Modifier.weight(1f, fill = false), style = if (minimal) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium, color = if (minimal) muted else MaterialTheme.colorScheme.onSurface)
                AppIcon(R.drawable.ic_expand_more, null, Modifier.size(20.dp), tint = muted)
            }
            Menu(menu, { menu = false }) {
                val before = state.date.minusDays(1)
                MenuItem("Copy from ${before.label(state.today).lowercaseFirst()}", { menu = false; actions.copyFrom(before, meal.slot.id) }, R.drawable.ic_content_copy)
                if (meal.entries.isNotEmpty()) MenuItem("Save as a meal", { menu = false; naming = true }, R.drawable.ic_bookmark_add)
            }
        }
        if (meal.entries.isNotEmpty()) Text(energy(meal.total.kcal), Modifier.padding(end = 4.dp), style = Figures.Tiny, color = muted)
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) { IconAction(R.drawable.ic_add, "Add to ${meal.slot.name}", onAdd) }
    }
    if (naming) {
        NameDialog(
            title = "Save as a meal", initial = "", confirm = "Save", onDismiss = { naming = false },
            onConfirm = { naming = false; actions.saveAsMeal(it, meal.entries) },
        )
    }
}

@Composable
fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AppDialog(title, confirm, { onConfirm(name.trim()) }, onDismiss, enabled = name.isNotBlank()) { AppField(name, { name = it }, "Name", Modifier.fillMaxWidth()) }
}

@Composable
private fun EntryRow(entry: DiaryEntryEntity, state: DiaryState, actions: DiaryActions, selection: Selection?, onSelect: () -> Unit, onOpen: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    SwipeToDismissBox(
        rememberSwipeToDismissBoxState(), enableDismissFromStartToEnd = false, gesturesEnabled = selection == null,
        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) actions.delete(entry) },
        backgroundContent = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = Gutter), Alignment.CenterEnd) {
                AppIcon(R.drawable.ic_delete, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) {
        Box(Modifier.background(MaterialTheme.colorScheme.surface)) {
            FoodLine(
                entry.name, pictureOf(entry.name), entry.amountText() + if (entry.provenance == Provenance.Estimated) ", estimate" else "",
                Modifier.semantics { customActions = listOf(CustomAccessibilityAction("Delete") { actions.delete(entry); true }) },
                tags = entry.tags(), kcal = entry.nutrients.kcal, note = entry.cookingText(),
                onClick = { if (selection == null) onOpen() else selection.toggle(entry) }, clickLabel = "Edit", chosen = selection?.let { entry in it.entries },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (selection == null) menu = true else selection.toggle(entry)
                },
            )
            Menu(menu, { menu = false }) {
                MenuItem("Select several", { menu = false; onSelect() }, R.drawable.ic_check)
                MenuItem("Log again today", { menu = false; actions.repeatToday(entry) }, R.drawable.ic_history)
                state.meals.filter { it.slot.id != entry.mealId }.forEach { other -> MenuItem("Move to ${other.slot.name}", { menu = false; actions.move(entry, other.slot) }) }
                MenuItem("Delete", { menu = false; actions.delete(entry) }, R.drawable.ic_delete)
            }
        }
    }
}

@Composable
fun OfferRow(offer: MealOffer, meal: String, today: LocalDate, onTake: () -> Unit) = offer.foodNames().let { MealRow(offer, offerTitle(offer, meal, today), it, it.lowercaseFirst(), onTake) }

@Composable
fun PastMealRow(offer: MealOffer, today: LocalDate, onTake: () -> Unit) = MealRow(offer, offer.foodNames(), offer.date.label(today), offer.date.labelInSentence(today), onTake)

@Composable
private fun MealRow(offer: MealOffer, title: String, detail: String, detailInSentence: String, onTake: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val add = @Composable { LogButton("Add ${title.lowercaseFirst()}, ${energy(offer.kcal)}", onTake) }
    if (LocalLook.current.isMinimal) {
        FoodLine(title, pictureOf(title), detailInSentence, kcal = offer.kcal, onClick = onTake, clickLabel = "Add") { add() }
        return
    }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        PlateStack(offer.entries.map { it.name })
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = if (isRoomTight()) 8 else 2, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = if (isRoomTight()) 5 else 2, overflow = TextOverflow.Ellipsis)
        }
        Text(LocalEnergyUnit.current.number(offer.kcal), Modifier.padding(start = 10.dp), style = Figures.Small, color = muted)
        add()
    }
}

@Composable
fun PlateStack(names: List<String>, modifier: Modifier = Modifier) {
    val shown = names.take(if (isRoomTight()) 1 else 3)
    val size = usualPlateSize()
    Box(modifier.size(size + 16.dp * (shown.size - 1).coerceAtLeast(0), size)) {
        shown.forEachIndexed { index, name -> FoodPlate(pictureOf(name), Modifier.offset(x = 16.dp * index).zIndex((shown.size - index).toFloat())) }
    }
}

@Composable
private fun GoesWith(suggestions: Suggestions, onAdd: (DiaryEntryEntity) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(6.dp)) {
        Text(
            "Goes with ${suggestions.goesWith.name.shortName()}", Modifier.padding(horizontal = Gutter),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp)) {
            suggestions.foods.forEach { (entry) ->
                val interaction = remember { MutableInteractionSource() }
                Row(
                    Modifier.pressScale(interaction).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(interaction, LocalIndication.current, role = Role.Button) {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            onAdd(entry)
                        }
                        .semantics { contentDescription = "Add ${entry.name}, ${entry.amountText()}" }.padding(start = 5.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                ) {
                    FoodPlate(pictureOf(entry.name), size = 38.dp)
                    Column {
                        Text(entry.name.substringBefore(','), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        Text(listOfNotNull(entry.knownGrams?.let { weightText(it, entry.isLiquid) }, energy(entry.nutrients.kcal)).joinToString(", "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddBar(modifier: Modifier, onSearch: () -> Unit, onSpeak: () -> Unit, onScan: () -> Unit, onPhoto: () -> Unit) = FloatingBar(modifier) {
    val colours = MaterialTheme.colorScheme
    Row(
        Modifier.weight(1f).clickable(role = Role.Button, onClick = onSearch).height(60.dp).padding(start = 18.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        AppIcon(R.drawable.ic_search, null, tint = colours.primary)
        Text("Add food", style = MaterialTheme.typography.bodyLarge, color = colours.onSurfaceVariant)
    }
    CompositionLocalProvider(LocalContentColor provides colours.primary) {
        IconAction(R.drawable.ic_mic, "Say it", onSpeak)
        IconAction(R.drawable.ic_barcode_scanner, "Scan a barcode or label", onScan)
        IconAction(R.drawable.ic_photo_camera, "Estimate from a photo", onPhoto, Modifier.padding(end = 6.dp))
    }
}

@Composable
internal fun FloatingBar(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    val colours = MaterialTheme.colorScheme
    val look = LocalLook.current
    val shape = RoundedCornerShape(24.dp)
    val surface = if (look.isDark && !look.isMinimal) colours.surfaceContainerHigh else colours.surface
    val fade = Brush.verticalGradient(0f to colours.background.copy(alpha = 0f), 0.55f to colours.background)
    Box(modifier.fillMaxWidth().background(fade).padding(horizontal = 12.dp).padding(top = 18.dp, bottom = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().softShadow(shape, if (look.isMinimal) 0f else 2f).clip(shape).background(surface)
                .border(if (look.isMinimal) 1.dp else 2.dp, if (look.isMinimal) colours.outlineVariant else colours.primary, shape),
            verticalAlignment = Alignment.CenterVertically, content = content,
        )
    }
}
