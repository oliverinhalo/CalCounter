package app.calcounter.ui.body

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.calcounter.domain.Amounts
import app.calcounter.ui.components.BottomSheet
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.NumberField
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.SideBySide

/** @property glassMl what one tap in the diary adds. */
data class WaterPlan(val drunkMl: Int, val goalMl: Int, val glassMl: Int)

@Composable
fun WaterSheet(title: String, plan: WaterPlan, onDismiss: () -> Unit, onSave: (WaterPlan) -> Unit) = BottomSheet(onDismiss) { WaterForm(title, plan, onSave) }

@Composable
fun WaterForm(title: String, plan: WaterPlan, onSave: (WaterPlan) -> Unit) {
    var drunk by rememberSaveable { mutableStateOf("${plan.drunkMl}") }
    var goal by rememberSaveable { mutableStateOf("${plan.goalMl}") }
    var glass by rememberSaveable { mutableIntStateOf(plan.glassMl) }
    val drunkMl = if (drunk.isBlank() || drunk.trim() == "0") 0 else Amounts.parse(drunk)?.toInt()?.takeIf { it <= MOST_ML }
    val goalMl = Amounts.parse(goal)?.toInt()?.takeIf { it in 250..MOST_ML }
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter), Arrangement.spacedBy(12.dp)) {
        Text(title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleLarge)
        SideBySide(
            { NumberField(drunk, { drunk = it }, "Drunk so far", it, "ml", isError = drunkMl == null) },
            { NumberField(goal, { goal = it }, "Daily goal", it, "ml", isError = goalMl == null, imeAction = ImeAction.Done) },
        )
        Text("One tap adds", style = MaterialTheme.typography.titleSmall)
        FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            // A size set elsewhere, such as in a restored backup, stays on offer.
            (Glasses.keys + plan.glassMl).sorted().forEach { ml -> ChoiceChip("$ml ml", ml == glass, { glass = ml }, detail = Glasses[ml]) }
        }
        Text("The NHS advises six to eight cups or glasses of fluid a day. Milk, tea and coffee count as well.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PrimaryButton("Save water", { if (drunkMl != null && goalMl != null) onSave(WaterPlan(drunkMl, goalMl, glass)) }, Modifier.fillMaxWidth(), enabled = drunkMl != null && goalMl != null)
    }
}

private val Glasses = mapOf(150 to "Small cup", 200 to "Cup", 250 to "Glass", 330 to "Can", 500 to "Bottle", 750 to "Large bottle")
private const val MOST_ML = 20_000
