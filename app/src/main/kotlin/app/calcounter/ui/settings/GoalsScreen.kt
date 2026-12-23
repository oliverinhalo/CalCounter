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
import app.calcounter.R
import app.calcounter.data.settings.Settings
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
import app.calcounter.ui.components.ActionRow
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.Choice
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.FormCard
import app.calcounter.ui.components.Labelled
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

/** How active somebody is besides the exercise that is added to the goal on the day. */
private val activitiesWithoutExercise = listOf(Activity.Sedentary, Activity.Light, Activity.VeryActive)

private fun Activity.label(withExercise: Boolean) = when (this) {
    Activity.Sedentary -> "Mostly sitting"
    Activity.Light -> "On my feet a bit"
    Activity.Moderate -> "Exercise 3 to 5 days"
    Activity.Active -> "Exercise most days"
    Activity.VeryActive -> if (withExercise) "Physical job or twice a day" else "Physical job"
}

private fun Activity.explained(withExercise: Boolean) = when (this) {
    Activity.Sedentary -> "A desk job or quiet days at home${if (withExercise) ", with little or no exercise" else ""}."
    Activity.Light -> "Walking or standing for a good part of the day${if (withExercise) ", or light exercise 1 to 3 days a week" else ""}."
    Activity.Moderate -> "Proper exercise on 3 to 5 days a week, such as running, the gym or a sport."
    Activity.Active -> "Hard exercise on 6 or 7 days a week."
    Activity.VeryActive -> "Heavy work for most of the day${if (withExercise) ", or hard training twice a day" else ""}."
}

private fun Pace.amount(unit: WeightUnit): String =
    if (unit == WeightUnit.Kilograms) "${Amounts.format(abs(kgPerWeek))} kg" else unit.changeWithoutSign(kgPerWeek)

private fun Pace.label(unit: WeightUnit): String =
    if (this == Pace.Maintain) "Stay the same" else "${if (kgPerWeek < 0) "Lose" else "Gain"} ${amount(unit)} a week"

/** How the goal follows from what somebody burns, so that it can be checked. */
@Composable
private fun PaceSum(burned: Double, pace: Pace, goal: Goals, unit: WeightUnit) {
    val wanted = burned + pace.kcalADay
    val change = GoalCalculator.kgPerWeek(goal.kcal.toDouble(), burned)
    Hint(
        when {
            goal.kcal - wanted > ROUNDING_KCAL -> "Losing ${pace.amount(unit)} a week would leave you ${energy(wanted)}, which is too little. ${energy(goal.kcal.toDouble())} is the least CalCounter suggests, and " +
                if (change < -LEAST_KG_WORTH_SAYING) "with that you lose about ${unit.changeWithoutSign(change)} a week." else "about what you burn. To lose weight, move more instead of eating less."
            pace == Pace.Maintain -> "To stay the same weight, you eat what you burn."
            else -> "${if (pace.kgPerWeek < 0) "Losing" else "Gaining"} ${pace.amount(unit)} a week ${if (pace.kgPerWeek < 0) "takes off" else "adds"} ${energy(abs(pace.kcalADay))} a day."
        },
    )
}

private const val ROUNDING_KCAL = 5
private const val LEAST_KG_WORTH_SAYING = 0.05

private fun profileOf(sex: Sex?, age: Int?, cm: Double?, kg: Double?, activity: Activity?, pace: Pace): BodyProfile? =
    if (sex != null && age != null && cm != null && kg != null && activity != null) BodyProfile(sex, age, cm, kg, activity, pace) else null

private val KCAL_RANGE = 800..10_000

/** @property need what this person was measured to burn, less the exercise that is added to the goal on the day. */
data class GoalsStart(val settings: Settings, val weightKg: Double? = null, val need: EnergyNeed.Measured? = null)

class ChosenGoals(val change: (Settings) -> Settings, val newWeightKg: Double?)

