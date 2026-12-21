package app.calcounter.ui.food

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.domain.Amounts
import app.calcounter.domain.Nutrients
import app.calcounter.ui.components.AppBar
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.NumberField
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.SecondaryButton
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class FoodEditorViewModel(private val app: AppContainer, private val saved: SavedStateHandle, initial: FoodDraft, foodKey: String?) : ViewModel() {
    /** Mirrored into saved state so a half-typed label survives the app being closed in the background. */
    var draft: FoodDraft by mutableStateOf(saved.get<String>(DRAFT)?.let { Json.decodeFromString(it) } ?: initial)
        private set

    init {
        if (foodKey != null && !saved.contains(DRAFT)) viewModelScope.launch {
            app.foods.get(foodKey)?.let { food ->
                val loaded = FoodDraft.of(food)
                // Shipped lab data stays as it is; changing it makes a separate food of the user's own.
                update(if (foodKey.startsWith(FoodCatalog.STAPLE)) loaded.copy(key = null) else loaded)
            }
        }
    }

    fun update(draft: FoodDraft) {
        this.draft = draft
        saved[DRAFT] = Json.encodeToString(draft)
    }

    fun save(then: (String) -> Unit) {
        val food = draft.toFood() ?: return
        viewModelScope.launch {
            app.foods.save(food)
            then(food.key)
        }
    }

    fun delete(key: String, then: () -> Unit) {
        viewModelScope.launch {
            val food = app.foods.get(key)
            app.foods.deleteOwn(key)
            app.foods.setFavourite(key, false)
            if (food != null) app.messages.show("Deleted ${food.name}", "Undo") { app.foods.save(food) }
            then()
        }
    }

    private companion object {
        const val DRAFT = "draft"
    }
}

@Composable
fun FoodEditorScreen(viewModel: FoodEditorViewModel, onBack: () -> Unit, onScanLabel: () -> Unit, onSaved: (String) -> Unit, onDeleted: () -> Unit) {
    val draft = viewModel.draft
    FoodEditorContent(
        draft, viewModel::update, onBack, onScanLabel,
        onSave = { viewModel.save(onSaved) },
        onDelete = draft.key?.takeIf { it.startsWith("own:") }?.let { key -> { viewModel.delete(key, onDeleted) } },
    )
}

@Composable
fun FoodEditorContent(
    draft: FoodDraft, onChange: (FoodDraft) -> Unit, onBack: () -> Unit, onScanLabel: () -> Unit, onSave: () -> Unit, onDelete: (() -> Unit)?,
) {
    val unit = if (draft.isLiquid) "ml" else "g"
    Column(Modifier.fillMaxSize().imePadding()) {
        AppBar(if (draft.key == null) "New food" else "Edit food", onBack) {
            if (onDelete != null) IconAction(R.drawable.ic_delete, "Delete this food", onDelete)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Gutter).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (draft.kcal.isEmpty() && draft.protein.isEmpty()) {
                SecondaryButton("Read it from the label", onScanLabel, Modifier.fillMaxWidth(), icon = R.drawable.ic_document_scanner)
            }
            TextLine(draft.name, "Name", { onChange(draft.copy(name = it)) })
            TextLine(draft.brand, "Brand (optional)", { onChange(draft.copy(brand = it)) })
            Text("Nutrition", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
            Choice(listOf("Per 100 $unit", "Per serving"), draft.basis.ordinal) { onChange(draft.copy(basis = Basis.entries[it])) }
            Choice(listOf("Weighed in g", "Measured in ml"), if (draft.isLiquid) 1 else 0) { onChange(draft.copy(isLiquid = it == 1)) }
            if (draft.basis == Basis.PerServing) {
                NumberField(draft.servingGrams, { onChange(draft.copy(servingGrams = it)) }, "Serving size", Modifier.fillMaxWidth(), suffix = unit)
            }
            // Same order as the table on a UK pack, so it can be copied straight down.
            Energy(draft, onChange)
            SideBySide(
                { NumberField(draft.fat, { onChange(draft.copy(fat = it)) }, "Fat", it, "g") },
                { NumberField(draft.saturates, { onChange(draft.copy(saturates = it)) }, "of which saturates", it, "g") },
            )
            SideBySide(
                { NumberField(draft.carbs, { onChange(draft.copy(carbs = it)) }, "Carbohydrate", it, "g") },
                { NumberField(draft.sugar, { onChange(draft.copy(sugar = it)) }, "of which sugars", it, "g") },
            )
            SideBySide(
                { NumberField(draft.fibre, { onChange(draft.copy(fibre = it)) }, "Fibre", it, "g") },
                { NumberField(draft.protein, { onChange(draft.copy(protein = it)) }, "Protein", it, "g") },
            )
            SideBySide(
                { NumberField(draft.salt, { onChange(draft.copy(salt = it)) }, "Salt", it, "g") },
                { NumberField(draft.packGrams, { onChange(draft.copy(packGrams = it)) }, "Whole pack", it, unit) },
            )
            if (draft.basis == Basis.Per100) {
                NumberField(draft.servingGrams, { onChange(draft.copy(servingGrams = it)) }, "Serving size (optional)", Modifier.fillMaxWidth(), suffix = unit, imeAction = ImeAction.Done)
            }
            if (draft.barcode.isNotEmpty()) {
                Text("Barcode ${draft.barcode}. Scanning it will find this food.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val started = draft.kcal.isNotEmpty() || draft.name.isNotEmpty()
            (draft.problem?.takeIf { started } ?: draft.warning)?.let { message ->
                Row(
                    Modifier.padding(horizontal = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                ) {
                    AppIcon(R.drawable.ic_info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                }
            }
            PrimaryButton("Save food", onSave, Modifier.fillMaxWidth(), enabled = draft.problem == null)
        }
    }
}

/** Shows the kJ equivalent under the box, so it can be checked against the pack. */
@Composable
private fun Energy(draft: FoodDraft, onChange: (FoodDraft) -> Unit) {
    val kcal = Amounts.parse(draft.kcal)
    NumberField(
        draft.kcal, { onChange(draft.copy(kcal = it)) }, "Energy", Modifier.fillMaxWidth(), "kcal",
        supporting = kcal?.let { "${Amounts.wholeNumber(it * Nutrients.KJ_PER_KCAL)} kJ" } ?: "Use the kcal figure, not kJ",
    )
}

@Composable
private fun SideBySide(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        first(Modifier.weight(1f))
        second(Modifier.weight(1f))
    }
}

@Composable
private fun TextLine(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, shape = MaterialTheme.shapes.small,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
    )
}

@Composable
fun Choice(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(index == selected, { onSelect(index) }, SegmentedButtonDefaults.itemShape(index, options.size), icon = {}) { Text(option, maxLines = 1) }
        }
    }
}
