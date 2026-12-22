package app.calcounter.ui.food

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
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
import app.calcounter.ui.components.FoodPlate
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.MacroLine
import app.calcounter.ui.components.Menu
import app.calcounter.ui.components.MenuItem
import app.calcounter.ui.components.NumberField
import app.calcounter.ui.components.PageGutter
import app.calcounter.ui.components.PanelScreen
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.RollingFigure
import app.calcounter.ui.components.RulerDial
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.components.TitleBar
import app.calcounter.ui.components.pictureOf
import app.calcounter.ui.components.rememberAmountTyping
import app.calcounter.ui.describe
import app.calcounter.ui.label
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.number
import app.calcounter.ui.per100Text
import app.calcounter.ui.text
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import app.calcounter.ui.theme.LocalLook
import app.calcounter.ui.title

data class PortionNavigation(val back: () -> Unit, val saved: () -> Unit, val editFood: (Food) -> Unit)

data class PortionActions(
    val setState: (FoodState) -> Unit = {},
    val useEquivalent: () -> Unit = {},
    val useAsGrams: () -> Unit = {},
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
                viewModel::setState, viewModel::useEquivalent, viewModel::useAsGrams, viewModel::setAmount, viewModel::setMeasure, viewModel::setMeal,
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
            Card {
                Column(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(14.dp)) {
                    if (state.food.states.size > 1) StateSwitch(state.food.states, state.state, actions.setState)
                    Amount(state, actions)
                    Measures(state, actions.setMeasure)
                    if (!state.measure.isWeight) MeasureNote(state.measure, state.food.isLiquid) { calibrating = state.measure }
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
    TitleBar("", navigation.back) {
        if (state.editing != null) IconAction(R.drawable.ic_delete, "Remove from diary", actions.delete)
        if (!food.key.startsWith(SavedMealRepository.PREFIX)) IconAction(R.drawable.ic_edit, "Edit this food", { navigation.editFood(food) })
        IconAction(
            if (favourite) R.drawable.ic_star_fill else R.drawable.ic_star,
            if (favourite) "Remove from favourites" else "Add to favourites", { actions.setFavourite(!favourite) },
        )
    }
    Row(Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, bottom = 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text(food.title(), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(food.per100Text(state.state), style = MaterialTheme.typography.bodyMedium, color = look.onPanelMuted)
        }
        if (!look.isMinimal) FoodPlate(pictureOf(food), size = 92.dp)
    }
}

/** How the food was when it was weighed. Uncooked states come first; one of them is always selected. */
@Composable
private fun StateSwitch(states: List<FoodState>, selected: FoodState, onSelect: (FoodState) -> Unit) {
    val colours = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("How was it when you weighed it?", Modifier.padding(horizontal = Gutter), style = MaterialTheme.typography.titleSmall)
        val fits = states.size <= 3
        Row(
            Modifier.fillMaxWidth().then(if (fits) Modifier else Modifier.horizontalScroll(rememberScrollState()))
                .padding(horizontal = Gutter).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            states.sortedBy { it.kind != StateKind.Uncooked }.forEach { state ->
                val isSelected = state.label == selected.label
                val background by animateColorAsState(if (isSelected) colours.primary else colours.surfaceContainerHigh, label = "state")
                Column(
                    (if (fits) Modifier.weight(1f) else Modifier.widthIn(min = 104.dp))
                        .clip(shape).background(background)
                        .selectable(isSelected, role = Role.RadioButton) { onSelect(state) }
                        .heightIn(min = 58.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    val ink = if (isSelected) colours.onPrimary else colours.onSurface
                    Text(state.label ?: "As eaten", style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1)
                    Text(
                        when (state.kind) { StateKind.Uncooked -> "before cooking"; StateKind.Cooked -> "after cooking"; StateKind.AsEaten -> "as eaten" },
                        style = MaterialTheme.typography.labelSmall, color = if (isSelected) ink else colours.onSurfaceVariant, maxLines = 1,
                    )
                }
            }
        }
    }
}

/** The amount in figures, with the ruler to change it underneath. */
@Composable
private fun Amount(state: PortionState, actions: PortionActions) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val weight = state.measure.isWeight
    val unit = if (state.food.isLiquid) "ml" else "g"
    val grams = state.portion?.grams
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Row(Modifier.padding(horizontal = Gutter), Arrangement.spacedBy(8.dp)) {
            AmountField(state.amount, actions.setAmount, if (weight) "Weight in ${if (unit == "g") "grams" else "millilitres"}" else "How many", Modifier.alignByBaseline())
            Text(
                if (weight) unit else (if (state.amount == "1") "" else "× ") + state.measure.label.lowercaseFirst(), Modifier.alignByBaseline().weight(1f, fill = false),
                style = MaterialTheme.typography.titleLarge, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        if (!weight && grams != null) Text("${if (state.measure.precision == MeasurePrecision.Exact) "" else "≈ "}${Amounts.grams(grams)} $unit", style = Figures.Tiny, color = muted)
        val typedGrams = state.probablyGrams
        val equivalent = state.equivalent
        if (typedGrams != null) {
            AmountLink("Meant the weight?", "Use ${Amounts.grams(typedGrams)} $unit", actions.useAsGrams)
        } else if (equivalent != null) {
            val (other, otherGrams) = equivalent
            AmountLink("Same as about", "${Amounts.grams(otherGrams)} $unit ${other.label.orEmpty().lowercaseFirst()}", actions.useEquivalent)
        }
        if (!LocalLook.current.isMinimal) RulerDial(
            value = state.quantity ?: 0.0, step = if (weight) 5.0 else 0.25, max = if (weight) 2000.0 else 20.0,
            description = "Amount", valueText = "${state.amount} ${state.measure.label}",
            onChange = { actions.setAmount(Amounts.format(it)) }, spacing = if (weight) 11.dp else 17.dp,
        )
    }
}

/** A one-tap correction to the amount. */
@Composable
private fun AmountLink(question: String, answer: String, onUse: () -> Unit) {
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
private fun AmountField(amount: String, onChange: (String) -> Unit, label: String, modifier: Modifier) {
    val focus = LocalFocusManager.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val typing = rememberAmountTyping(amount, onChange)
    // Tapping selects everything, so typing a new weight replaces the old one.
    LaunchedEffect(focused) { if (focused) typing.box.edit { selectAll() } }
    BasicTextField(
        typing.box, modifier.width(IntrinsicSize.Min).widthIn(min = 44.dp).semantics { contentDescription = label }, inputTransformation = typing.filter,
        textStyle = (if (amount.length > 5) Figures.Large else Figures.Display).copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), lineLimits = TextFieldLineLimits.SingleLine, interactionSource = interaction,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), onKeyboardAction = { focus.clearFocus() },
    )
}

@Composable
private fun Measures(state: PortionState, onSelect: (Measure) -> Unit) {
    val unit = if (state.food.isLiquid) "ml" else "g"
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = Gutter).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.measures.forEach { measure ->
            ChoiceChip(
                if (measure.isWeight) (if (unit == "g") "Grams" else "Millilitres") else measure.label, measure.id == state.measure.id, { onSelect(measure) },
                if (measure.isWeight) null else "${Amounts.grams(measure.grams)} $unit",
            )
        }
    }
}

