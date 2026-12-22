package app.calcounter.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.ViewStyle
import app.calcounter.domain.Activity
import app.calcounter.domain.Amounts
import app.calcounter.domain.BodyProfile
import app.calcounter.domain.EnergyNeed
import app.calcounter.domain.GoalCalculator
import app.calcounter.domain.Goals
import app.calcounter.domain.Pace
import app.calcounter.domain.Sex
import app.calcounter.domain.WeightUnit
import app.calcounter.ui.add.kcal
import app.calcounter.ui.body.rememberHeightTyping
import app.calcounter.ui.body.rememberWeightTyping
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.Choice
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.FormCard
import app.calcounter.ui.components.NumberField
import app.calcounter.ui.components.PageGutter
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SideBySide
import app.calcounter.ui.energy
import app.calcounter.ui.theme.LocalLook
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

private val Activity.label
    get() = when (this) {
        Activity.Sedentary -> "Mostly sitting"
        Activity.Light -> "On my feet a bit"
        Activity.Moderate -> "Exercise 3 to 5 days"
        Activity.Active -> "Exercise most days"
        Activity.VeryActive -> "Physical job or twice a day"
    }

private fun Pace.label(unit: WeightUnit): String {
    if (this == Pace.Maintain) return "Stay the same"
    val change = if (unit == WeightUnit.Kilograms) "${Amounts.format(abs(kgPerWeek))} kg" else unit.change(kgPerWeek)
    return "${if (kgPerWeek < 0) "Lose" else "Gain"} $change a week"
}

/** Choosing between the full and the minimal view before starting. */
class FirstRun(val view: ViewStyle, val onView: (ViewStyle) -> Unit)

private val KCAL_RANGE = 800..10_000

/**
 * What is already known when goals are set.
 *
 * @property weightKg the latest weigh-in.
 * @property need what this person was measured to burn, less the exercise that is added to the goal on the day.
 */
data class GoalsStart(val settings: Settings, val weightKg: Double? = null, val need: EnergyNeed.Measured? = null)

/** @property weightKg set when a weight was typed that isn't the latest weigh-in. */
class ChosenGoals(val change: (Settings) -> Settings, val weightKg: Double?)

/**
 * Sets the daily goals: from the diary when that says enough, from a few body measurements, or typed in.
 *
 * @param firstRun set the first time the app opens, when this is also where its look is chosen.
 * @param workOut opens on working the goal out instead of on the goal as it is.
 */
