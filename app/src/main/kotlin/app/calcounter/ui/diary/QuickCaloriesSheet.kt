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
import app.calcounter.data.KnownCalories
import app.calcounter.data.QuickCalories
import app.calcounter.data.having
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

@Composable
fun QuickCaloriesSheet(onDismiss: () -> Unit, start: KnownCalories, action: String = "Add calories", onDelete: (() -> Unit)? = null, onSave: (KnownCalories) -> Unit) = BottomSheet(onDismiss) {
    val unit = LocalEnergyUnit.current
    val energyField = remember { FocusRequester() }
    LaunchedEffect(Unit) { energyField.requestFocus() }
    QuickCaloriesForm(start, unit, Modifier.focusRequester(energyField), action, onDelete, onSave = onSave)
}

@Composable
fun QuickCaloriesForm(start: KnownCalories, unit: EnergyUnit, energyField: Modifier = Modifier, action: String = "Add calories", onDelete: (() -> Unit)? = null, justEnergy: Boolean = false, onSave: (KnownCalories) -> Unit) {
    fun shown(value: Double) = if (value <= 0) "" else if (start.isRestGuessed) Amounts.nutrient(value) else Amounts.format(value)
    var title by rememberSaveable { mutableStateOf(start.name.takeIf { it != QuickCalories.DEFAULT_NAME }.orEmpty()) }
    var energy by rememberSaveable { mutableStateOf(shown(Math.round(unit.value(start.nutrients.kcal)).toDouble())) }
    var protein by rememberSaveable { mutableStateOf(shown(start.nutrients.protein)) }
    var carbs by rememberSaveable { mutableStateOf(shown(start.nutrients.carbs)) }
    var fat by rememberSaveable { mutableStateOf(shown(start.nutrients.fat)) }
    var isRestGuessed by rememberSaveable { mutableStateOf(start.isRestGuessed) }
    val kcal = kcalIn(energy, unit)
    val changeEnergy = { typed: String ->
        energy = typed
        if (isRestGuessed) kcalIn(typed, unit)?.let(start.nutrients::having)?.let { guess ->
            protein = shown(guess.protein)
            carbs = shown(guess.carbs)
            fat = shown(guess.fat)
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter), Arrangement.spacedBy(12.dp)) {
        Text("Quick calories", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleLarge)
        if (!justEnergy) Text(
            if (isRestGuessed) "Protein, carbs and fat are guessed from a typical dish." else "When you only know the number, such as from a menu.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NumberField(energy, changeEnergy, "Energy", energyField.fillMaxWidth(), unit.label, isError = energy.isNotEmpty() && kcal == null)
        AppField(title, { title = it }, "What was it? (optional)", Modifier.fillMaxWidth())
        if (!justEnergy) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(protein, { protein = it; isRestGuessed = false }, "Protein", Modifier.weight(1f), "g")
            NumberField(carbs, { carbs = it; isRestGuessed = false }, "Carbs", Modifier.weight(1f), "g")
            NumberField(fat, { fat = it; isRestGuessed = false }, "Fat", Modifier.weight(1f), "g", imeAction = ImeAction.Done)
        }
        fun grams(text: String) = Amounts.parse(text) ?: 0.0
        PrimaryButton(action, { kcal?.let { onSave(KnownCalories(title.trim(), Nutrients(it, grams(protein), grams(carbs), grams(fat)), isRestGuessed)) } }, Modifier.fillMaxWidth(), enabled = kcal != null)
        if (onDelete != null) TextAction("Remove from diary", onDelete, Modifier.fillMaxWidth(), colour = MaterialTheme.colorScheme.error)
    }
}

private fun kcalIn(typed: String, unit: EnergyUnit): Double? = Amounts.parse(typed)?.let { it / unit.value(1.0) }?.takeIf { it > 0 && it <= MOST_KCAL }

private const val MOST_KCAL = 20_000
