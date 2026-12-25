package app.calcounter.ui.food

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import app.calcounter.ui.components.AddChip
import app.calcounter.ui.components.AppDialog
import app.calcounter.ui.components.AppField
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.BottomSheet
import app.calcounter.ui.components.Chevron
import app.calcounter.ui.components.ChipRow
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.Expander
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.Menu
import app.calcounter.ui.components.MenuItem
import app.calcounter.ui.components.Note
import app.calcounter.ui.components.RollingFigure
import app.calcounter.ui.components.SumField
import app.calcounter.ui.components.SwitchMark
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.energy
import app.calcounter.ui.label
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.theme.Figures

data class CookingActions(
    val setMethod: (CookingMethod) -> Unit = {},
    val setSplash: (Boolean) -> Unit = {},
    val setFat: (Food) -> Unit = {},
    val removeFat: () -> Unit = {},
    val set: (Addition) -> Unit = {},
    val findSauces: suspend (String) -> List<Food> = { emptyList() },
)

private const val SAUCES_SHOWN = 4

@Composable
fun CookingSection(state: PortionState, actions: CookingActions) {
    val choices = state.cooking ?: return
    val cooking = state.cookingOfThisAmount ?: Cooking()
    val method = cooking.method
    var changing by remember { mutableStateOf<Addition?>(null) }
    var pickingSauce by rememberSaveable { mutableStateOf(false) }
    var showsTips by rememberSaveable { mutableStateOf(false) }
    val row: @Composable (Addition) -> Unit = { AdditionRow(it, actions.set, onType = { changing = it }) { AdditionName(it.name + if (it.role == AdditionRole.Baste) ", for basting" else "") } }
    Column(Modifier.animateContentSize(spring(stiffness = 500f)).padding(top = 14.dp, bottom = if (method == null) 14.dp else 4.dp), Arrangement.spacedBy(10.dp)) {
        Methods(state, choices, cooking, actions.setMethod)
        val fat = cooking.find(AdditionRole.Fat)
        val butterAndSauces = cooking.additions.filter { it.role == AdditionRole.Baste } + cooking.additions.filter { it.role == AdditionRole.Sauce }
        if (method != null || butterAndSauces.isNotEmpty()) Column {
            when {
                method == null -> Unit
                CookingGuide.includesFat(state.state) -> Tip("The values for “${state.state.label.orEmpty().lowercaseFirst()}” already include the fat.", Modifier.padding(vertical = 6.dp))
                method.usesFat || fat != null -> FatRow(choices, method, fat, actions) { changing = it }
            }
            butterAndSauces.forEach { row(it) }
        }
        Extras(choices, cooking, actions.set) { pickingSauce = true }
        if (method != null) Column {
            Seasoning(choices, cooking, row)
            Expander("Cooking tips", showsTips, { showsTips = !showsTips })
            if (showsTips) {
                if (method.isPan && choices.type.finishesWithSplash) SplashSwitch(cooking.splash, actions.setSplash)
                Tip(tips(choices, cooking, method), Modifier.padding(bottom = 10.dp))
            }
        }
    }
    changing?.let { addition ->
        AmountDialog(addition, onDismiss = { changing = null }) { grams ->
            changing = null
            actions.set(addition.copy(grams = grams))
        }
    }
    if (pickingSauce) {
        val known = CookingGuide.sauces.mapNotNull { choices.pantry[it] }
        SauceSheet(known, actions.findSauces, onDismiss = { pickingSauce = false }) { food ->
            pickingSauce = false
            actions.set(food.asAddition(AdditionRole.Sauce, CookingGuide.usualHelping(food)))
        }
    }
}

private fun tips(choices: CookingChoices, cooking: Cooking, method: CookingMethod) = listOfNotNull(
    method.how, CookingGuide.SPLASH.takeIf { cooking.splash }, CookingGuide.BASTE.takeIf { cooking.find(AdditionRole.Baste) != null }, choices.type.whenReady,
).joinToString("\n\n")

@Composable
private fun Tip(text: String, modifier: Modifier = Modifier) = Note(text, modifier.padding(horizontal = Gutter))

