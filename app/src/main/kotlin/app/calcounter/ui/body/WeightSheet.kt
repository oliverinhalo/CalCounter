package app.calcounter.ui.body

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.calcounter.domain.Amounts
import app.calcounter.domain.WeightUnit
import app.calcounter.ui.components.BottomSheet
import app.calcounter.ui.components.FigureField
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.Menu
import app.calcounter.ui.components.MenuItem
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.RulerDial
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.theme.LocalLook

/** A weight being typed, in one box or, for stones, in two. The text stays as typed; [kg] is what it means. */
@Stable
class WeightTyping(val unit: WeightUnit, stones: String, rest: String) {
    var stones by mutableStateOf(stones)
    var rest by mutableStateOf(rest)

    /** Null while there is no weight a grown person could have. */
    val kg: Double? get() {
        val typed = if (rest.isBlank() || rest.trim() == "0") 0.0 else Amounts.parse(rest) ?: return null
        val whole = if (unit != WeightUnit.Stones) 0 else if (stones.isBlank()) 0 else stones.trim().toIntOrNull() ?: return null
        if (unit == WeightUnit.Stones && typed >= WeightUnit.POUNDS_PER_STONE) return null
        return unit.toKg(whole * WeightUnit.POUNDS_PER_STONE + typed).takeIf { it in POSSIBLE_KG }
    }
    val isWrong: Boolean get() = kg == null && (if (unit == WeightUnit.Stones) stones.length >= 2 else rest.length >= 3)

    fun set(kg: Double) {
        if (unit == WeightUnit.Stones) {
            val (whole, pounds) = WeightUnit.stones(kg)
            stones = "$whole"
            rest = Amounts.format(pounds)
        } else {
            rest = unit.figure(kg)
        }
    }

    companion object {
        val POSSIBLE_KG = 30.0..300.0

        fun of(unit: WeightUnit, kg: Double?) = WeightTyping(unit, "", "").apply { if (kg != null) set(kg) }
    }
}

/** Starts anew with [kg] when the unit changes. */
@Composable
fun rememberWeightTyping(unit: WeightUnit, kg: Double?): WeightTyping {
    var known by rememberSaveable { mutableStateOf(kg) }
    val typing = rememberSaveable(unit, saver = listSaver({ listOf(it.stones, it.rest) }, { WeightTyping(unit, it[0], it[1]) })) { WeightTyping.of(unit, known) }
    SideEffect { typing.kg?.let { known = it } }
    return typing
}

/**
 * Logs the weight of one day.
 *
 * @param start what to begin with: the weight of that day, or else the latest before it.
 * @param onDelete null when nothing has been logged for the day yet.
 */
@Composable
fun WeightSheet(title: String, start: Double?, unit: WeightUnit, onUnit: (WeightUnit) -> Unit, onDismiss: () -> Unit, action: String = "Save weight", note: String? = null, onDelete: (() -> Unit)? = null, deleteLabel: String = "Remove this weigh-in", onSave: (Double) -> Unit) =
    BottomSheet(onDismiss) { WeightForm(title, start, unit, onUnit, action, note, onDelete, deleteLabel, onSave) }

@Composable
fun WeightForm(title: String, start: Double?, unit: WeightUnit, onUnit: (WeightUnit) -> Unit, action: String = "Save weight", note: String? = null, onDelete: (() -> Unit)? = null, deleteLabel: String = "Remove this weigh-in", onSave: (Double) -> Unit) {
    val typing = rememberWeightTyping(unit, start)
    val kg = typing.kg
    val figure = remember { FocusRequester() }
    // Yesterday's weight is only a turn of the dial away; without one, or without a dial, it has to be typed.
    val mustType = start == null || LocalLook.current.isMinimal
    LaunchedEffect(Unit) { if (mustType) figure.requestFocus() }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Text(title, Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = 6.dp), style = MaterialTheme.typography.titleLarge)
        Row(Modifier.padding(horizontal = Gutter), Arrangement.spacedBy(8.dp)) {
            if (unit == WeightUnit.Stones) {
                FigureField(typing.stones, { typing.stones = it }, "Stones", Modifier.alignByBaseline().focusRequester(figure))
                Unit("st", onUnit, Modifier.alignByBaseline())
                FigureField(typing.rest, { typing.rest = it }, "Pounds", Modifier.alignByBaseline())
                Unit("lb", onUnit, Modifier.alignByBaseline())
            } else {
                FigureField(typing.rest, { typing.rest = it }, "Weight in ${if (unit == WeightUnit.Pounds) "pounds" else "kilograms"}", Modifier.alignByBaseline().focusRequester(figure))
                Unit(unit.label, onUnit, Modifier.alignByBaseline())
            }
        }
        if (!LocalLook.current.isMinimal) {
            RulerDial(
                value = unit.value(kg ?: start ?: USUAL_KG), step = if (unit == WeightUnit.Kilograms) 0.1 else 0.2, max = unit.value(WeightTyping.POSSIBLE_KG.endInclusive),
                description = "Weight", valueText = kg?.let(unit::text).orEmpty(), onChange = { typing.set(unit.toKg(it)) },
            )
        }
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        if (typing.isWrong) Text("That doesn't look like a weight in ${unit.label}.", Modifier.padding(horizontal = Gutter), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        else if (note != null) Text(note, Modifier.fillMaxWidth().padding(horizontal = Gutter), style = MaterialTheme.typography.bodyMedium, color = muted)
        PrimaryButton(action, { kg?.let(onSave) }, Modifier.fillMaxWidth().padding(horizontal = Gutter), enabled = kg != null)
        if (onDelete != null) TextAction(deleteLabel, onDelete, Modifier.fillMaxWidth().padding(horizontal = Gutter), colour = MaterialTheme.colorScheme.error)
    }
}

/** Says the unit, and lets it be changed. */
@Composable
private fun Unit(text: String, onUnit: (WeightUnit) -> Unit, modifier: Modifier) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        Text(
            text, Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = "Change unit", role = Role.Button) { menu = true }.padding(horizontal = 4.dp, vertical = 10.dp),
            style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary,
        )
        Menu(menu, { menu = false }) { WeightUnit.entries.forEach { option -> MenuItem(option.label, { menu = false; onUnit(option) }) } }
    }
}

private const val USUAL_KG = 70.0