/** @param workOut opens on working the goal out instead of on the goal as it is. */
@Composable
fun GoalsScreen(start: GoalsStart, onBack: (() -> Unit)?, firstRun: FirstRun? = null, workOut: Boolean = firstRun != null, onSave: (ChosenGoals) -> Unit) {
    val isFirstRun = firstRun != null
    val before = start.settings
    val thisYear = remember { LocalDate.now().year }
    var tab by rememberSaveable { mutableIntStateOf(if (workOut) 0 else 1) }
    var measured by rememberSaveable { mutableStateOf(start.need != null) }
    val withExercise = !before.exerciseCounts
    val activities = if (withExercise) Activity.entries else activitiesWithoutExercise
    // Nothing is chosen in advance, because a wrong guess moves the goal by hundreds of calories.
    var sex by rememberSaveable { mutableStateOf(before.sex) }
    var age by rememberSaveable { mutableStateOf(before.birthYear?.let { "${thisYear - it}" }.orEmpty()) }
    var unit by rememberSaveable { mutableStateOf(before.weightUnit) }
    val height = rememberHeightTyping(inFeet = unit != WeightUnit.Kilograms, before.heightCm)
    val weight = rememberWeightTyping(unit, start.weightKg)
    var activity by rememberSaveable { mutableStateOf(before.activity.takeIf { before.heightCm != null && it in activities }) }
    var pace by rememberSaveable { mutableStateOf(before.pace) }
    var kcal by rememberSaveable { mutableStateOf("${before.goalKcal}") }
    var protein by rememberSaveable { mutableStateOf("${before.goalProtein}") }
    var carbs by rememberSaveable { mutableStateOf("${before.goalCarbs}") }
    var fat by rememberSaveable { mutableStateOf("${before.goalFat}") }
    var otherDays by rememberSaveable(stateSaver = listSaver({ days -> days.map { it.value } }, { days -> days.map(DayOfWeek::of).toSet() })) { mutableStateOf(before.otherDays) }
    var otherKcal by rememberSaveable { mutableStateOf(if (before.otherDays.isEmpty()) "" else "${before.otherDaysKcal}") }

    val years = Amounts.parse(age)?.toInt()?.takeIf { it in 18..100 }
    val kg = weight.kg
    val cm = height.cm
    val profile = profileOf(sex, years, cm, kg, activity, pace)
    val need = start.need?.takeIf { measured }
    val burned = if (need != null) need.kcal.toDouble() else profile?.let(GoalCalculator::burnedInADay)
    val suggestion = if (burned != null && kg != null) GoalCalculator.suggest(burned, kg, pace, sex) else null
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
        val change: (Settings) -> Settings = if (tab == 1) ({ it.withAll().copy(goalIncludesExercise = false) }) else ({ now ->
            now.withAll().copy(
                sex = sex ?: now.sex, birthYear = years?.let { thisYear - it } ?: now.birthYear, heightCm = cm ?: now.heightCm, weightUnit = unit,
                activity = activity ?: now.activity, pace = pace, goalIncludesExercise = withExercise && (need != null || (activity ?: now.activity) >= Activity.Moderate),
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
            if (firstRun != null) Card {
                ActionRow("I have a backup", firstRun.onRestore, icon = R.drawable.ic_download, body = firstRun.restoreProblem ?: "From another phone, or from before. It brings everything back.")
            }
            FormCard {
                Choice(listOf("Work it out for me", "I'll type it in"), tab) { tab = it }
                Hint(if (tab == 0) "Fill this in to get a goal that suits you." else "For when you already know how much you want to eat.")
                if (tab == 0) {
                    if (start.need != null) {
                        Options("Work it out from", listOf("My own diary", "A formula"), if (measured) 0 else 1) { measured = it == 0 }
                        Hint(if (!measured) "What is average for someone of your age, height and weight." else "What you ate and weighed shows that you burn about ${energy(start.need.kcal.toDouble())} a day${if (before.exerciseCounts) ", besides the exercise that is added to your goal" else ""}.")
                    }
                    if (need == null) {
                        Labelled("Sex", "The formula differs for women and men.") { Choice(listOf("Female", "Male"), sex?.ordinal ?: -1) { sex = Sex.entries[it] } }
                        SideBySide(
                            { NumberField(age, { age = it }, "Age", it, isError = age.length >= 2 && years == null, supporting = if (age.length >= 2 && years == null) "18 or over" else null) },
                            { NumberField(height.feetOrCm, { height.feetOrCm = it }, "Height", it, if (height.inFeet) "ft" else "cm", isError = height.isWrong) },
                            *(if (height.inFeet) arrayOf<@Composable (Modifier) -> Unit>({ NumberField(height.inches, { height.inches = it }, "and", it, "in", isError = height.isWrong) }) else emptyArray()),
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
                    Labelled("Weight and height in") { Choice(listOf("kg, cm", "st, ft", "lb, ft"), unit.ordinal) { unit = WeightUnit.entries[it] } }
                }
            }
            if (tab == 0) {
                FormCard {
                    if (need == null) {
                        Options("How active are you?", activities.map { it.label(withExercise) }, activities.indexOf(activity)) { activity = activities[it] }
                        Hint(activity?.explained(withExercise) ?: "Choose the one that fits a normal week. Between two, take the lower one.")
                        if (!withExercise) Hint("Leave out your exercise, because that is added to your goal on the day.")
                    }
                    Options("What do you want to do?", Pace.entries.map { it.label(unit) }, pace.ordinal) { pace = Pace.entries[it] }
                    if (burned == null || suggestion == null) {
                        Hint("What you enter stays on this phone.")
                    } else {
                        if (need == null && profile != null) Hint("You burn about ${energy(GoalCalculator.restingEnergy(profile))} a day at rest, and ${energy(burned)} with how active you are.")
                        PaceSum(burned, pace, suggestion, unit)
                        Hint(
                            if (need != null) "Give or take ${energy(need.margin.toDouble())}. Trends keeps measuring, so come back when your weight has changed."
                            else "That's what the Mifflin-St Jeor equation says, and it can easily be 10% off for you. After two or three weeks of logging food and weight, Trends can measure what you really burn.",
                        )
                    }
                }
            }
            if (tab == 1 || suggestion != null) {
                FormCard {
                    val kcalWrong = typed[0]?.let { it in KCAL_RANGE } != true
                    NumberField(
                        kcal, { kcal = it }, "Calories a day", Modifier.fillMaxWidth(), "kcal",
                        isError = kcalWrong, supporting = if (kcalWrong) "Between 800 and 10,000, without a comma" else null,
                    )
                    SideBySide(
                        { NumberField(protein, { protein = it }, "Protein", it, "g") },
                        { NumberField(carbs, { carbs = it }, "Carbs", it, "g") },
                        { NumberField(fat, { fat = it }, "Fat", it, "g", imeAction = ImeAction.Done) },
                    )
                    if (goals != null) Hint("Protein, carbs and fat add up to ${Amounts.wholeNumber(goals.kcalFromMacros.toDouble())} kcal.")
                }
            }
            if (!isFirstRun && goals != null) {
                FormCard {
                    Text("A different goal on some days", style = MaterialTheme.typography.titleMedium)
                    WeekDays(otherDays) { day, on ->
                        otherDays = if (on) otherDays + day else otherDays - day
                        if (otherKcal.isBlank()) otherKcal = "${goals.kcal}"
                    }
                    if (otherDays.isEmpty()) {
                        Hint("Choose the days when you eat more or less than usual, such as the weekend or when you train.")
                    } else {
                        NumberField(
                            otherKcal, { otherKcal = it }, "Calories on ${if (otherDays.size == 1) "this day" else "these days"}", Modifier.fillMaxWidth(), "kcal",
                            isError = onOtherDays == null, supporting = if (onOtherDays == null) "Between 800 and 10,000, without a comma" else null, imeAction = ImeAction.Done,
                        )
                        if (onOtherDays != null) {
                            val (_, _, moreCarbs, moreFat) = goals.withEnergy(onOtherDays)
                            val average = (goals.kcal * (7 - otherDays.size) + onOtherDays * otherDays.size) / 7.0
                            Hint("With $moreCarbs g carbs, $moreFat g fat and the same protein. Over the whole week that makes ${Amounts.wholeNumber(average)} kcal a day on average.")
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

@Composable
private fun Options(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) = Labelled(title) {
    FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, option -> ChoiceChip(option, index == selected, { onSelect(index) }) }
    }
}
