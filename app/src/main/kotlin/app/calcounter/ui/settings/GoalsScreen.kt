package app.calcounter.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.calcounter.data.settings.ViewStyle
import app.calcounter.domain.Activity
import app.calcounter.domain.Amounts
import app.calcounter.domain.BodyProfile
import app.calcounter.domain.GoalCalculator
import app.calcounter.domain.Goals
import app.calcounter.domain.Pace
import app.calcounter.domain.Sex
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.FormCard
import app.calcounter.ui.components.NumberField
import app.calcounter.ui.components.PageGutter
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.Choice
import app.calcounter.ui.theme.LocalLook

private val Activity.label
    get() = when (this) {
        Activity.Sedentary -> "Mostly sitting"
        Activity.Light -> "On my feet a bit"
        Activity.Moderate -> "Exercise 3 to 5 days"
        Activity.Active -> "Exercise most days"
        Activity.VeryActive -> "Physical job or twice a day"
    }

private val Pace.label
    get() = when (this) {
        Pace.LoseFaster -> "Lose 0.75 kg a week"
        Pace.Lose -> "Lose 0.5 kg a week"
        Pace.LoseSlowly -> "Lose 0.25 kg a week"
        Pace.Maintain -> "Stay the same"
        Pace.GainSlowly -> "Gain 0.25 kg a week"
        Pace.Gain -> "Gain 0.5 kg a week"
    }

/** Choosing between the full and the minimal view before starting. */
class FirstRun(val view: ViewStyle, val onView: (ViewStyle) -> Unit)

private val KCAL_RANGE = 800..10_000

/**
 * Sets the daily goals, worked out from a few body measurements or typed in.
 *
 * @param firstRun set the first time the app opens, when this is also where its look is chosen.
 */
@Composable
fun GoalsScreen(current: Goals, onBack: (() -> Unit)?, firstRun: FirstRun? = null, onSave: (Goals) -> Unit) {
    val isFirstRun = firstRun != null
    var tab by rememberSaveable { mutableIntStateOf(if (isFirstRun) 0 else 1) }
    var sex by rememberSaveable { mutableStateOf(Sex.Female) }
    var age by rememberSaveable { mutableStateOf("") }
    var height by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var activity by rememberSaveable { mutableStateOf(Activity.Light) }
    var pace by rememberSaveable { mutableStateOf(Pace.Maintain) }
    var kcal by rememberSaveable { mutableStateOf(current.kcal.toString()) }
    var protein by rememberSaveable { mutableStateOf(current.protein.toString()) }
    var carbs by rememberSaveable { mutableStateOf(current.carbs.toString()) }
    var fat by rememberSaveable { mutableStateOf(current.fat.toString()) }

    val years = Amounts.parse(age)?.toInt()?.takeIf { it in 18..100 }
    val cm = Amounts.parse(height)?.takeIf { it in 120.0..230.0 }
    val kg = Amounts.parse(weight)?.takeIf { it in 30.0..300.0 }
    val suggestion = if (years != null && cm != null && kg != null) GoalCalculator.suggest(BodyProfile(sex, years, cm, kg, activity, pace)) else null
    LaunchedEffect(suggestion) {
        if (suggestion != null && tab == 0) {
            kcal = suggestion.kcal.toString()
            protein = suggestion.protein.toString()
            carbs = suggestion.carbs.toString()
            fat = suggestion.fat.toString()
        }
    }
    val typed = listOf(kcal, protein, carbs, fat).map { Amounts.parse(it)?.toInt() }
    val goals = if (typed.all { it != null } && typed[0]!! in KCAL_RANGE) Goals(typed[0]!!, typed[1]!!, typed[2]!!, typed[3]!!) else null

    val ready = goals != null && (tab == 1 || suggestion != null)
    Screen(
        if (isFirstRun) "Welcome to CalCounter" else "Daily goals", onBack, Modifier.imePadding(),
        header = if (isFirstRun) ({ Text("Start with a daily goal. You can change it whenever you like.", Modifier.padding(horizontal = PageGutter).padding(bottom = 14.dp), style = MaterialTheme.typography.bodyLarge, color = LocalLook.current.onPanelMuted) }) else null,
        bottom = {
            Box(Modifier.background(MaterialTheme.colorScheme.background).padding(horizontal = CardMargin, vertical = 10.dp)) {
                PrimaryButton(if (isFirstRun) "Start tracking" else "Save goals", { goals?.let(onSave) }, Modifier.fillMaxWidth(), enabled = ready)
            }
        },
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            FormCard {
                Choice(listOf("Work it out", "Type it in"), tab) { tab = it }
                if (tab == 0) {
                    Choice(listOf("Female", "Male"), sex.ordinal) { sex = Sex.entries[it] }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(age, { age = it }, "Age", Modifier.weight(1f), isError = age.length >= 2 && years == null, supporting = if (age.length >= 2 && years == null) "18 or over" else null)
                        NumberField(height, { height = it }, "Height", Modifier.weight(1f), "cm", isError = height.length >= 3 && cm == null)
                        NumberField(weight, { weight = it }, "Weight", Modifier.weight(1f), "kg", isError = weight.length >= 3 && kg == null)
                    }
                }
            }
            if (tab == 0) {
                FormCard {
                    Options("How active are you?", Activity.entries.map { it.label }, activity.ordinal) { activity = Activity.entries[it] }
                    Options("What do you want to do?", Pace.entries.map { it.label }, pace.ordinal) { pace = Pace.entries[it] }
                    Text(
                        if (suggestion == null) "Your measurements are only used for this sum and aren't stored."
                        else "This is an estimate from the Mifflin-St Jeor equation. Adjust it if your weight doesn't move as you expect after a few weeks.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (tab == 1 || suggestion != null) {
                FormCard {
                    val kcalWrong = typed[0]?.let { it in KCAL_RANGE } != true
                    NumberField(
                        kcal, { kcal = it }, "Energy a day", Modifier.fillMaxWidth(), "kcal",
                        isError = kcalWrong, supporting = if (kcalWrong) "Between 800 and 10,000, without a comma" else null,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(protein, { protein = it }, "Protein", Modifier.weight(1f), "g")
                        NumberField(carbs, { carbs = it }, "Carbs", Modifier.weight(1f), "g")
                        NumberField(fat, { fat = it }, "Fat", Modifier.weight(1f), "g", imeAction = ImeAction.Done)
                    }
                    if (goals != null) {
                        Text(
                            "These macros add up to ${Amounts.wholeNumber(goals.kcalFromMacros.toDouble())} kcal.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (firstRun != null) {
                FormCard {
                    Text("How should it look?", style = MaterialTheme.typography.titleMedium)
                    ViewChoice(firstRun.view, firstRun.onView)
                }
            }
        }
    }
}

/** The full or the minimal view, with a line that says what that means. */
@Composable
fun ViewChoice(view: ViewStyle, onChange: (ViewStyle) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Choice(ViewStyle.entries.map { it.label }, view.ordinal) { onChange(ViewStyle.entries[it]) }
    Text(
        if (view == ViewStyle.Minimal) "Just the numbers, with one line for each food. No pictures and no cards." else "Pictures of your food, the week at a glance, and suggestions in the diary.",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Options(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { index, option -> ChoiceChip(option, index == selected, { onSelect(index) }) }
        }
    }
}
