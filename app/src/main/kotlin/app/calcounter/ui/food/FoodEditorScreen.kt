package app.calcounter.ui.food

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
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
import app.calcounter.ui.components.Detail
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
    var asksDetails by rememberSaveable { mutableStateOf(false) }
    var asksSizes by rememberSaveable { mutableStateOf(false) }
    // Emptying the last of these fields must not take it away.
    LaunchedEffect(draft.hasDetails, draft.hasSizes) {
        asksDetails = asksDetails || draft.hasDetails
        asksSizes = asksSizes || draft.hasSizes
    }
    Text("Nutrition", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    Choice(listOf("Per 100 g", "Per 100 ml", "Per serving"), if (draft.basis == Basis.PerServing) 2 else if (draft.isLiquid) 1 else 0) {
        onChange(if (it == 2) draft.copy(basis = Basis.PerServing) else draft.copy(basis = Basis.Per100, isLiquid = it == 1))
    }
    if (draft.basis == Basis.PerServing) SideBySide(
        { NumberField(draft.servingGrams, { onChange(draft.copy(servingGrams = it)) }, "Serving size", it, unit) },
        { Choice(listOf("g", "ml"), if (draft.isLiquid) 1 else 0, it) { chosen -> onChange(draft.copy(isLiquid = chosen == 1)) } },
    )
    Energy(draft, onChange)
    val fat = @Composable { modifier: Modifier -> NumberField(draft.fat, { onChange(draft.copy(fat = it)) }, "Fat", modifier, "g") }
    val carbs = @Composable { modifier: Modifier -> NumberField(draft.carbs, { onChange(draft.copy(carbs = it)) }, "Carbs", modifier, "g") }
    val protein = @Composable { modifier: Modifier -> NumberField(draft.protein, { onChange(draft.copy(protein = it)) }, "Protein", modifier, "g") }
    if (asksDetails || draft.hasDetails) {
        // Same order as the table on a UK pack, so it can be copied straight down.
        SideBySide(fat, { NumberField(draft.saturates, { onChange(draft.copy(saturates = it)) }, "of which saturates", it, "g") })
        SideBySide(carbs, { NumberField(draft.sugar, { onChange(draft.copy(sugar = it)) }, "of which sugars", it, "g") })
        SideBySide({ NumberField(draft.fibre, { onChange(draft.copy(fibre = it)) }, "Fibre", it, "g") }, protein)
        NumberField(draft.salt, { onChange(draft.copy(salt = it)) }, "Salt", Modifier.fillMaxWidth(), "g")
    } else {
        SideBySide(fat, carbs, protein)
        MoreFields("Add saturates, sugars, fibre and salt") { asksDetails = true }
    }
    val pack = @Composable { modifier: Modifier -> NumberField(draft.packGrams, { onChange(draft.copy(packGrams = it)) }, "Whole pack", modifier, unit, imeAction = ImeAction.Done) }
    when {
        !asksSizes && !draft.hasSizes -> MoreFields(if (draft.basis == Basis.Per100) "Add the size of a serving or pack" else "Add the size of the pack") { asksSizes = true }
        draft.basis == Basis.Per100 -> SideBySide({ NumberField(draft.servingGrams, { onChange(draft.copy(servingGrams = it)) }, "One serving", it, unit) }, pack)
        else -> pack(Modifier.fillMaxWidth())
    }
    if (draft.barcode.isNotEmpty()) {
        Text("Barcode ${draft.barcode}. Scanning it will find this food.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MoreFields(text: String, onOpen: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onOpen).heightIn(min = 44.dp).padding(horizontal = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    AppIcon(R.drawable.ic_add, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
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
                Detail(message, colour = LocalContentColor.current)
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
