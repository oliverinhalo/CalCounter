package app.calcounter.ui.food

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.calcounter.R
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.domain.Amounts
import app.calcounter.domain.Food
import app.calcounter.domain.FoodPicture
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasurePrecision
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Provenance
import app.calcounter.domain.StateKind
import app.calcounter.ui.amountText
import app.calcounter.ui.components.AppDialog
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.ChipRow
import app.calcounter.ui.components.Choice
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.Expander
import app.calcounter.ui.components.ExtraNutrients
import app.calcounter.ui.components.FigureField
import app.calcounter.ui.components.FoldedRow
import app.calcounter.ui.components.FoodLine
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.LocalPlateFlight
import app.calcounter.ui.components.MacroLine
import app.calcounter.ui.components.Menu
import app.calcounter.ui.components.MenuItem
import app.calcounter.ui.components.Note
import app.calcounter.ui.components.PageGutter
import app.calcounter.ui.components.PanelScreen
import app.calcounter.ui.components.Plate
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.RulerDial
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.SumField
import app.calcounter.ui.components.SumKeys
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.components.TextCard
import app.calcounter.ui.components.TextInset
import app.calcounter.ui.components.TitleBar
import app.calcounter.ui.components.drawable
import app.calcounter.ui.components.isWindowLow
import app.calcounter.ui.components.landingPlace
import app.calcounter.ui.components.pictureOf
import app.calcounter.ui.components.resultOfSumOrNull
import app.calcounter.ui.components.tags
import app.calcounter.ui.doubtText
import app.calcounter.ui.energy
import app.calcounter.ui.energyText
import app.calcounter.ui.foodNames
import app.calcounter.ui.inShort
import app.calcounter.ui.label
import app.calcounter.ui.labelInSentence
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.sizeText
import app.calcounter.ui.sourceText
import app.calcounter.ui.text
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import app.calcounter.ui.theme.LocalLook
import app.calcounter.ui.title
import java.time.LocalDate

/** @property toDiary for when the foods that were just added are likely to be changed there. */
data class PortionNavigation(val back: () -> Unit, val saved: () -> Unit, val toDiary: (LocalDate) -> Unit, val editFood: (Food) -> Unit)

data class PortionActions(
    val setState: (FoodState) -> Unit = {},
    val convertToOtherState: () -> Unit = {},
    val countInGrams: () -> Unit = {},
    val setAmount: (String) -> Unit = {},
    val setMeasure: (Measure) -> Unit = {},
    val setMeal: (MealSlotEntity) -> Unit = {},
    val setFavourite: (Boolean) -> Unit = {},
    val calibrate: (Measure, Double?) -> Unit = { _, _ -> },
    val save: () -> Unit = {},
    val saveSeparately: () -> Unit = {},
    val delete: () -> Unit = {},
    val cooking: CookingActions = CookingActions(),
)

@Composable
fun PortionScreen(viewModel: PortionViewModel, navigation: PortionNavigation) {
    val favourite by viewModel.isFavourite.collectAsStateWithLifecycle()
    val flight = LocalPlateFlight.current
    LaunchedEffect(Unit) { flight?.fly() }
    when (val current = viewModel.state) {
        PortionScreenState.Loading -> Unit
        PortionScreenState.Missing -> Screen("Food", navigation.back) { EmptyState("This food is no longer here", "It may have been deleted. Search for it again to add it.") }
        is PortionScreenState.Ready -> PortionContent(
            current.value, favourite, navigation,
            PortionActions(
                viewModel::setState, viewModel::convertToOtherState, viewModel::countInGrams, viewModel::setAmount, viewModel::setMeasure, viewModel::setMeal,
                viewModel::setFavourite, viewModel::calibrate, { viewModel.save(navigation.saved) },
                {
                    val target = current.value.target
                    viewModel.saveSeparately(if (target.isDiary && !current.value.isChange) ({ navigation.toDiary(target.day) }) else navigation.saved)
                },
                { viewModel.delete(navigation.saved) },
                CookingActions(viewModel::setMethod, viewModel::setSplash, viewModel::setFat, viewModel::removeFat, viewModel::setAddition, viewModel::findSauces),
            ),
        )
    }
}

