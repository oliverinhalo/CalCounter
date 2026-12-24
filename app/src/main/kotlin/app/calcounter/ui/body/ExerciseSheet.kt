package app.calcounter.ui.body

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.calcounter.data.db.ExerciseEntity
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.data.settings.Settings
import app.calcounter.domain.Amounts
import app.calcounter.domain.Exercise
import app.calcounter.ui.components.BottomSheet
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.NameAndDetail
import app.calcounter.ui.components.NumberField
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.SideBySide
import app.calcounter.ui.components.SwitchRow
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.energy
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import app.calcounter.ui.value
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun ExerciseSheet(date: LocalDate, exercise: ExerciseEntity?, weightKg: Double?, actions: BodyActions, onDismiss: () -> Unit) = BottomSheet(onDismiss, scrolls = false) {
    if (exercise?.source != null) {
        RecordedExercise(exercise)
    } else {
        ExerciseForm(date, exercise, weightKg, onDelete = exercise?.let { { onDismiss(); actions.deleteExercise(it) } }) { onDismiss(); actions.saveExercise(it) }
    }
}

@Composable
fun ExercisesSheet(
    title: String, exercises: List<ExerciseEntity>, settings: Settings, onCounts: (Boolean) -> Unit, onOpen: (ExerciseEntity) -> Unit, onAdd: () -> Unit, onDismiss: () -> Unit,
) = BottomSheet(onDismiss) { ExerciseList(title, exercises, settings, onCounts, onOpen, onAdd) }

@Composable
fun ExerciseList(title: String, exercises: List<ExerciseEntity>, settings: Settings, onCounts: (Boolean) -> Unit, onOpen: (ExerciseEntity) -> Unit, onAdd: () -> Unit) = Column(Modifier.fillMaxWidth()) {
    Text(title, Modifier.padding(horizontal = Gutter, vertical = 6.dp), style = MaterialTheme.typography.titleLarge)
    exercises.forEach { exercise ->
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = "Open", role = Role.Button) { onOpen(exercise) }.heightIn(min = 52.dp).padding(horizontal = Gutter, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NameAndDetail(exercise.kind.label, "${exercise.minutes} min${exercise.source?.let { ", $it" }.orEmpty()}", Modifier.weight(1f))
            Text(energy(exercise.kcal), Modifier.padding(start = 12.dp), style = Figures.Tiny, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    ExerciseCountsSwitch(settings, onCounts)
    PrimaryButton("Add exercise", onAdd, Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = 12.dp))
}

@Composable
fun ExerciseForm(date: LocalDate, exercise: ExerciseEntity?, weightKg: Double?, onDelete: (() -> Unit)?, onSave: (ExerciseEntity) -> Unit) {
    val unit = LocalEnergyUnit.current
    var kind by rememberSaveable { mutableStateOf(exercise?.kind ?: Exercise.Walking) }
    var showsAll by rememberSaveable { mutableStateOf(!kind.isCommon) }
    var minutes by rememberSaveable { mutableStateOf("${exercise?.minutes ?: 30}") }
    // Follows the kind and the time until somebody types what they know better.
    var typedEnergy by rememberSaveable { mutableStateOf(exercise?.let { unit.typed(it.kcal) }) }
    // A second tap before the sheet is gone must not log it twice.
    var saved by remember { mutableStateOf(false) }
    val time = Amounts.parse(minutes)?.takeIf { it in 1.0..MOST_MINUTES }
    val estimate = time?.let { kind.extraKcal(it, weightKg ?: Exercise.KG_WHEN_UNKNOWN) }
    val energy = typedEnergy ?: estimate?.let(unit::typed).orEmpty()
    val kcal = Amounts.parse(energy)?.let { it / unit.value(1.0) }?.takeIf { it <= MOST_KCAL }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Text(if (exercise == null) "Add exercise" else "Change exercise", Modifier.padding(horizontal = Gutter).padding(top = 6.dp), style = MaterialTheme.typography.titleLarge)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
            FlowRow(Modifier.padding(horizontal = Gutter).selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Exercise.entries.filter { showsAll || it.isCommon }.forEach { option -> ChoiceChip(option.label, option == kind, { kind = option; typedEnergy = null }) }
                if (!showsAll) TextAction("More", { showsAll = true })
            }
            SideBySide(
                { NumberField(minutes, { minutes = it; typedEnergy = null }, "How long", it.padding(start = Gutter), "min", isError = minutes.isNotBlank() && time == null) },
                { NumberField(energy, { typedEnergy = it }, "Energy", it.padding(end = Gutter), unit.label, isError = energy.isNotBlank() && kcal == null, imeAction = ImeAction.Done) },
            )
            Text(
                if (weightKg == null) "Worked out for someone of 75 kg. Log your weight to make it yours." else "Worked out for your weight. Type over it if you know better.",
                Modifier.padding(horizontal = Gutter), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        PrimaryButton(
            if (exercise == null) "Add exercise" else "Save exercise", {
                if (time != null && kcal != null && !saved) {
                    saved = true
                    onSave(ExerciseEntity(exercise?.id ?: 0, date.toEpochDay(), kind, time.roundToInt(), kcal, exercise?.startedAt ?: System.currentTimeMillis()))
                }
            },
            Modifier.fillMaxWidth().padding(horizontal = Gutter), enabled = time != null && kcal != null,
        )
        if (onDelete != null) TextAction("Remove from diary", onDelete, Modifier.fillMaxWidth().padding(horizontal = Gutter), colour = MaterialTheme.colorScheme.error)
    }
}

private fun EnergyUnit.typed(kcal: Double) = "${value(kcal).roundToInt()}"

@Composable
fun RecordedExercise(exercise: ExerciseEntity) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    Text(exercise.kind.label, Modifier.padding(horizontal = Gutter).padding(top = 6.dp), style = MaterialTheme.typography.titleLarge)
    Text(
        "${exercise.minutes} minutes, ${energy(exercise.kcal)}. Recorded by ${exercise.source}, so change it there if it isn't right.",
        Modifier.padding(horizontal = Gutter), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun ExerciseCountsSwitch(settings: Settings, onChange: (Boolean) -> Unit) = SwitchRow(
    "Add exercise to my goal", settings.exerciseCounts, onChange,
    body = when {
        !settings.goalIncludesExercise -> "Burn ${energy(300.0)}, eat ${energy(300.0)} more that day. Only for a goal that doesn't count how active you are."
        settings.exerciseCounts -> "Your goal already includes your exercise, so it now counts twice. Work it out again under Daily goals."
        else -> "Leave this off: your goal already includes your exercise."
    },
)

private const val MOST_MINUTES = 1_440.0
private const val MOST_KCAL = 10_000
