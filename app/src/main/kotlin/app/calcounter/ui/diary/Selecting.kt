package app.calcounter.ui.diary

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.calcounter.R
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.BottomSheet
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.PageGutter
import app.calcounter.ui.components.Panel
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.components.asTallAsPrimary
import app.calcounter.ui.diary.PlaceSheet
import app.calcounter.ui.energy
import app.calcounter.ui.foods
import app.calcounter.ui.label
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalLook

/** The foods that are ticked, and what to do with them. */
class Selection(val entries: List<DiaryEntryEntity>, private val onChange: (List<Long>?) -> Unit) {
    val kcal: Double get() = entries.sumOf { it.nutrients.kcal }

    fun toggle(entry: DiaryEntryEntity) = choose(if (entry in entries) entries - entry else entries + entry)

    fun choose(chosen: List<DiaryEntryEntity>) = onChange(chosen.map { it.id })

    fun end() = onChange(null)
}

/** Takes the place of the date while foods are being selected. */
@Composable
internal fun SelectionBar(selection: Selection) {
    val look = LocalLook.current
    Panel {
        Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 56.dp).padding(start = 4.dp, end = PageGutter), verticalAlignment = Alignment.CenterVertically) {
            IconAction(R.drawable.ic_close, "Stop selecting", selection::end)
            Text(if (selection.entries.isEmpty()) "Tap foods to select them" else "${selection.entries.size} selected", Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.titleLarge)
            if (selection.entries.isNotEmpty()) Text(energy(selection.kcal), style = Figures.Small, color = look.onPanel, maxLines = 1)
        }
    }
}

/** A meal's name, with a way to take all of it at once. */
@Composable
internal fun SelectionHeader(meal: DiaryMeal, selection: Selection) {
    val minimal = LocalLook.current.isMinimal
    val all = meal.entries.isNotEmpty() && selection.entries.containsAll(meal.entries)
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = Gutter, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            meal.slot.name, Modifier.weight(1f).semantics { heading() }, style = if (minimal) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
            color = if (minimal) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        if (meal.entries.isNotEmpty()) TextAction(if (all) "None" else "All", { selection.choose(if (all) selection.entries - meal.entries.toSet() else (selection.entries + meal.entries).distinct()) })
    }
}

@Composable
internal fun SelectionActions(selection: Selection, state: DiaryState, actions: DiaryActions, modifier: Modifier) {
    var placing by rememberSaveable { mutableStateOf(false) }
    var scaling by rememberSaveable { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }
    val any = selection.entries.isNotEmpty()
    FloatingBar(modifier) {
        BarAction(R.drawable.ic_content_copy, "Move or copy", any) { placing = true }
        BarAction(R.drawable.ic_scale, "Amount", any) { scaling = true }
        BarAction(R.drawable.ic_bookmark_add, "Save as meal", any) { naming = true }
        BarAction(R.drawable.ic_delete, "Delete", any) {
            actions.deleteAll(selection.entries)
            selection.end()
        }
    }
    if (placing) BottomSheet({ placing = false }) {
        PlaceSheet(selection.entries.size, state) { place ->
            placing = false
            actions.place(selection.entries, place)
            selection.end()
        }
    }
    if (scaling) BottomSheet({ scaling = false }) {
        ScaleSheet(selection) { factor ->
            scaling = false
            actions.scale(selection.entries, factor)
            selection.end()
        }
    }
    if (naming) NameDialog("Save as a meal", "", "Save", { naming = false }) { name ->
        naming = false
        actions.saveAsMeal(name, selection.entries)
        selection.end()
    }
}

@Composable
private fun RowScope.BarAction(@DrawableRes icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    val colours = MaterialTheme.colorScheme
    Column(
        Modifier.weight(1f).clickable(enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 4.dp, vertical = 8.dp).alpha(if (enabled) 1f else 0.4f),
        Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        AppIcon(icon, null, tint = colours.primary)
        Text(label, style = MaterialTheme.typography.labelMedium, color = colours.onSurface, textAlign = TextAlign.Center)
    }
}

private val shares = listOf("A quarter" to 0.25, "A third" to 1 / 3.0, "Half" to 0.5, "Two thirds" to 2 / 3.0, "Three quarters" to 0.75, "One and a half times" to 1.5, "Double" to 2.0)

/** Asks how much of the foods it was after all. */
@Composable
fun ColumnScope.ScaleSheet(selection: Selection, onScale: (Double) -> Unit) {
    // The sheet takes a moment to close, and a second tap then would halve the half.
    var scaled by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = Gutter), Arrangement.spacedBy(10.dp)) {
        Text("How much was it really?", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shares.forEach { (name, factor) ->
                ChoiceChip(name, false, {
                    if (!scaled) onScale(factor)
                    scaled = true
                }, energy(selection.kcal * factor))
            }
        }
    }
}

/** Asks for a day and a meal. */
@Composable
fun ColumnScope.PlaceSheet(count: Int, state: DiaryState, onPlace: (Place) -> Unit) {
    var day by rememberSaveable { mutableStateOf(state.date) }
    var mealId by rememberSaveable { mutableStateOf<Long?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val days = (listOf(state.today.minusDays(1), state.today, state.today.plusDays(1)) + state.date + day).distinct().sorted()
    // The sheet takes a moment to close, and a second tap then would copy everything again.
    var placed by remember { mutableStateOf(false) }
    val place = { copy: Boolean ->
        if (!placed) onPlace(Place(day, state.meals.find { it.slot.id == mealId }?.slot, copy))
        placed = true
    }
    Column(Modifier.padding(horizontal = Gutter), Arrangement.spacedBy(10.dp)) {
        Text("Move or copy ${foods(count)}", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            days.forEach { ChoiceChip(it.label(state.today), it == day, { day = it }) }
            ChoiceChip("Other day", false, { picking = true })
        }
        FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip("Same meal", mealId == null, { mealId = null })
            state.meals.forEach { meal -> ChoiceChip(meal.slot.name, mealId == meal.slot.id, { mealId = meal.slot.id }) }
        }
        Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Copy", { place(true) }, Modifier.weight(1f).asTallAsPrimary())
            PrimaryButton("Move", { place(false) }, Modifier.weight(1f), enabled = day != state.date || mealId != null)
        }
    }
    if (picking) DayPicker(day, "Choose day", { picking = false }) {
        picking = false
        day = it
    }
}