@Composable
fun GoalsScreen(start: GoalsStart, onBack: (() -> Unit)?, firstRun: FirstRun? = null, workOut: Boolean = firstRun != null, onSave: (ChosenGoals) -> Unit) {
    val isFirstRun = firstRun != null
    val before = start.settings
    val thisYear = remember { LocalDate.now().year }
    var tab by rememberSaveable { mutableIntStateOf(if (workOut) 0 else 1) }
    var measured by rememberSaveable { mutableStateOf(start.need != null) }
    var sex by rememberSaveable { mutableStateOf(before.sex ?: Sex.Female) }
    var age by rememberSaveable { mutableStateOf(before.birthYear?.let { "${thisYear - it}" }.orEmpty()) }
    var unit by rememberSaveable { mutableStateOf(before.weightUnit) }
    val height = rememberHeightTyping(inFeet = unit != WeightUnit.Kilograms, before.heightCm)
    val weight = rememberWeightTyping(unit, start.weightKg)
    var activity by rememberSaveable { mutableStateOf(before.activity) }
    var pace by rememberSaveable { mutableStateOf(before.pace) }
    var kcal by rememberSaveable { mutableStateOf("${before.goalKcal}") }
    var protein by rememberSaveable { mutableStateOf("${before.goalProtein}") }
    var carbs by rememberSaveable { mutableStateOf("${before.goalCarbs}") }
    var fat by rememberSaveable { mutableStateOf("${before.goalFat}") }
    var otherDays by rememberSaveable(stateSaver = listSaver({ days -> days.map { it.value } }, { days -> days.map(DayOfWeek::of).toSet() })) { mutableStateOf(before.otherDays) }
    var otherKcal by rememberSaveable { mutableStateOf(if (before.otherDays.isEmpty()) "" else "${before.otherDaysKcal}") }

    val years = Amounts.parse(age)?.toInt()?.takeIf { it in 18..100 }
    val kg = weight.kg
    val profile = if (years != null && height.cm != null && kg != null) BodyProfile(sex, years, height.cm!!, kg, activity, pace) else null
    val need = start.need?.takeIf { measured }
    val suggestion = when {
        need == null -> profile?.let(GoalCalculator::suggest)
        kg == null -> null
        else -> GoalCalculator.suggest(need.kcal.toDouble(), kg, pace, leastKcal = profile?.let(GoalCalculator::restingEnergy) ?: 0.0)
    }
    // Remembered, so that turning the phone doesn't undo a change made to the suggested numbers.
    var used by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(suggestion, tab) {
        if (tab == 0 && suggestion != null && "$suggestion" != used) {
            kcal = "${suggestion.kcal}"
            protein = "${suggestion.protein}"
            carbs = "${suggestion.carbs}"
            fat = "${suggestion.fat}"
            used = "$suggestion"
        }
    }
    val typed = listOf(kcal, protein, carbs, fat).map { Amounts.parse(it)?.toInt() }
    val goals = if (typed.all { it != null } && typed[0]!! in KCAL_RANGE) Goals(typed[0]!!, typed[1]!!, typed[2]!!, typed[3]!!) else null
    val onOtherDays = Amounts.parse(otherKcal)?.toInt()?.takeIf { it in KCAL_RANGE }
    val ready = goals != null && (tab == 1 || suggestion != null) && (otherDays.isEmpty() || onOtherDays != null)
    val save = save@{
        if (goals == null) return@save
        fun Settings.withAll() = withGoals(goals).copy(otherDays = otherDays, otherDaysKcal = onOtherDays ?: goals.kcal)
        // The numbers of the form are only kept when the goal came from them.
        val cm = height.cm
        val change: (Settings) -> Settings = if (tab == 1) ({ it.withAll() }) else ({ now ->
            now.withAll().copy(
                sex = if (profile != null) sex else now.sex, birthYear = years?.let { thisYear - it } ?: now.birthYear, heightCm = cm ?: now.heightCm, weightUnit = unit,
                activity = if (need == null) activity else now.activity, pace = pace,
            )
        })
        onSave(ChosenGoals(change, kg.takeIf { tab == 0 && it != null && (start.weightKg == null || abs(it - start.weightKg) >= 0.1) }))
    }
    Screen(
        if (isFirstRun) "Welcome to CalCounter" else "Daily goals", onBack, Modifier.imePadding(),
        header = if (isFirstRun) ({ Text("Start with a daily goal. You can change it whenever you like.", Modifier.padding(horizontal = PageGutter).padding(bottom = 14.dp), style = MaterialTheme.typography.bodyLarge, color = LocalLook.current.onPanelMuted) }) else null,
        bottom = {
            Box(Modifier.background(MaterialTheme.colorScheme.background).padding(horizontal = CardMargin, vertical = 10.dp)) {
                PrimaryButton(if (isFirstRun) "Start tracking" else "Save goals", save, Modifier.fillMaxWidth(), enabled = ready)
            }
        },
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            FormCard {
                Choice(listOf("Work it out", "Type it in"), tab) { tab = it }
                if (tab == 0) {
                    if (start.need != null) {
                        Options("Work it out from", listOf("My food and weight", "A formula"), if (measured) 0 else 1) { measured = it == 0 }
                        if (measured) Hint("Your diary shows that you use about ${energy(start.need.kcal.toDouble())} a day${if (before.exerciseCounts) ", besides the exercise that is added to your goal" else ""}.")
                    }
                    if (need == null) {
                        Choice(listOf("Female", "Male"), sex.ordinal) { sex = Sex.entries[it] }
                        SideBySide(
                            { NumberField(age, { age = it }, "Age", it, isError = age.length >= 2 && years == null, supporting = if (age.length >= 2 && years == null) "18 or over" else null) },
                            { NumberField(height.large, { height.large = it }, "Height", it, if (height.inFeet) "ft" else "cm", isError = height.isWrong) },
                            *(if (height.inFeet) arrayOf<@Composable (Modifier) -> Unit>({ NumberField(height.small, { height.small = it }, "and", it, "in", isError = height.isWrong) }) else emptyArray()),
                        )
                    }
                    if (unit == WeightUnit.Stones) {
                        SideBySide(
                            { NumberField(weight.stones, { weight.stones = it }, "Weight", it, "st", isError = weight.isWrong) },
                            { NumberField(weight.rest, { weight.rest = it }, "and", it, "lb", isError = weight.isWrong) },
                        )
                    } else {
                        NumberField(weight.rest, { weight.rest = it }, "Weight", Modifier.fillMaxWidth(), unit.label, isError = weight.isWrong)
                    }
                    Choice(listOf("kg, cm", "st, ft", "lb, ft"), unit.ordinal) { unit = WeightUnit.entries[it] }
                }
            }
            if (tab == 0) {
                FormCard {
                    if (need == null) {
                        Options("How active are you?", Activity.entries.map { it.label }, activity.ordinal) { activity = Activity.entries[it] }
                        if (before.exerciseCounts) Hint("Leave out exercise that you log, because that is added to your goal on the day.")
                    }
                    Options("What do you want to do?", Pace.entries.map { it.label(unit) }, pace.ordinal) { pace = Pace.entries[it] }
                    Hint(
                        when {
                            suggestion == null -> "What you enter stays on this phone."
                            need != null -> "Give or take ${energy(need.margin.toDouble())}. Trends keeps measuring, so come back when your weight has changed."
                            else -> "This is an estimate from the Mifflin-St Jeor equation. After two or three weeks of logging food and weight, Trends can measure what you really use."
                        },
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
                    SideBySide(
                        { NumberField(protein, { protein = it }, "Protein", it, "g") },
                        { NumberField(carbs, { carbs = it }, "Carbs", it, "g") },
                        { NumberField(fat, { fat = it }, "Fat", it, "g", imeAction = ImeAction.Done) },
                    )
                    if (goals != null) Hint("These macros add up to ${Amounts.wholeNumber(goals.kcalFromMacros.toDouble())} kcal.")
                }
            }
            if (!isFirstRun && goals != null) {
                FormCard {
                    Text("Different on some days", style = MaterialTheme.typography.titleMedium)
                    WeekDays(otherDays) { day, on ->
                        otherDays = if (on) otherDays + day else otherDays - day
                        if (otherKcal.isBlank()) otherKcal = "${goals.kcal}"
                    }
                    if (otherDays.isEmpty()) {
                        Hint("Choose the days when you eat more or less than usual, such as the weekend or when you train.")
                    } else {
                        NumberField(
                            otherKcal, { otherKcal = it }, "Energy on ${if (otherDays.size == 1) "this day" else "these days"}", Modifier.fillMaxWidth(), "kcal",
                            isError = onOtherDays == null, supporting = if (onOtherDays == null) "Between 800 and 10,000, without a comma" else null, imeAction = ImeAction.Done,
                        )
                        if (onOtherDays != null) {
                            val (_, _, moreCarbs, moreFat) = goals.withEnergy(onOtherDays)
                            val average = (goals.kcal * (7 - otherDays.size) + onOtherDays * otherDays.size) / 7.0
                            Hint("With $moreCarbs g carbs, $moreFat g fat and the same protein. Over the week that's ${Amounts.wholeNumber(average)} kcal a day.")
                        }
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

/** The seven days in one row, any of which can be on. */
@Composable
private fun WeekDays(chosen: Set<DayOfWeek>, onChange: (DayOfWeek, Boolean) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
    val colours = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    DayOfWeek.entries.forEach { day ->
        val on = day in chosen
        val fill by animateColorAsState(if (on) colours.primary else if (LocalLook.current.isMinimal) colours.surface else colours.surfaceContainerHigh, label = "day")
        val edge = if (LocalLook.current.isMinimal && !on) Modifier.border(1.dp, colours.outlineVariant, shape) else Modifier
        val name = day.getDisplayName(TextStyle.FULL, Locale.UK)
        Box(
            Modifier.weight(1f).clip(shape).background(fill).then(edge).toggleable(on, role = Role.Checkbox) { onChange(day, it) }.heightIn(min = 48.dp).semantics { contentDescription = name },
            Alignment.Center,
        ) { Text(day.getDisplayName(TextStyle.NARROW, Locale.UK), Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge, color = if (on) colours.onPrimary else colours.onSurface) }
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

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
