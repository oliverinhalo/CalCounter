package app.calcounter.ui.food

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.calcounter.R
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.domain.Amounts
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasurePrecision
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Provenance
import app.calcounter.domain.StateKind
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.ExtraNutrients
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.MacroLine
import app.calcounter.ui.components.NumberField
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.RulerDial
import app.calcounter.ui.describe
import app.calcounter.ui.label
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.number
import app.calcounter.ui.per100Text
import app.calcounter.ui.text
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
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
)

@Composable
fun PortionScreen(viewModel: PortionViewModel, navigation: PortionNavigation) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val favourite by viewModel.isFavourite.collectAsStateWithLifecycle()
    when (val current = state) {
        PortionScreenState.Loading -> Unit
        PortionScreenState.Missing -> Column {
            IconAction(R.drawable.ic_arrow_back, "Back", navigation.back)
            EmptyState("This food is no longer here", "It may have been deleted. Search for it again to add it.")
        }
        is PortionScreenState.Ready -> PortionContent(
            current.value, favourite, navigation,
            PortionActions(
                viewModel::setState, viewModel::useEquivalent, viewModel::useAsGrams, viewModel::setAmount, viewModel::setMeasure, viewModel::setMeal,
                viewModel::setFavourite, viewModel::calibrate, { viewModel.save(navigation.saved) }, { viewModel.delete(navigation.saved) },
            ),
        )
    }
}

@Composable
fun PortionContent(state: PortionState, favourite: Boolean, navigation: PortionNavigation, actions: PortionActions) {
    val food = state.food
    var calibrating by remember { mutableStateOf<Measure?>(null) }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
            IconAction(R.drawable.ic_arrow_back, "Back", navigation.back)
            Box(Modifier.weight(1f))
            if (state.editing != null) IconAction(R.drawable.ic_delete, "Remove from diary", actions.delete)
            if (!food.key.startsWith("meal:")) IconAction(R.drawable.ic_edit, "Edit this food", { navigation.editFood(food) })
            IconAction(
                if (favourite) R.drawable.ic_star_fill else R.drawable.ic_star,
                if (favourite) "Remove from favourites" else "Add to favourites", { actions.setFavourite(!favourite) },
            )
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(food.title(), style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(food.per100Text(state.state), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (food.states.size > 1) StateSwitch(food.states, state.state, actions.setState)
            Plate(state, actions)
            Measures(state, actions.setMeasure)
            if (!state.measure.isWeight) MeasureNote(state.measure, food.isLiquid) { calibrating = state.measure }
            HorizontalDivider(Modifier.padding(horizontal = Gutter), color = MaterialTheme.colorScheme.outlineVariant)
            Nutrition(state)
        }
        SaveBar(state, actions)
    }
    calibrating?.let { measure ->
        CalibrationDialog(
            measure, food.isLiquid, isCalibrated = measure.id in state.calibrations,
            onDismiss = { calibrating = null },
            onSave = { grams -> calibrating = null; actions.calibrate(measure, grams) },
        )
    }
}

/** How the food was when it was weighed. Uncooked states come first; one of them is always selected. */
@Composable
private fun StateSwitch(states: List<FoodState>, selected: FoodState, onSelect: (FoodState) -> Unit) {
    val colours = MaterialTheme.colorScheme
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
                val background by animateColorAsState(if (isSelected) colours.primary else colours.surface, label = "state")
                Column(
                    (if (fits) Modifier.weight(1f) else Modifier.widthIn(min = 104.dp))
                        .clip(MaterialTheme.shapes.medium).background(background)
                        .border(1.5.dp, if (isSelected) colours.primary else colours.outlineVariant, MaterialTheme.shapes.medium)
                        .selectable(isSelected, role = Role.RadioButton) { onSelect(state) }
                        .heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 9.dp),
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

/** The amount on an enamel plate, with the ruler to change it underneath. */
@Composable
private fun Plate(state: PortionState, actions: PortionActions) {
    val colours = MaterialTheme.colorScheme
    val weight = state.measure.isWeight
    val unit = if (state.food.isLiquid) "ml" else "g"
    val step = if (weight) 5.0 else 0.25
    val grams = state.portion?.grams
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.fillMaxWidth(), Alignment.Center) {
            Column(
                Modifier.size(216.dp).border(3.dp, colours.primary, CircleShape).padding(11.dp)
                    .border(1.dp, colours.outlineVariant, CircleShape).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AmountField(state.amount, actions.setAmount, if (weight) "Weight in ${if (unit == "g") "grams" else "millilitres"}" else "How many")
                Text(
                    if (weight) (if (unit == "g") "grams" else "millilitres") else (if (state.amount == "1") "" else "× ") + state.measure.label.lowercaseFirst(),
                    style = MaterialTheme.typography.titleMedium, color = colours.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2,
                )
                if (!weight && grams != null) {
                    Text("${if (state.measure.precision == MeasurePrecision.Exact) "" else "≈ "}${Amounts.grams(grams)} $unit", style = Figures.Tiny, color = colours.onSurfaceVariant)
                }
            }
        }
        val typedGrams = state.probablyGrams
        val equivalent = state.equivalent
        if (typedGrams != null) {
            PlateLink("Meant the weight?", "Use ${Amounts.grams(typedGrams)} $unit", actions.useAsGrams)
        } else if (equivalent != null) {
            val (other, otherGrams) = equivalent
            PlateLink("Same as about", "${Amounts.grams(otherGrams)} $unit ${other.label.orEmpty().lowercaseFirst()}", actions.useEquivalent)
        }
        RulerDial(
            value = state.quantity ?: 0.0, step = step, max = if (weight) 2000.0 else 20.0,
            description = "Amount", valueText = "${state.amount} ${state.measure.label}",
            onChange = { actions.setAmount(Amounts.format(it)) }, spacing = if (weight) 11.dp else 17.dp,
        )
    }
}