/** Asks until there is an answer, which then stands there by itself. */
@Composable
private fun Methods(state: PortionState, choices: CookingChoices, cooking: Cooking, onSelect: (CookingMethod) -> Unit) {
    val selected = cooking.method
    var isChanging by rememberSaveable { mutableStateOf(false) }
    val energy = @Composable { if (cooking.nutrients.kcal >= 0.5) RollingFigure("+ ${energy(cooking.nutrients.kcal)}", Figures.Tiny, colour = MaterialTheme.colorScheme.onSurfaceVariant) }
    if (selected == null) Row(Modifier.fillMaxWidth().padding(horizontal = Gutter), verticalAlignment = Alignment.CenterVertically) {
        Text("How did you cook it?", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        energy()
    } else Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Choose another way to cook it", role = Role.Button) { isChanging = !isChanging }.heightIn(min = 48.dp).padding(horizontal = Gutter),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Text(selected.label, Modifier.weight(1f, fill = false).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Chevron(isChanging, tint = MaterialTheme.colorScheme.primary)
        }
        energy()
    }
    if (selected != null && !isChanging) return

    fun select(method: CookingMethod) {
        isChanging = false
        onSelect(method)
    }
    val methods = remember(choices.type, choices.pastNewestFirst, state.state) { CookingGuide.methods(choices.type, state.state, choices.pastNewestFirst) }
    ChipRow(methods, selected, end = { if (selected != null) TextAction("Remove", { select(selected) }) }) { method ->
        val note = when {
            method != methods.first() -> null
            choices.pastNewestFirst.any { it.cooking.method == method } -> "usual"
            method == choices.type.methods.first() -> "best"
            else -> null
        }
        ChoiceChip(method.label, method == selected, { select(method) }, note)
    }
}

