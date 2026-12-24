package app.calcounter.ui.food

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.calcounter.R
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.domain.Amounts
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasurePrecision
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Provenance
import app.calcounter.domain.StateKind
import app.calcounter.ui.components.AppDialog
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.ExtraNutrients
import app.calcounter.ui.components.FigureField
import app.calcounter.ui.components.FoodPlate
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.MacroLine
import app.calcounter.ui.components.Menu
import app.calcounter.ui.components.MenuItem
import app.calcounter.ui.components.Note
import app.calcounter.ui.components.PageGutter
import app.calcounter.ui.components.PanelScreen
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.RollingFigure
import app.calcounter.ui.components.RulerDial
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SumField
import app.calcounter.ui.components.SumKeys
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.components.TextCard
import app.calcounter.ui.components.TextInset
import app.calcounter.ui.components.TitleBar
import app.calcounter.ui.components.isWindowLow
import app.calcounter.ui.components.pictureOf
import app.calcounter.ui.components.resultOfSumOrNull
import app.calcounter.ui.doubtText
import app.calcounter.ui.energy
import app.calcounter.ui.energyText
import app.calcounter.ui.label
import app.calcounter.ui.labelInSentence
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.number
import app.calcounter.ui.sizeText
import app.calcounter.ui.sourceText
import app.calcounter.ui.text
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import app.calcounter.ui.theme.LocalLook
import app.calcounter.ui.title
import app.calcounter.ui.weightText

data class PortionNavigation(val back: () -> Unit, val saved: () -> Unit, val editFood: (Food) -> Unit)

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
    val delete: () -> Unit = {},
    val cooking: CookingActions = CookingActions(),
)

@Composable
fun PortionScreen(viewModel: PortionViewModel, navigation: PortionNavigation) {
    val favourite by viewModel.isFavourite.collectAsStateWithLifecycle()
    when (val current = viewModel.state) {
        PortionScreenState.Loading -> Unit
        PortionScreenState.Missing -> Screen("Food", navigation.back) { EmptyState("This food is no longer here", "It may have been deleted. Search for it again to add it.") }
        is PortionScreenState.Ready -> PortionContent(
            current.value, favourite, navigation,
            PortionActions(
                viewModel::setState, viewModel::convertToOtherState, viewModel::countInGrams, viewModel::setAmount, viewModel::setMeasure, viewModel::setMeal,
                viewModel::setFavourite, viewModel::calibrate, { viewModel.save(navigation.saved) }, { viewModel.delete(navigation.saved) },
                CookingActions(viewModel::setMethod, viewModel::setSplash, viewModel::setFat, viewModel::removeFat, viewModel::setAddition, viewModel::findSauces),
            ),
        )
    }
}

@Composable
fun PortionContent(state: PortionState, favourite: Boolean, navigation: PortionNavigation, actions: PortionActions) {
    var calibrating by remember { mutableStateOf<Measure?>(null) }
    PanelScreen({ FoodHeader(state, favourite, navigation, actions) }, Modifier.imePadding(), bottom = { SaveBar(state, actions) }) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            state.food.doubtText()?.let { doubt ->
                TextCard("Check your pack") {
                    Note("$doubt The figures for this one may have been typed in wrong.")
                    TextAction("Correct this food", { navigation.editFood(state.food) }, Modifier.offset(x = -TextInset))
                }
            }
            Card {
                Column(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(14.dp)) {
                    if (state.food.states.size > 1) StateSwitch(state.food.states, state.state, actions.setState)
                    Amount(state, actions)
                    Measures(state, actions.setMeasure)
                    if (!state.measure.isWeight && !state.food.comesInOwnSizes) MeasureNote(state.measure, state.food.isLiquid) { calibrating = state.measure }
                }
            }
            if (state.cooking != null) Card { Box(Modifier.padding(vertical = 14.dp)) { CookingSection(state, actions.cooking) } }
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
    if (!isWindowLow) Row(Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, bottom = 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text(food.title(), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(food.energyText(state.state), style = MaterialTheme.typography.bodyMedium, color = look.onPanelMuted)
        }
        if (!look.isMinimal) FoodPlate(pictureOf(food), size = 92.dp)
    }
}

@Composable
private fun StateSwitch(states: List<FoodState>, selected: FoodState, onSelect: (FoodState) -> Unit) {
    val rawFirst = states.sortedBy { it.kind != StateKind.Uncooked }
    val isAboutMilk = states.first().kind == StateKind.WithMilk
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (isAboutMilk) "Which milk is in it?" else "How was it when you weighed it?", Modifier.padding(horizontal = Gutter), style = MaterialTheme.typography.titleSmall)
        if (states.size <= 3) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(horizontal = Gutter).selectableGroup(), Arrangement.spacedBy(8.dp)) {
                rawFirst.forEach { StateChoice(it, it.label == selected.label, Modifier.weight(1f).fillMaxHeight()) { onSelect(it) } }
            }
        } else {
            val startingAtTheSelected = rememberLazyListState(rawFirst.indexOfFirst { it.label == selected.label }.coerceAtLeast(0))
            LazyRow(Modifier.fillMaxWidth().selectableGroup(), startingAtTheSelected, PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(rawFirst) { StateChoice(it, it.label == selected.label, Modifier.widthIn(min = 104.dp)) { onSelect(it) } }
            }
        }
    }
}

