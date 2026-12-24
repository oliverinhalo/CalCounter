package app.calcounter.ui.body

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.calcounter.R
import app.calcounter.domain.Amounts
import app.calcounter.ui.components.BottomSheet
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.FoldedRow
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.NumberField
import app.calcounter.ui.components.PictureTile
import app.calcounter.ui.components.Plate
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.SideBySide
import app.calcounter.ui.components.TileGrid
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalLook

/** @property glassMl what the "+" in the diary adds. */
data class WaterPlan(val drunkMl: Int, val goalMl: Int, val glassMl: Int) {
    val share: Float get() = drunkMl.toFloat() / goalMl.coerceAtLeast(1)
}

private enum class Vessel(val label: String, val ml: Int, @DrawableRes val drawing: Int) {
    SmallCup("Small cup", 150, R.drawable.water_smallcup),
    Mug("Mug", 200, R.drawable.water_mug),
    Glass("Glass", 250, R.drawable.water_glass),
    Can("Can", 330, R.drawable.water_can),
    Bottle("Bottle", 500, R.drawable.water_bottle),
    LargeBottle("Large bottle", 750, R.drawable.water_largebottle),
}

@Composable
fun WaterSheet(title: String, plan: WaterPlan, onDismiss: () -> Unit, onAdd: (Int) -> Unit, onSave: (WaterPlan) -> Unit) =
    BottomSheet(onDismiss) { WaterForm(title, plan, onAdd, onSave) }

@Composable
fun WaterForm(title: String, plan: WaterPlan, onAdd: (Int) -> Unit, onSave: (WaterPlan) -> Unit) {
    // A second tap before the sheet is gone must not add it twice.
    var isAdded by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val addOnce = { ml: Int ->
        if (!isAdded) {
            isAdded = true
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            onAdd(ml)
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = Gutter, vertical = 6.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            if (!LocalLook.current.isMinimal) WaterGlass(plan.share, size = 76.dp)
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text("${ml(plan.drunkMl)} ml", Modifier.padding(top = 4.dp), style = Figures.Medium)
                Text("of ${ml(plan.goalMl)} ml", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("Tap what you drank", Modifier.padding(start = Gutter, end = Gutter, top = 14.dp, bottom = 10.dp), style = MaterialTheme.typography.titleSmall)
        TileGrid(Vessel.entries, Modifier.padding(horizontal = Gutter)) { vessel, modifier ->
            PictureTile(vessel.label, { addOnce(vessel.ml) }, modifier, "${vessel.ml} ml") {
                Plate(size = 56.dp) { Image(painterResource(vessel.drawing), null, Modifier.fillMaxSize(0.72f)) }
            }
        }
        FoldedRow("Change total or goal", "“+” in the diary adds ${plan.glassMl} ml") { WaterNumbers(plan, onSave) }
    }
}

@Composable
private fun WaterNumbers(plan: WaterPlan, onSave: (WaterPlan) -> Unit) {
    var drunk by rememberSaveable { mutableStateOf("${plan.drunkMl}") }
    var goal by rememberSaveable { mutableStateOf("${plan.goalMl}") }
    var glass by rememberSaveable { mutableIntStateOf(plan.glassMl) }
    val drunkMl = if (drunk.isBlank() || drunk.trim() == "0") 0 else Amounts.parse(drunk)?.toInt()?.takeIf { it <= MOST_ML }
    val goalMl = Amounts.parse(goal)?.toInt()?.takeIf { it in 250..MOST_ML }
    SideBySide(
        { NumberField(drunk, { drunk = it }, "Drunk so far", it, "ml", isError = drunkMl == null) },
        { NumberField(goal, { goal = it }, "Daily goal", it, "ml", isError = goalMl == null, imeAction = ImeAction.Done) },
    )
    Text("“+” in the diary adds", style = MaterialTheme.typography.titleSmall)
    FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        // A size set elsewhere, such as in a restored backup, stays on offer.
        (Vessel.entries.map { it.ml } + plan.glassMl).distinct().sorted().forEach { ml -> ChoiceChip("$ml ml", ml == glass, { glass = ml }) }
    }
    PrimaryButton("Save water", { if (drunkMl != null && goalMl != null) onSave(WaterPlan(drunkMl, goalMl, glass)) }, Modifier.fillMaxWidth(), enabled = drunkMl != null && goalMl != null)
}

internal fun ml(amount: Int) = Amounts.wholeNumber(amount.toDouble())

private const val MOST_ML = 20_000