@Composable
fun PortionContent(state: PortionState, favourite: Boolean, navigation: PortionNavigation, actions: PortionActions) {
    var calibrating by remember { mutableStateOf<Measure?>(null) }
    val amount = remember { FocusRequester() }
    var hasOpened by rememberSaveable { mutableStateOf(false) }
    val isWindowLow = isWindowLow()
    LaunchedEffect(Unit) {
        // Whoever opens a food they had before has usually come to change how much it was. In a meal it may be just one of the foods.
        if (state.isChange && state.contents == null && !hasOpened && !isWindowLow) amount.requestFocus()
        hasOpened = true
    }
    PanelScreen({ FoodHeader(state, favourite, navigation, actions) }, Modifier.imePadding(), bottom = { SaveBar(state, actions) }, fillsUp = !isWindowLow) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            state.food.doubtText()?.let { doubt ->
                TextCard("Check your pack") {
                    Note("$doubt The figures for this one may have been typed in wrong.")
                    TextAction("Correct this food", { navigation.editFood(state.food) }, Modifier.offset(x = -TextInset))
                }
            }
            Card {
                Column(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(14.dp)) {
                    if (state.food.states.size > 1) StateSwitch(state.food.states, state.state, actions.setState)
                    Amount(state, actions, amount) { calibrating = state.measure }
                    Measures(state, actions.setMeasure)
                }
            }
            if (state.cooking != null) Card { CookingSection(state, actions.cooking) }
            state.foodsInPortion?.let { Card { Contents(it, state.isChange, actions.saveSeparately) } }
            Card { Nutrition(state) }
        }
    }
    calibrating?.let { measure ->
        CalibrationDialog(
            measure, state.food.isLiquid, isCalibrated = measure.id in state.calibrations,
            onDismiss = { calibrating = null },
            onSave = { grams -> calibrating = null; actions.calibrate(measure, grams) },
        )
    }
}

@Composable
private fun ColumnScope.FoodHeader(state: PortionState, favourite: Boolean, navigation: PortionNavigation, actions: PortionActions) {
    val food = state.food
    val look = LocalLook.current
    val isWindowLow = isWindowLow()
    TitleBar(if (isWindowLow) food.title() else "", navigation.back) {
        if (state.entryToChange != null) IconAction(R.drawable.ic_delete, "Remove from diary", actions.delete)
        if (!food.key.startsWith(SavedMealRepository.PREFIX)) IconAction(R.drawable.ic_edit, "Edit this food", { navigation.editFood(food) })
        IconAction(
            if (favourite) R.drawable.ic_star_fill else R.drawable.ic_star,
            if (favourite) "Remove from favourites" else "Add to favourites", { actions.setFavourite(!favourite) },
        )
    }
    if (!isWindowLow) PlateAndName(Modifier.weight(1f), { if (!look.isMinimal) PlateOfState(pictureOf(food, state.state), Modifier.landingPlace()) }) {
        Text(food.title(), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text(food.energyText(state.state), style = MaterialTheme.typography.bodyMedium, color = look.onPanelMuted)
    }
}

/** What lies on it changes with the weight that is meant: a raw steak browns when "Grilled" is tapped. */
@Composable
private fun PlateOfState(picture: FoodPicture, modifier: Modifier) = Plate(modifier) {
    Crossfade(picture, Modifier.fillMaxSize(0.7f), tween(350), label = "food") { Image(painterResource(it.drawable), null, Modifier.fillMaxSize()) }
}

private val PlateBesideName = 76.dp
private val LargestPlate = 220.dp
private val RoomForPlateAboveName = 120.dp

/** The plate is large above the name where there's room, and glides to its side when a keyboard takes that room. */
@Composable
private fun PlateAndName(modifier: Modifier, plate: @Composable () -> Unit, name: @Composable ColumnScope.() -> Unit) {
    var isAbove by remember { mutableStateOf<Boolean?>(null) }
    // Made anew once its place is known, so that a screen that opens shows the plate there at once.
    val rise by key(isAbove == null) { animateFloatAsState(if (isAbove == true) 1f else 0f, spring(stiffness = 500f), label = "plate") }
    Layout(contents = listOf(plate, { Column(verticalArrangement = Arrangement.spacedBy(4.dp), content = name) }), modifier.padding(horizontal = PageGutter)) { (plates, names), constraints ->
        val width = constraints.maxWidth
        val beside = PlateBesideName.roundToPx()
        val text = names.single().measure(Constraints(maxWidth = if (plates.isEmpty()) width else width - beside - 16.dp.roundToPx()))
        val rowHeight = if (plates.isEmpty()) text.height else maxOf(text.height, beside)
        val lowest = rowHeight + 14.dp.roundToPx()
        val height = if (constraints.hasBoundedHeight) maxOf(constraints.maxHeight, lowest) else lowest
        val room = height - lowest
        val hasRoomAbove = room >= RoomForPlateAboveName.roundToPx()
        val risen = if (isAbove == null && hasRoomAbove) 1f else rise
        if (constraints.hasBoundedHeight) isAbove = hasRoomAbove
        val above = minOf(room - 8.dp.roundToPx(), LargestPlate.roundToPx()).coerceAtLeast(beside)
        val size = lerp(beside, above, risen)
        val served = plates.singleOrNull()?.measure(Constraints.fixed(size, size))
        layout(width, height) {
            served?.place(lerp(width - size, (width - size) / 2, risen), lerp(room + (rowHeight - size) / 2, (room - size) / 2, risen))
            text.place(0, room + (rowHeight - text.height) / 2)
        }
    }
}

@Composable
private fun StateSwitch(states: List<FoodState>, selected: FoodState, onSelect: (FoodState) -> Unit) {
    val rawFirst = states.sortedBy { it.kind != StateKind.Uncooked }
    val isAboutMilk = states.first().kind == StateKind.WithMilk
    fun name(state: FoodState) = state.label ?: "As eaten"
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (isAboutMilk) "Which milk is in it?" else "How was it when you weighed it?", Modifier.padding(horizontal = Gutter), style = MaterialTheme.typography.titleSmall)
        if (states.size <= 3) {
            Choice(rawFirst.map(::name), rawFirst.indexOfFirst { it.label == selected.label }, Modifier.padding(horizontal = Gutter)) { onSelect(rawFirst[it]) }
        } else {
            ChipRow(rawFirst, rawFirst.find { it.label == selected.label }) { state -> ChoiceChip(name(state), state.label == selected.label, { onSelect(state) }) }
        }
    }
}