/** A one-tap correction to the amount on the plate. */
@Composable
private fun PlateLink(question: String, answer: String, onUse: () -> Unit) {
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
private fun AmountField(amount: String, onChange: (String) -> Unit, label: String) {
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(TextFieldValue(amount)) }
    LaunchedEffect(amount) { if (field.text != amount) field = TextFieldValue(amount, TextRange(amount.length)) }
    // Tapping selects everything, so typing a new weight replaces the old one.
    LaunchedEffect(focused) { if (focused) field = field.copy(selection = TextRange(0, field.text.length)) }
    BasicTextField(
        field,
        { new ->
            val text = new.text.filter { it.isDigit() || it in ".,/ ½¼¾" }.take(7)
            field = new.copy(text = text)
            if (text != amount) onChange(text)
        },
        Modifier.width(IntrinsicSize.Min).widthIn(min = 60.dp).onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
        textStyle = (if (amount.length > 4) Figures.Large else Figures.Display).copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Measures(state: PortionState, onSelect: (Measure) -> Unit) {
    val colours = MaterialTheme.colorScheme
    val unit = if (state.food.isLiquid) "ml" else "g"
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = Gutter).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.measures.forEach { measure ->
            val selected = measure.id == state.measure.id
            Surface(
                Modifier.selectable(selected, role = Role.RadioButton) { onSelect(measure) },
                shape = MaterialTheme.shapes.small,
                color = if (selected) colours.primaryContainer else colours.surface,
                contentColor = if (selected) colours.onPrimaryContainer else colours.onSurface,
                border = BorderStroke(1.dp, if (selected) colours.primary else colours.outlineVariant),
            ) {
                Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Text(if (measure.isWeight) (if (unit == "g") "Grams" else "Millilitres") else measure.label, style = MaterialTheme.typography.labelLarge)
                    if (!measure.isWeight) {
                        Text("${Amounts.grams(measure.grams)} $unit", style = MaterialTheme.typography.bodySmall, color = if (selected) colours.onPrimaryContainer else colours.onSurfaceVariant)
                    }
                }
            }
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
        TextButton(onCalibrate) { Text("Set weight") }
    }
}

@Composable
private fun CalibrationDialog(measure: Measure, isLiquid: Boolean, isCalibrated: Boolean, onDismiss: () -> Unit, onSave: (Double?) -> Unit) {
    var text by rememberSaveable { mutableStateOf(Amounts.format(measure.grams)) }
    val grams = Amounts.parse(text)?.takeIf { it <= 5000 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your ${measure.label.lowercaseFirst()}", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Weigh one with this food. It will be used every time you choose this measure for it.")
                NumberField(text, { text = it }, "Weight", suffix = if (isLiquid) "ml" else "g", imeAction = ImeAction.Done)
                if (isCalibrated) TextButton({ onSave(null) }) { Text("Go back to the typical weight") }
            }
        },
        confirmButton = { TextButton({ onSave(grams) }, enabled = grams != null) { Text("Save weight") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Nutrition(state: PortionState) {
    val unit = LocalEnergyUnit.current
    val nutrients = state.portion?.let { it.state.per100.forGrams(it.grams) } ?: Nutrients.Zero
    Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row {
            Text(unit.number(nutrients.kcal), Modifier.alignByBaseline(), style = Figures.Large)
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
    val kcal = portion?.let { LocalEnergyUnit.current.text(it.state.per100.forGrams(it.grams).kcal) }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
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
                DropdownMenu(menu, { menu = false }) {
                    state.meals.forEach { option -> DropdownMenuItem({ Text(option.name) }, { menu = false; actions.setMeal(option) }) }
                }
            }
        }
        val verb = if (state.editing != null) "Save" else "Add"
        PrimaryButton(if (kcal == null) verb else "$verb, $kcal", actions.save, Modifier.weight(1f), enabled = portion != null)
    }
}
