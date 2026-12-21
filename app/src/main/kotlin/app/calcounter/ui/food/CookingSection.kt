package app.calcounter.ui.food

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calcounter.R
import app.calcounter.domain.Addition
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.Amounts
import app.calcounter.domain.Cooking
import app.calcounter.domain.CookingGuide
import app.calcounter.domain.CookingGuide.asAddition
import app.calcounter.domain.CookingMethod
import app.calcounter.domain.Food
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.NumberField
import app.calcounter.ui.energy
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.title

data class CookingActions(
    val setMethod: (CookingMethod) -> Unit = {},
    val setSplash: (Boolean) -> Unit = {},
    val setFat: (Food) -> Unit = {},
    val removeFat: () -> Unit = {},
    val set: (Addition) -> Unit = {},
    val findSauces: suspend (String) -> List<Food> = { emptyList() },
)

private const val METHODS_SHOWN = 5
private const val SAUCES_SHOWN = 4

/** How the food was cooked, with the oil, seasoning, butter and sauces that went with it. */
@Composable
fun CookingSection(state: PortionState, actions: CookingActions) {
    val choices = state.cooking ?: return
    val cooking = state.cooked ?: Cooking()
    val method = cooking.method
    var changing by remember { mutableStateOf<Addition?>(null) }
    var pickingSauce by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Group {
            Row(Modifier.fillMaxWidth().padding(horizontal = Gutter), verticalAlignment = Alignment.CenterVertically) {
                Text("How did you cook it?", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                if (cooking.nutrients.kcal >= 0.5) {
                    Text("+ ${energy(cooking.nutrients.kcal)}", style = Figures.Tiny, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Methods(state, choices, method, actions.setMethod)
        }
        if (method != null) {
            Group {
                Tip(method.how)
                choices.type.done?.let { Tip(it) }
            }
            if (CookingGuide.includesFat(state.state)) {
                Tip("The values for “${state.state.label.orEmpty().lowercaseFirst()}” already include the fat, so none is added.")
            } else if (method.usesFat || cooking.find(AdditionRole.Fat) != null) {
                Fats(choices, cooking, method, actions)
            }
        }
        val rows = rows(choices, cooking)
        if (rows.isNotEmpty()) Column { rows.forEach { row -> AdditionRow(row, onChange = actions.set, onType = { changing = row }) } }
        if (method?.isPan == true && choices.type.steams) SplashSwitch(cooking.splash, actions.setSplash)
        if (method?.isPan == true && choices.type.bastes) {
            if (cooking.find(AdditionRole.Baste) != null) Tip(CookingGuide.BASTE) else Basting(choices, actions.set)
        }
        Sauces(choices, cooking, actions.set) { pickingSauce = true }
    }
    changing?.let { addition ->
        AmountDialog(addition, onDismiss = { changing = null }) { grams ->
            changing = null
            actions.set(addition.copy(grams = grams))
        }
    }
    if (pickingSauce) {
        val known = CookingGuide.sauces.mapNotNull { choices.pantry[it] }
        SauceDialog(known, actions.findSauces, onDismiss = { pickingSauce = false }) { food ->
            pickingSauce = false
            actions.set(food.asAddition(AdditionRole.Sauce, CookingGuide.sauceGrams(food)))
        }
    }
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)

@Composable
private fun Tip(text: String) =
    Text(text, Modifier.padding(horizontal = Gutter), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable FlowRowScope.() -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = Gutter),
    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
)

@Composable
private fun Question(text: String, options: @Composable FlowRowScope.() -> Unit) = Group {
    Text(text, Modifier.padding(horizontal = Gutter), style = MaterialTheme.typography.titleSmall)
    Chips(options)
}

/** Sits among the chips and opens the rest of them. */
@Composable
private fun MoreLink(text: String, onClick: () -> Unit) = Box(
    Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 8.dp),
    Alignment.Center,
) { Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }

@Composable
private fun Methods(state: PortionState, choices: CookingChoices, selected: CookingMethod?, onSelect: (CookingMethod) -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    val methods = remember(choices.type, choices.past, state.state) { CookingGuide.methods(choices.type, state.state, choices.past) }
    // The chosen one stays in sight even when it isn't among the likely ones.
    val likely = methods.take(METHODS_SHOWN).let { if (selected == null || selected in it) it else it + selected }
    Chips {
        (if (all) methods else likely).forEach { method ->
            val note = when {
                method != methods.first() -> null
                choices.past.any { it.cooking.method == method } -> "usual"
                method == choices.type.methods.first() -> "best"
                else -> null
            }
            ChoiceChip(method.label, method == selected, { onSelect(method) }, note)
        }
        if (!all && methods.size > likely.size) MoreLink("More ways") { all = true }
    }
}

/** Oil, butter or nothing. */
@Composable
private fun Fats(choices: CookingChoices, cooking: Cooking, method: CookingMethod, actions: CookingActions) {
    var menu by remember { mutableStateOf(false) }
    val chosen = cooking.find(AdditionRole.Fat)
    val shown = (CookingGuide.fats.take(2) + method.fat + listOfNotNull(chosen?.key)).distinct().mapNotNull { choices.pantry[it] }
    val others = CookingGuide.fats.mapNotNull { choices.pantry[it] }.filter { it !in shown }
    Question("What did you cook it in?") {
        shown.forEach { fat -> ChoiceChip(fat.name, fat.key == chosen?.key, { actions.setFat(fat) }) }
        ChoiceChip("Nothing", chosen == null, actions.removeFat)
        if (others.isNotEmpty()) Box {
            MoreLink("Other") { menu = true }
            DropdownMenu(menu, { menu = false }) {
                others.forEach { fat -> DropdownMenuItem({ Text(fat.name) }, { menu = false; actions.setFat(fat) }) }
            }
        }
    }
}

/** What was added, with salt and pepper always there once a method is chosen so they can be brought back from none. */
private fun rows(choices: CookingChoices, cooking: Cooking): List<Addition> {
    val seasoning = if (cooking.method == null) emptyList() else listOf(AdditionRole.Salt to CookingGuide.SALT, AdditionRole.Pepper to CookingGuide.PEPPER)
        .filter { (role, _) -> cooking.find(role) == null }
        .mapNotNull { (role, key) -> choices.pantry[key]?.asAddition(role, 0.0) }
    return (cooking.additions + seasoning).sortedBy { it.role }
}

private val AdditionRole.step: Double
    get() = when (this) {
        AdditionRole.Fat -> 1.0
        AdditionRole.Baste, AdditionRole.Sauce -> 5.0
        AdditionRole.Salt -> 0.2
        AdditionRole.Pepper -> 0.1
    }

@Composable
private fun AdditionRow(addition: Addition, onChange: (Addition) -> Unit, onType: () -> Unit) {
    val step = addition.role.step
    val name = if (addition.role == AdditionRole.Baste) "${addition.name}, for basting" else addition.name
    val amount = if (addition.grams > 0) "${Amounts.format(addition.grams)} g" else "None"
    Row(Modifier.fillMaxWidth().padding(start = Gutter, end = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (addition.nutrients.kcal >= 1) Text(energy(addition.nutrients.kcal), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconAction(R.drawable.ic_remove, "Less ${addition.name.lowercaseFirst()}", { onChange(addition.copy(grams = (addition.grams - step).coerceAtLeast(0.0))) }, enabled = addition.grams > 0)
        Text(
            amount,
            Modifier.widthIn(min = 56.dp).clickable(onClickLabel = "Type the amount", role = Role.Button, onClick = onType).padding(vertical = 12.dp),
            style = Figures.Tiny, textAlign = TextAlign.Center,
        )
        IconAction(R.drawable.ic_add, "More ${addition.name.lowercaseFirst()}", { onChange(addition.copy(grams = addition.grams + step)) })
    }
}

@Composable
private fun SplashSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(horizontal = Gutter).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Splash of water, lid on", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(on, onCheckedChange = null)
        }
        if (on) Tip(CookingGuide.SPLASH)
    }
}

