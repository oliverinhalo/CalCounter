package app.calcounter.ui.food

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.domain.Amounts
import app.calcounter.domain.Food
import app.calcounter.domain.Nutrients
import app.calcounter.ui.components.AppField
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.Choice
import app.calcounter.ui.components.FormCard
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.NumberField
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.SideBySide
import app.calcounter.ui.components.SwitchRow
import app.calcounter.ui.foods
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class FoodEditorViewModel(private val app: AppContainer, private val saved: SavedStateHandle, initial: FoodDraft, foodKey: String?) : ViewModel(app.screenScope()) {
    /** Mirrored into saved state, so that a half-typed label survives the app being closed in the background. */
    var draft: FoodDraft by mutableStateOf(saved.get<String>(TYPED)?.let { Json.decodeFromString(it) } ?: initial)
        private set

    /** Null for a food that isn't the user's own yet. */
    private var stored by mutableStateOf<FoodDraft?>(null)
    private var timesLogged by mutableIntStateOf(0)

    /** Null while there is nothing to correct. */
    val diaryCorrection: DiaryCorrection? get() = DiaryCorrection(timesLogged, alsoCorrectDiary).takeIf { timesLogged > 0 && draft != stored }

    var alsoCorrectDiary: Boolean by mutableStateOf(saved[ALSO_DIARY] ?: false)
        private set

    /** Makes a second tap do nothing. */
    private var isClosing = false

    init {
        val key = initial.key ?: foodKey
        if (key != null) viewModelScope.launch {
            val food = FoodDraft.of(app.foods.get(key) ?: return@launch)
            if (foodKey != null && !saved.contains(TYPED)) update(food)
            if (food.key == null) return@launch
            stored = food
            timesLogged = app.diary.timesLogged(food.key)
        }
    }

    fun correctDiaryToo(on: Boolean) {
        alsoCorrectDiary = on
        saved[ALSO_DIARY] = on
    }

    fun update(draft: FoodDraft) {
        this.draft = draft
        saved[TYPED] = Json.encodeToString(draft)
    }

    fun save(then: (String) -> Unit) {
        val food = draft.toFood() ?: return
        if (isClosing) return
        isClosing = true
        viewModelScope.launch {
            val correction = diaryCorrection
            app.foods.save(food)
            if (correction?.isOn == true) {
                val before = app.diary.correctAllOf(food.key)
                app.messages.show("Corrected ${foods(before.size)} in your diary", "Undo") { app.diary.updateAll(before) }
            }
            then(food.key)
        }
    }

    fun delete(key: String, then: () -> Unit) {
        if (isClosing) return
        isClosing = true
        viewModelScope.launch {
            val food = app.foods.get(key)
            val wasFavourite = key in app.foods.observeFavouriteKeys().first()
            app.foods.deleteOwn(key)
            app.foods.setFavourite(key, false)
            if (food != null) app.messages.show("Deleted ${food.name}", "Undo") {
                app.foods.save(food)
                app.foods.setFavourite(key, wasFavourite)
            }
            then()
        }
    }

    private companion object {
        /** Different from every argument of the route, because those are in the saved state as well. */
        const val TYPED = "typed"
        const val ALSO_DIARY = "alsoDiary"
    }
}

data class DiaryCorrection(val timesLogged: Int, val isOn: Boolean)

@Composable
fun FoodEditorScreen(viewModel: FoodEditorViewModel, onBack: () -> Unit, onScanLabel: () -> Unit, onSaved: (String) -> Unit, onDeleted: () -> Unit) {
    val draft = viewModel.draft
    FoodEditorContent(
        draft, viewModel::update, onBack, onScanLabel,
        onSave = { viewModel.save(onSaved) },
        onDelete = draft.key?.takeIf { it.startsWith(Food.OWN) }?.let { key -> { viewModel.delete(key, onDeleted) } },
        viewModel.diaryCorrection, viewModel::correctDiaryToo,
    )
}

@Composable
fun FoodEditorContent(
    draft: FoodDraft, onChange: (FoodDraft) -> Unit, onBack: () -> Unit, onScanLabel: () -> Unit, onSave: () -> Unit, onDelete: (() -> Unit)?,
    correction: DiaryCorrection? = null, onCorrectDiary: (Boolean) -> Unit = {},
) {
    Screen(
        if (draft.key == null) "New food" else "Edit food", onBack, Modifier.imePadding(),
        actions = { if (onDelete != null) IconAction(R.drawable.ic_delete, "Delete this food", onDelete) },
        bottom = { SaveFood(draft, onSave) },
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            FormCard {
                if (draft.kcal.isEmpty() && draft.protein.isEmpty()) {
                    SecondaryButton("Read it from the label", onScanLabel, Modifier.fillMaxWidth(), icon = R.drawable.ic_document_scanner)
                }
                AppField(draft.name, { onChange(draft.copy(name = it)) }, "Name", Modifier.fillMaxWidth())
                AppField(draft.brand, { onChange(draft.copy(brand = it)) }, "Brand (optional)", Modifier.fillMaxWidth())
            }
            FormCard { NutritionFields(draft, onChange) }
            if (correction != null) CorrectionCard(correction, onCorrectDiary)
        }
    }
}

@Composable
internal fun CorrectionCard(correction: DiaryCorrection, onChange: (Boolean) -> Unit) = Card {
    val times = if (correction.timesLogged == 1) "once. If this stays off, that entry keeps" else "${correction.timesLogged} times. If this stays off, those entries keep"
    SwitchRow("Correct past days too", correction.isOn, onChange, body = "You logged this $times the old figures.")
}

@Composable
private fun NutritionFields(draft: FoodDraft, onChange: (FoodDraft) -> Unit) {
    val unit = if (draft.isLiquid) "ml" else "g"
    Text("Nutrition", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    Text("Copy these from the label. Energy, fat, carbohydrate and protein are needed. The rest can stay empty.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        { NumberField(draft.packGrams, { onChange(draft.copy(packGrams = it)) }, "Pack size", it, unit) },
    )
    if (draft.basis == Basis.Per100) {
        NumberField(draft.servingGrams, { onChange(draft.copy(servingGrams = it)) }, "Serving size (optional)", Modifier.fillMaxWidth(), suffix = unit, imeAction = ImeAction.Done)
    }
    if (draft.barcode.isNotEmpty()) {
        Text("Barcode ${draft.barcode}. Scanning it will find this food.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SaveFood(draft: FoodDraft, onSave: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = CardMargin, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
        val started = draft.kcal.isNotEmpty() || draft.name.isNotEmpty()
        (draft.firstProblem?.takeIf { started } ?: draft.warning)?.let { message ->
            Row(
                Modifier.padding(horizontal = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                AppIcon(R.drawable.ic_info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(message, style = MaterialTheme.typography.bodyMedium)
            }
        }
        PrimaryButton("Save food", onSave, Modifier.fillMaxWidth(), enabled = draft.firstProblem == null)
    }
}

@Composable
private fun Energy(draft: FoodDraft, onChange: (FoodDraft) -> Unit) {
    val kcal = Amounts.parse(draft.kcal)
    NumberField(
        draft.kcal, { onChange(draft.copy(kcal = it)) }, "Energy", Modifier.fillMaxWidth(), "kcal",
        supporting = kcal?.let { "${Amounts.wholeNumber(it * Nutrients.KJ_PER_KCAL)} kJ" } ?: "Use the kcal figure, not kJ",
    )
}