@Composable
private fun MeasureNote(measure: Measure, isLiquid: Boolean, onCalibrate: () -> Unit) {
    val weight = "${Amounts.grams(measure.grams)} ${if (isLiquid) "ml" else "g"}"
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
    val grams = Amounts.parse(text)?.takeIf { it <= 5000 }
    AppDialog("Your ${measure.label.lowercaseFirst()}", "Save weight", { onSave(grams) }, onDismiss, enabled = grams != null) {
        Text("Weigh one with this food. It will be used every time you choose this measure for it.")
        NumberField(text, { text = it }, "Weight", Modifier.fillMaxWidth(), if (isLiquid) "ml" else "g", imeAction = ImeAction.Done)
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
            val sure = state.state.provenance == Provenance.Measured || state.state.provenance == Provenance.Label
            AppIcon(if (sure) R.drawable.ic_check else R.drawable.ic_info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(state.state.provenance.describe(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SaveBar(state: PortionState, actions: PortionActions) {
    var menu by remember { mutableStateOf(false) }
    val portion = state.portion
    val meal = state.meals.find { it.id == state.target.mealId }
    val kcal = portion?.let { LocalEnergyUnit.current.text(it.nutrients.kcal) }
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = CardMargin, vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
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
        val verb = if (state.editing != null) "Save" else "Add"
        PrimaryButton(if (kcal == null) verb else "$verb, $kcal", actions.save, Modifier.weight(1f), enabled = portion != null)
    }
}