@Composable
private fun Basting(choices: CookingChoices, onAdd: (Addition) -> Unit) {
    val butter = choices.pantry[CookingGuide.BUTTER] ?: return
    Question("Butter for basting?") {
        ChoiceChip("None", true, {})
        CookingGuide.basting.forEach { grams -> ChoiceChip("${Amounts.format(grams)} g", false, { onAdd(butter.asAddition(AdditionRole.Baste, grams)) }) }
    }
}

@Composable
private fun Sauces(choices: CookingChoices, cooking: Cooking, onAdd: (Addition) -> Unit, onOther: () -> Unit) {
    val added = cooking.additions.map { it.key }.toSet()
    Question(if (cooking.find(AdditionRole.Sauce) == null) "Any sauce?" else "Another sauce?") {
        choices.sauces.filter { it.key !in added }.take(SAUCES_SHOWN).forEach { sauce ->
            ChoiceChip(sauce.name, false, { onAdd(sauce) }, "${Amounts.format(sauce.grams)} g")
        }
        MoreLink("Other sauce", onOther)
    }
}

/** Amounts people know by sight, for when nothing was weighed. */
private val AdditionRole.byEye: List<Pair<String, Double>>
    get() = when (this) {
        AdditionRole.Fat -> listOf("Spray" to 1.0, "Teaspoon" to 4.5, "Tablespoon" to 14.0)
        AdditionRole.Baste -> listOf("Small knob" to 10.0, "Large knob" to 20.0)
        AdditionRole.Salt -> listOf("Pinch" to 0.4, "¼ teaspoon" to 1.5)
        AdditionRole.Pepper -> listOf("Few grinds" to 0.2, "¼ teaspoon" to 0.6)
        AdditionRole.Sauce -> listOf("Teaspoon" to 5.0, "Tablespoon" to 15.0, "2 tablespoons" to 30.0)
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AmountDialog(addition: Addition, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var text by rememberSaveable { mutableStateOf(if (addition.grams > 0) Amounts.format(addition.grams) else "") }
    val grams = Amounts.parse(text)?.takeIf { it <= 500 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(addition.name, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                NumberField(text, { text = it }, "For your portion", suffix = "g", imeAction = ImeAction.Done)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    addition.role.byEye.forEach { (label, amount) -> ChoiceChip(label, false, { onSave(amount) }, "${Amounts.format(amount)} g") }
                }
            }
        },
        confirmButton = { TextButton({ grams?.let(onSave) }, enabled = grams != null) { Text("Save amount") } },
        dismissButton = { TextButton({ onSave(0.0) }) { Text("Leave it out") } },
    )
}

/** The usual sauces, or anything in the food search. */
@Composable
private fun SauceDialog(known: List<Food>, find: suspend (String) -> List<Food>, onDismiss: () -> Unit, onPick: (Food) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val found by produceState(known, query, known) { value = if (query.isBlank()) known else find(query) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a sauce", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search") }, singleLine = true, shape = MaterialTheme.shapes.small)
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(found, key = { it.key }) { food ->
                        Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(food) }.heightIn(min = 52.dp).padding(vertical = 6.dp), Arrangement.Center) {
                            Text(food.title(), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("${energy(food.defaultState.per100.kcal)} per 100 g", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