@Composable
private fun Amount(state: PortionState, actions: PortionActions, figure: FocusRequester, onSetWeight: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val weight = state.measure.isWeight
    val unit = if (state.food.isLiquid) "ml" else "g"
    val grams = state.portion?.knownGrams
    var typing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Row(Modifier.padding(horizontal = Gutter), Arrangement.spacedBy(8.dp)) {
            FigureField(state.amount, actions.setAmount, if (weight) "Weight in ${if (unit == "g") "grams" else "millilitres"}" else "How many", Modifier.alignByBaseline().focusRequester(figure).onFocusChanged { typing = it.isFocused }, sums = true)
            Text(
                if (weight) unit else (if (state.amount == "1") "" else "× ") + state.measure.label.lowercaseFirst(), Modifier.alignByBaseline().weight(1f, fill = false),
                style = MaterialTheme.typography.titleLarge, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        val sum = resultOfSumOrNull(state.amount, unit.takeIf { weight })
        val weighs = if (weight || grams == null) null else "${if (state.measure.precision == MeasurePrecision.Exact) "" else "≈ "}${Amounts.grams(grams)} $unit"
        if (sum != null || weighs != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(listOfNotNull(sum, weighs).joinToString("   "), style = Figures.Tiny, color = muted)
            if (weighs != null && !state.food.comesInOwnSizes) TextAction("Set weight", onSetWeight)
        }
        AnimatedVisibility(typing) { SumKeys(state.amount, actions.setAmount, Modifier.fillMaxWidth().padding(horizontal = Gutter), isWeight = weight) }
        val typedGrams = state.probablyGrams
        val equivalent = state.equivalent
        if (typedGrams != null) {
            AmountCorrection("Meant the weight?", "Use ${Amounts.grams(typedGrams)} $unit", actions.countInGrams)
        } else if (equivalent != null && weight) {
            val (other, otherGrams) = equivalent
            AmountCorrection("Same as about", "${Amounts.grams(otherGrams)} $unit ${other.label.orEmpty().lowercaseFirst()}", actions.convertToOtherState)
        }
        if (!LocalLook.current.isMinimal) RulerDial(
            value = state.quantity ?: 0.0, step = if (weight) 5.0 else 0.25, max = if (weight) 2000.0 else 20.0,
            description = "Amount", valueText = "${state.amount} ${state.measure.label}",
            onChange = { actions.setAmount(Amounts.format(it)) }, spacing = if (weight) 11.dp else 17.dp,
        )
    }
}

@Composable
private fun AmountCorrection(question: String, answer: String, onUse: () -> Unit) {
    Row(
        Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = "Use this weight instead", role = Role.Button, onClick = onUse)
            .heightIn(min = 44.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(question, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(answer, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun Measures(state: PortionState, onSelect: (Measure) -> Unit) = ChipRow(state.measures, state.measures.find { it.id == state.measure.id }) { measure ->
    ChoiceChip(
        if (measure.isWeight) (if (state.food.isLiquid) "Millilitres" else "Grams") else measure.label, measure.id == state.measure.id, { onSelect(measure) },
        state.food.sizeText(measure),
    )
}

@Composable
private fun CalibrationDialog(measure: Measure, isLiquid: Boolean, isCalibrated: Boolean, onDismiss: () -> Unit, onSave: (Double?) -> Unit) {
    var text by rememberSaveable { mutableStateOf(Amounts.format(measure.grams)) }
    val grams = Amounts.sum(text)?.takeIf { it <= 5000 }
    AppDialog("Your ${measure.label.lowercaseFirst()}", "Save weight", { onSave(grams) }, onDismiss, enabled = grams != null) {
        Text("Weigh one with this food, or several and divide. It's remembered.")
        SumField(text, { text = it }, "Weight", Modifier.fillMaxWidth(), if (isLiquid) "ml" else "g")
        if (isCalibrated) TextAction("Go back to the typical weight", { onSave(null) })
    }
}

@Composable
private fun Contents(foods: List<DiaryEntryEntity>, isChange: Boolean, onSeparate: () -> Unit) = FoldedRow("What's in it", foods.foodNames(), sides = 0.dp) {
    Column { foods.forEach { FoodLine(it.name, pictureOf(it.name, it.stateLabel), it.amountText(), tags = it.tags(), kcal = it.nutrients.kcal) } }
    Column(Modifier.padding(horizontal = Gutter), Arrangement.spacedBy(10.dp)) {
        Note("Had more or less of one? As separate foods, each can be changed.")
        SecondaryButton(if (isChange) "Split into separate foods" else "Add as separate foods", onSeparate, Modifier.fillMaxWidth())
    }
}

/** The energy is on the button below, so it isn't said here again. */
@Composable
private fun Nutrition(state: PortionState) {
    val nutrients = state.portion?.nutrients ?: Nutrients.Zero
    var showsAll by rememberSaveable { mutableStateOf(false) }
    val isSure = state.food.kcalOfMostOthers == null && state.state.provenance in setOf(Provenance.Measured, Provenance.Label, Provenance.Menu)
    Column(Modifier.animateContentSize(spring(stiffness = 500f))) {
        MacroLine(nutrients, Modifier.padding(horizontal = Gutter).padding(top = 16.dp, bottom = 4.dp))
        Expander(state.state.provenance.inShort(), showsAll, { showsAll = !showsAll }) {
            AppIcon(if (isSure) R.drawable.ic_check else R.drawable.ic_info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showsAll) {
            ExtraNutrients(nutrients, Modifier.padding(horizontal = Gutter))
            Note(state.food.sourceText(state.state), Modifier.padding(horizontal = Gutter, vertical = 12.dp))
        }
    }
}

@Composable
private fun SaveBar(state: PortionState, actions: PortionActions) {
    var menu by remember { mutableStateOf(false) }
    val portion = state.portion
    val meal = state.meals.find { it.id == state.target.mealId }
    val kcal = portion?.let { LocalEnergyUnit.current.text(it.nutrients.kcal) }
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = CardMargin).padding(top = 8.dp, bottom = 10.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
    ) {
        val leaves = state.kcalLeftAfter
        if (leaves != null) {
            val day = state.target.day.labelInSentence()
            Text(
                if (leaves > -0.5) "Leaves ${energy(leaves.coerceAtLeast(0.0))} for $day" else "${energy(-leaves)} over the goal for $day",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (state.target.isDiary && meal != null) {
                Box {
                    Row(
                        Modifier.clip(MaterialTheme.shapes.medium).clickable(onClickLabel = "Change meal", role = Role.Button) { menu = true }
                            .heightIn(min = 54.dp).padding(start = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(meal.name, style = MaterialTheme.typography.titleSmall)
                            Text(state.target.day.label(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        AppIcon(R.drawable.ic_expand_more, null)
                    }
                    Menu(menu, { menu = false }) { state.meals.forEach { option -> MenuItem(option.name, { menu = false; actions.setMeal(option) }) } }
                }
            }
            val verb = if (state.isChange) "Save" else "Add"
            PrimaryButton(if (kcal == null) verb else "$verb, $kcal", actions.save, Modifier.weight(1f), enabled = portion != null)
        }
    }
}