@Composable
private fun FatRow(choices: CookingChoices, method: CookingMethod, chosen: Addition?, actions: CookingActions, onType: (Addition) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val fats = (listOf(method.usualFat) + CookingGuide.fats).distinct().mapNotNull { choices.pantry[it] }
    val name = @Composable {
        Box {
            Row(Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = "Choose another", role = Role.Button) { menu = true }.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                AdditionName(chosen?.name ?: "No oil or butter", Modifier.weight(1f, fill = false))
                AppIcon(R.drawable.ic_expand_more, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Menu(menu, { menu = false }) {
                fats.forEach { fat -> MenuItem(fat.name, { menu = false; actions.setFat(fat) }) }
                MenuItem("No oil or butter", { menu = false; actions.removeFat() })
            }
        }
    }
    if (chosen == null) Box(Modifier.padding(horizontal = Gutter).heightIn(min = 48.dp), Alignment.CenterStart) { name() }
    else AdditionRow(chosen, actions.set, { onType(chosen) }, name)
}

/** There once a method is chosen, also when there is none, so that it can be brought back. */
@Composable
private fun Seasoning(choices: CookingChoices, cooking: Cooking, row: @Composable (Addition) -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val both = listOf(AdditionRole.Salt to CookingGuide.SALT, AdditionRole.Pepper to CookingGuide.PEPPER).mapNotNull { (role, key) -> cooking.find(role) ?: choices.pantry[key]?.asAddition(role, 0.0) }
    val used = both.filter { it.grams > 0 }
    Expander(if (used.isEmpty()) "No salt or pepper" else used.joinToString(", ") { "${it.name} ${it.amount}" }, isOpen, { isOpen = !isOpen })
    if (isOpen) both.forEach { row(it) }
}

private val Addition.step: Double
    get() = when (role) {
        AdditionRole.Fat -> if (isSprayed) CookingGuide.GRAMS_OF_A_SPRAY else 1.0
        AdditionRole.Baste, AdditionRole.Sauce -> 5.0
        AdditionRole.Salt -> 0.2
        AdditionRole.Pepper -> 0.1
    }

@Composable
private fun AdditionName(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = MaterialTheme.typography.bodyLarge, maxLines = 4, overflow = TextOverflow.Ellipsis)

@Composable
private fun AdditionRow(addition: Addition, onChange: (Addition) -> Unit, onType: () -> Unit, name: @Composable () -> Unit) {
    val step = addition.step
    val amount = if (addition.grams > 0) addition.amount else "None"
    Row(Modifier.fillMaxWidth().padding(start = Gutter, end = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { name() }
        IconAction(R.drawable.ic_remove, "Less ${addition.name.lowercaseFirst()}", { onChange(addition.copy(grams = (addition.grams - step).coerceAtLeast(0.0))) }, enabled = addition.grams > 0)
        Text(
            amount,
            Modifier.widthIn(min = 60.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClickLabel = "Type the amount", role = Role.Button, onClick = onType).padding(horizontal = 6.dp, vertical = 9.dp),
            style = Figures.Tiny, textAlign = TextAlign.Center,
        )
        IconAction(R.drawable.ic_add, "More ${addition.name.lowercaseFirst()}", { onChange(addition.copy(grams = addition.grams + step)) })
    }
}

@Composable
private fun SplashSwitch(on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(horizontal = Gutter).heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text("Splash of water, lid on", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    SwitchMark(on)
}

/** Each is added with a usual amount, which can then be changed in its row. */
@Composable
private fun Extras(choices: CookingChoices, cooking: Cooking, onAdd: (Addition) -> Unit, onOther: () -> Unit) {
    val added = cooking.additions.map { it.key }.toSet()
    val isBasted = cooking.find(AdditionRole.Baste) != null
    val butter = choices.pantry[CookingGuide.BUTTER].takeIf { cooking.method?.isPan == true && choices.type.suitsBasting && !isBasted }?.asAddition(AdditionRole.Baste, CookingGuide.BASTING_BUTTER_GRAMS)
    val sauces = choices.saucesUsedBeforeFirst.filter { it.key !in added && (butter == null || it.key != butter.key) }.take(SAUCES_SHOWN)
    ChipRow(listOfNotNull(butter) + sauces, null, end = { TextAction("Other sauce", onOther) }) { extra ->
        AddChip(if (extra.role == AdditionRole.Baste) "Butter for basting" else extra.name, "${Amounts.format(extra.grams)} g", { onAdd(extra) })
    }
}

private val Addition.byEye: List<Pair<String, Double>>
    get() = when (role) {
        AdditionRole.Fat if isSprayed -> listOf(1, 5, 10).map { sprays -> copy(grams = sprays * CookingGuide.GRAMS_OF_A_SPRAY) }.map { it.amount to it.grams }
        AdditionRole.Fat -> listOf("Spray" to 1.0, "Teaspoon" to 4.5, "Tablespoon" to 14.0)
        AdditionRole.Baste -> listOf("Small knob" to 10.0, "Large knob" to 20.0)
        AdditionRole.Salt -> listOf("Pinch" to 0.4, "¼ teaspoon" to 1.5)
        AdditionRole.Pepper -> listOf("Few grinds" to 0.2, "¼ teaspoon" to 0.6)
        AdditionRole.Sauce -> listOf("Teaspoon" to 5.0, "Tablespoon" to 15.0, "2 tablespoons" to 30.0)
    }

@Composable
private fun AmountDialog(addition: Addition, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var text by rememberSaveable { mutableStateOf(if (addition.grams > 0) Amounts.format(addition.grams) else "") }
    val grams = Amounts.sum(text)?.takeIf { it <= 500 }
    AppDialog(addition.name, "Save amount", { grams?.let(onSave) }, onDismiss, enabled = grams != null, dismiss = "Leave it out", onDismissAction = { onSave(0.0) }) {
        SumField(text, { text = it }, "For your portion", Modifier.fillMaxWidth(), "g")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            addition.byEye.forEach { (label, amount) -> ChoiceChip(label, false, { onSave(amount) }, "${Amounts.format(amount)} g") }
        }
    }
}

@Composable
private fun SauceSheet(known: List<Food>, find: suspend (String) -> List<Food>, onDismiss: () -> Unit, onPick: (Food) -> Unit) = BottomSheet(onDismiss, scrolls = false) {
    var query by rememberSaveable { mutableStateOf("") }
    val found by produceState(known, query, known) { value = if (query.isBlank()) known else find(query) }
    Text("Add a sauce", Modifier.padding(horizontal = Gutter, vertical = 6.dp), style = MaterialTheme.typography.titleLarge)
    AppField(query, { query = it }, "Search", Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 6.dp), keyboard = KeyboardOptions(imeAction = ImeAction.Search))
    LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 460.dp)) { items(found, key = { it.key }) { food -> FoodRow(food, { onPick(food) }) } }
}