@Composable
private fun StateChoice(state: FoodState, isSelected: Boolean, modifier: Modifier, onSelect: () -> Unit) {
    val colours = MaterialTheme.colorScheme
    val background by animateColorAsState(if (isSelected) colours.primary else colours.surfaceContainerHigh, label = "state")
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(background)
            .selectable(isSelected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 58.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        val ink = if (isSelected) colours.onPrimary else colours.onSurface
        Text(state.label ?: "As eaten", style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1)
        Text(
            when (state.kind) {
                StateKind.Uncooked -> "before cooking"
                StateKind.Cooked -> "after cooking"
                StateKind.AsEaten -> "as eaten"
                StateKind.WithMilk -> "${energy(state.per100.kcal)} per 100 ml"
            },
            style = MaterialTheme.typography.labelSmall, color = if (isSelected) ink else colours.onSurfaceVariant,
        )
    }
}

@Composable
private fun Amount(state: PortionState, actions: PortionActions) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val weight = state.measure.isWeight
    val unit = if (state.food.isLiquid) "ml" else "g"
    val grams = state.portion?.knownGrams
    var typing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Row(Modifier.padding(horizontal = Gutter), Arrangement.spacedBy(8.dp)) {
            FigureField(state.amount, actions.setAmount, if (weight) "Weight in ${if (unit == "g") "grams" else "millilitres"}" else "How many", Modifier.alignByBaseline().onFocusChanged { typing = it.isFocused }, sums = true)
            Text(
                if (weight) unit else (if (state.amount == "1") "" else "× ") + state.measure.label.lowercaseFirst(), Modifier.alignByBaseline().weight(1f, fill = false),
                style = MaterialTheme.typography.titleLarge, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        val sum = resultOfSumOrNull(state.amount, unit.takeIf { weight })
        val weighs = if (weight || grams == null) null else "${if (state.measure.precision == MeasurePrecision.Exact) "" else "≈ "}${Amounts.grams(grams)} $unit"
        if (sum != null || weighs != null) Text(listOfNotNull(sum, weighs).joinToString("   "), style = Figures.Tiny, color = muted)
        AnimatedVisibility(typing) { SumKeys(state.amount, actions.setAmount, Modifier.fillMaxWidth().padding(horizontal = Gutter)) }
        val typedGrams = state.probablyGrams
        val equivalent = state.equivalent
        if (typedGrams != null) {
            AmountCorrection("Meant the weight?", "Use ${Amounts.grams(typedGrams)} $unit", actions.countInGrams)
        } else if (equivalent != null) {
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
private fun Measures(state: PortionState, onSelect: (Measure) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = Gutter).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.measures.forEach { measure ->
            ChoiceChip(
                if (measure.isWeight) (if (state.food.isLiquid) "Millilitres" else "Grams") else measure.label, measure.id == state.measure.id, { onSelect(measure) },
                state.food.sizeText(measure),
            )
        }
    }
}

@Composable
private fun MeasureNote(measure: Measure, isLiquid: Boolean, onCalibrate: () -> Unit) {
    val weight = weightText(measure.grams, isLiquid)
    val text = when (measure.precision) {
        MeasurePrecision.Exact -> "Counted as exactly $weight each."
        MeasurePrecision.Typical -> "$weight is a typical weight. Yours may differ a little."
        MeasurePrecision.Rough -> "$weight is a rough guide. Weigh yours once and it will be right from then on."
    }
    Row(Modifier.fillMaxWidth().padding(start = Gutter, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextAction("Set weight", onCalibrate)
    }
}

@Composable
private fun CalibrationDialog(measure: Measure, isLiquid: Boolean, isCalibrated: Boolean, onDismiss: () -> Unit, onSave: (Double?) -> Unit) {
    var text by rememberSaveable { mutableStateOf(Amounts.format(measure.grams)) }
    val grams = Amounts.sum(text)?.takeIf { it <= 5000 }
    AppDialog("Your ${measure.label.lowercaseFirst()}", "Save weight", { onSave(grams) }, onDismiss, enabled = grams != null) {
        Text("Weigh one with this food, or several and divide. It will be used every time you choose this measure for it.")
        SumField(text, { text = it }, "Weight", Modifier.fillMaxWidth(), if (isLiquid) "ml" else "g")
        if (isCalibrated) TextAction("Go back to the typical weight", { onSave(null) })
    }
}

@Composable
private fun Nutrition(state: PortionState) {
    val unit = LocalEnergyUnit.current
    val nutrients = state.portion?.nutrients ?: Nutrients.Zero
    Column(Modifier.padding(horizontal = Gutter, vertical = 16.dp), Arrangement.spacedBy(14.dp)) {
        Row(Modifier.semantics(mergeDescendants = true) {}) {
            RollingFigure(unit.number(nutrients.kcal), Figures.Large, Modifier.alignByBaseline())
            Text(unit.label, Modifier.alignByBaseline().padding(start = 8.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MacroLine(nutrients)
        ExtraNutrients(nutrients)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val sure = state.food.kcalOfMostOthers == null && state.state.provenance in setOf(Provenance.Measured, Provenance.Label, Provenance.Menu)
            AppIcon(if (sure) R.drawable.ic_check else R.drawable.ic_info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(state.food.sourceText(state.state), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
