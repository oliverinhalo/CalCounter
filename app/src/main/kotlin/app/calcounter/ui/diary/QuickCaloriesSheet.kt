package app.calcounter.ui.diary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.calcounter.data.QuickCalories
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.domain.Amounts
import app.calcounter.domain.Nutrients
import app.calcounter.ui.components.AppField
import app.calcounter.ui.components.BottomSheet
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.NumberField
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.theme.LocalEnergyUnit
import app.calcounter.ui.value

/**
 * Logs calories without looking for a food.
 *
 * @param nutrients what to start with: the same as before, or the entry being changed.
 * @param action what the button says.
 */
@Composable
fun QuickCaloriesSheet(onDismiss: () -> Unit, name: String = "", nutrients: Nutrients? = null, action: String = "Add calories", onDelete: (() -> Unit)? = null, onSave: (String, Nutrients) -> Unit) = BottomSheet(onDismiss) {
    val unit = LocalEnergyUnit.current
    val start = remember { FocusRequester() }
    LaunchedEffect(Unit) { start.requestFocus() }
    QuickCaloriesForm(name, nutrients, unit, Modifier.focusRequester(start), action, onDelete, onSave = onSave)
}

@Composable
fun QuickCaloriesForm(name: String, nutrients: Nutrients?, unit: EnergyUnit, energyField: Modifier = Modifier, action: String = "Add calories", onDelete: (() -> Unit)? = null, justEnergy: Boolean = false, onSave: (String, Nutrients) -> Unit) {
    fun shown(value: Double?) = value?.takeIf { it > 0 }?.let(Amounts::format).orEmpty()
    var title by rememberSaveable { mutableStateOf(name.takeIf { it != QuickCalories.DEFAULT_NAME }.orEmpty()) }
    var energy by rememberSaveable { mutableStateOf(shown(nutrients?.let { Math.round(unit.value(it.kcal)).toDouble() })) }
    var protein by rememberSaveable { mutableStateOf(shown(nutrients?.protein)) }
    var carbs by rememberSaveable { mutableStateOf(shown(nutrients?.carbs)) }
    var fat by rememberSaveable { mutableStateOf(shown(nutrients?.fat)) }
    val kcal = Amounts.parse(energy)?.let { it / unit.value(1.0) }?.takeIf { it > 0 && it <= MOST_KCAL }
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter), Arrangement.spacedBy(12.dp)) {
        Text("Quick calories", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleLarge)
        if (!justEnergy) Text("When you only know the number, such as from a menu.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        NumberField(energy, { energy = it }, "Energy", energyField.fillMaxWidth(), unit.label, isError = energy.isNotEmpty() && kcal == null)
        AppField(title, { title = it }, "What was it? (optional)", Modifier.fillMaxWidth())
        if (!justEnergy) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(protein, { protein = it }, "Protein", Modifier.weight(1f), "g")
            NumberField(carbs, { carbs = it }, "Carbs", Modifier.weight(1f), "g")
            NumberField(fat, { fat = it }, "Fat", Modifier.weight(1f), "g", imeAction = ImeAction.Done)
        }
        fun grams(text: String) = Amounts.parse(text) ?: 0.0
        PrimaryButton(action, { kcal?.let { onSave(title.trim(), Nutrients(it, grams(protein), grams(carbs), grams(fat))) } }, Modifier.fillMaxWidth(), enabled = kcal != null)
        if (onDelete != null) TextAction("Remove from diary", onDelete, Modifier.fillMaxWidth(), colour = MaterialTheme.colorScheme.error)
    }
}

private const val MOST_KCAL = 20_000
