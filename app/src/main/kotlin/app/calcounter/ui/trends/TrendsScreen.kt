package app.calcounter.ui.trends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.data.BodyNeed
import app.calcounter.data.db.DayTotal
import app.calcounter.data.db.ExerciseEntity
import app.calcounter.data.db.FoodTotal
import app.calcounter.data.db.WaterEntity
import app.calcounter.data.db.WeighInEntity
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.Tracker
import app.calcounter.domain.Amounts
import app.calcounter.domain.EnergyNeed
import app.calcounter.domain.Goals
import app.calcounter.domain.Nutrients
import app.calcounter.domain.WeekBalance
import app.calcounter.domain.average
import app.calcounter.ui.body.BodyActions
import app.calcounter.ui.body.BodyLog
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.Choice
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.Expander
import app.calcounter.ui.components.FoldedRow
import app.calcounter.ui.components.FoodPlate
import app.calcounter.ui.components.GoalBar
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.MacroGoals
import app.calcounter.ui.components.Note
import app.calcounter.ui.components.RollingFigure
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.majorStep
import app.calcounter.ui.components.pictureOf
import app.calcounter.ui.energy
import app.calcounter.ui.label
import app.calcounter.ui.number
import app.calcounter.ui.shortName
import app.calcounter.ui.startOfWeek
import app.calcounter.ui.text
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import app.calcounter.ui.theme.LocalLook
import app.calcounter.ui.value
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

enum class Span(val days: Int, val label: String) { Week(7, "7 days"), Month(30, "30 days"), Quarter(90, "90 days") }

/** @property weighIns reaches further back than [span], so that the trend is steady from its first day. */
data class TrendsState(
    val span: Span, val today: LocalDate, val days: List<DayTotal>, val settings: Settings, val weighIns: List<WeighInEntity> = emptyList(), val water: List<WaterEntity> = emptyList(),
    val exercise: List<ExerciseEntity> = emptyList(), val need: EnergyNeed = EnergyNeed.NotYet(0, 0), val settledFrom: Long? = null,
    val foods: List<FoodTotal> = emptyList(),
) {
    val firstDay: Long get() = today.toEpochDay() - span.days + 1
    private val burned: Map<Long, Double> = exercise.groupBy { it.date }.mapValues { (_, day) -> day.sumOf { it.kcal } }
    val exerciseKcal: Double = burned.values.sum()
    /** Today is left out of averages until it's over, because a half-eaten day would drag them down. */
    private val finished = days.filter { it.date < today.toEpochDay() }.ifEmpty { days }
    val averageOver: Int = finished.size
    val average: Nutrients = if (finished.isEmpty()) Nutrients.Zero else finished.fold(Nutrients.Zero) { sum, day ->
        sum + Nutrients(day.kcal, day.protein, day.carbs, day.fat)
    } * (1.0 / finished.size)
    val goals: Goals = finished.map { settings.goalsOn(LocalDate.ofEpochDay(it.date)) }.average() ?: settings.goals
    val week: WeekBalance? = today.startOfWeek().let { monday ->
        fun goal(day: LocalDate) = settings.goalKcalOn(day, burned[day.toEpochDay()] ?: 0.0)
        val eaten = days.associate { it.date to it.kcal }
        val (before, rest) = List(7) { monday.plusDays(it.toLong()) }.partition { it < today }
        WeekBalance.of(before.map { WeekBalance.Day(goal(it), eaten[it.toEpochDay()] ?: 0.0) }, rest.map(::goal))
    }
    val onTarget: Int = finished.count { day -> settings.goalKcalOn(LocalDate.ofEpochDay(day.date), burned[day.date] ?: 0.0).let { goal -> abs(day.kcal - goal) <= goal * 0.1 } }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TrendsViewModel(app: AppContainer) : ViewModel(app.screenScope()) {
    private val span = MutableStateFlow(Span.Week)
    val body = BodyLog(app, viewModelScope)

    val state: StateFlow<TrendsState?> = span.flatMapLatest { span ->
        val today = LocalDate.now()
        val from = today.minusDays(span.days - 1L)
        val body = combine(app.body.observeWeighIns(from.minusDays(DAYS_BEFORE_THE_SPAN_FOR_A_STEADY_TREND), today), app.body.observeWater(from, today), app.body.observeExercise(from, today), app.body.observeNeed(today), ::Body)
        combine(app.diary.observeTotals(from, today), app.diary.observeByFood(from, today), body, app.settings.settings) { totals, foods, (weighIns, water, exercise, need), settings ->
            TrendsState(span, today, totals, settings, weighIns, water, exercise, need.need, need.settledFrom, foods)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun show(which: Span) {
        span.value = which
    }

    private data class Body(val weighIns: List<WeighInEntity>, val water: List<WaterEntity>, val exercise: List<ExerciseEntity>, val need: BodyNeed)

    private companion object {
        const val DAYS_BEFORE_THE_SPAN_FOR_A_STEADY_TREND = 28L
    }
}

@Composable
fun TrendsScreen(viewModel: TrendsViewModel, onDay: (LocalDate) -> Unit, onGoals: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state?.let { TrendsContent(it, viewModel.body.actions(), viewModel::show, onDay, onGoals) }
}

@Composable
fun TrendsContent(state: TrendsState, body: BodyActions, onSpan: (Span) -> Unit, onDay: (LocalDate) -> Unit, onGoals: () -> Unit) = Screen(
    "Trends", header = { Choice(Span.entries.map { it.label }, state.span.ordinal, Modifier.padding(horizontal = CardMargin).padding(bottom = 12.dp), onPanel = true) { onSpan(Span.entries[it]) } },
) {
    val tracksWeight = Tracker.Weight in state.settings.trackers
    var showsAllDays by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.days.isEmpty()) {
            item { EmptyState("No food logged in this time", "What you eat each day shows here.") }
        } else {
            item {
                Card {
                    Average(state)
                    EnergyChart(state, Modifier.padding(horizontal = Gutter, vertical = 16.dp))
                    MacroGoals(state.average, state.goals, Modifier.padding(horizontal = Gutter))
                    OtherAverages(state, Modifier.padding(horizontal = Gutter).padding(top = 12.dp))
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        if (state.foods.size >= FEWEST_FOODS) item(key = "foods") { Card { TopFoods(state.foods) } }
        state.week?.let { week -> item(key = "week") { WeekCard(week, isLastDay = state.today.dayOfWeek == DayOfWeek.SUNDAY) } }
        if (tracksWeight) {
            item(key = "weight") { WeightCard(state, body) }
            if (state.weighIns.isNotEmpty()) item(key = "need") { NeedCard(state, onGoals) }
        }
        if (state.days.isNotEmpty()) {
            item {
                Card {
                    Text("Days", Modifier.padding(start = Gutter, top = 14.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    val shown = if (showsAllDays) state.days.size else DAYS_SHOWN
                    state.days.asReversed().take(shown).forEach { day -> key(day.date) { DayRow(day, state, onDay) } }
                    if (state.days.size > DAYS_SHOWN) Expander(if (showsAllDays) "Show fewer days" else "Show all ${state.days.size} days", showsAllDays, { showsAllDays = !showsAllDays })
                    else Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

private const val DAYS_SHOWN = 7
private const val FEWEST_FOODS = 5
private const val FOODS_SHOWN = 8

/** The bars compare the foods with each other, as the largest share is seldom more than a fifth. */
@Composable
internal fun TopFoods(eaten: List<FoodTotal>) = FoldedRow("Most energy from", eaten.take(3).joinToString(", ") { it.name.shortName() }.replaceFirstChar { it.uppercase(Locale.UK) }) {
    val total = eaten.sumOf { it.kcal }
    val others = eaten.drop(FOODS_SHOWN)
    eaten.take(FOODS_SHOWN).forEach { food ->
        FoodShare(food.name, food.kcal / total, { FoodPlate(pictureOf(food.name), size = 36.dp) }) { GoalBar(food.kcal / eaten.first().kcal, MaterialTheme.colorScheme.primary, Color.Transparent) }
    }
    if (others.isNotEmpty()) FoodShare("${others.size} other foods", others.sumOf { it.kcal } / total)
}

@Composable
private fun FoodShare(name: String, share: Double, plate: @Composable () -> Unit = {}, bar: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (!LocalLook.current.isMinimal) Box(Modifier.width(36.dp)) { plate() }
        Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            bar()
        }
        Text("${Amounts.wholeNumber(share * 100)}%", style = Figures.Small)
    }

@Composable
private fun WeekCard(week: WeekBalance, isLastDay: Boolean) = Card {
    val perDay = week.kcalPerDayLeft
    Column(Modifier.padding(horizontal = Gutter, vertical = 14.dp), Arrangement.spacedBy(4.dp)) {
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text("This week", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(if (week.isEven) "On your goal" else "${energy(abs(week.kcalUnderGoal))} ${if (week.kcalUnderGoal > 0) "under" else "over"} your goal", style = MaterialTheme.typography.bodyLarge)
        }
        if (!week.isEven) Note(
            when {
                perDay == null -> "That's not worth making up for, so keep to your usual goal."
                isLastDay -> "About ${energy(perDay.toDouble())} today evens it out."
                else -> "About ${energy(perDay.toDouble())} a day until Sunday evens it out."
            },
        )
    }
}

/** Exercise is averaged over all days, because a day without any is a real zero. Water only over the days it was kept. */
@Composable
private fun OtherAverages(state: TrendsState, modifier: Modifier) {
    val said = listOfNotNull(
        state.water.filter { it.ml > 0 }.takeIf { it.isNotEmpty() && Tracker.Water in state.settings.trackers }?.let { days -> "Water ${Amounts.wholeNumber(days.sumOf { it.ml }.toDouble() / days.size)} ml" },
        state.exerciseKcal.takeIf { it > 0 && Tracker.Exercise in state.settings.trackers }?.let { "Exercise ${energy(it / state.span.days)}" },
    )
    if (said.isNotEmpty()) Text(said.joinToString("   "), modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Average(state: TrendsState) {
    val unit = LocalEnergyUnit.current
    Row(Modifier.padding(horizontal = Gutter).padding(top = 14.dp).semantics(mergeDescendants = true) {}) {
        RollingFigure(unit.number(state.average.kcal), Figures.Large, Modifier.alignByBaseline())
        Text("${unit.label} a day on average", Modifier.alignByBaseline().padding(start = 8.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DayRow(day: DayTotal, state: TrendsState, onDay: (LocalDate) -> Unit) {
    val date = LocalDate.ofEpochDay(day.date)
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open this day", role = Role.Button) { onDay(date) }.heightIn(min = 48.dp).padding(horizontal = Gutter, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(date.label(state.today), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(LocalEnergyUnit.current.number(day.kcal), style = Figures.Small)
        AppIcon(R.drawable.ic_chevron_right, null, Modifier.padding(start = 4.dp).size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Counted back from today, so that today always has a label. One that would touch the next is left out. */
internal fun DrawScope.dayLabels(state: TrendsState, measurer: TextMeasurer, style: TextStyle, top: Float, centre: (index: Int) -> Float) {
    val every = when (state.span) { Span.Week -> 1; Span.Month -> 7; Span.Quarter -> 30 }
    var next = Float.POSITIVE_INFINITY
    for (index in state.span.days - 1 downTo 0 step every) {
        val date = LocalDate.ofEpochDay(state.firstDay + index)
        val text = measurer.measure(if (state.span == Span.Week) date.dayOfWeek.name.take(3).lowercase().replaceFirstChar(Char::uppercase) else "${date.dayOfMonth}/${date.monthValue}", style)
        val left = (centre(index) - text.size.width / 2).coerceIn(0f, size.width - text.size.width)
        if (left + text.size.width + 2.dp.toPx() > next) continue
        drawText(text, topLeft = Offset(left, top))
        next = left
    }
}

internal enum class ChartMark { Dashes, Dot, Line }

/** Each mark looks as it does in the chart. */
@Composable
internal fun Legend(vararg marks: Pair<ChartMark, String>) = FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    val colours = MaterialTheme.colorScheme
    marks.forEach { (mark, text) ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(if (mark == ChartMark.Dot) 8.dp else 18.dp, 8.dp)) {
                val start = Offset(0f, center.y)
                val end = Offset(size.width, center.y)
                when (mark) {
                    ChartMark.Dashes -> drawLine(colours.onSurfaceVariant, start, end, 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx())))
                    ChartMark.Dot -> drawCircle(colours.outline.copy(alpha = 0.75f))
                    ChartMark.Line -> drawLine(colours.primary, start, end, 2.5.dp.toPx(), StrokeCap.Round)
                }
            }
            Text(text, style = MaterialTheme.typography.bodyMedium, color = colours.onSurfaceVariant)
        }
    }
}

/** The space that the labels under a chart take up. */
@Composable
internal fun TextMeasurer.dayLabelsHeight(style: TextStyle): Dp = with(LocalDensity.current) { maxOf(22.dp, measure("0", style).size.height.toDp() + 5.dp) }

@Composable
private fun EnergyChart(state: TrendsState, modifier: Modifier = Modifier) {
    val unit = LocalEnergyUnit.current
    val colours = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val axis = MaterialTheme.typography.labelSmall.copy(color = colours.onSurfaceVariant)
    val first = state.firstDay
    val values = remember(state.days, unit) { state.days.associate { (it.date - first).toInt() to unit.value(it.kcal).toFloat() } }
    val goals = remember(state.settings, unit, first) { List(state.span.days) { unit.value(state.settings.goalsOn(LocalDate.ofEpochDay(first + it)).kcal.toDouble()).toFloat() } }
    val top = maxOf(goals.max(), values.values.maxOrNull() ?: 0f) * 1.08f
    val lines = (majorStep(top) * 2).let { step -> generateSequence(0f) { it + step }.takeWhile { it <= top }.toList() }
    val gutter = with(LocalDensity.current) { maxOf(38.dp.toPx(), measurer.measure(Amounts.wholeNumber(lines.last().toDouble()), axis).size.width + 8.dp.toPx()) }
    val labels = measurer.dayLabelsHeight(axis)
    fun dayAt(x: Float, width: Int) = ((x - gutter) / (width - gutter) * state.span.days).toInt().coerceIn(0, state.span.days - 1)
    var selected by remember(state.span) { mutableStateOf<Int?>(null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val reading = selected?.let { index ->
            val day = LocalDate.ofEpochDay(first + index).label(state.today)
            values[index]?.let { "$day, ${Amounts.wholeNumber(it.toDouble())} of ${Amounts.wholeNumber(goals[index].toDouble())} ${unit.label}" } ?: "$day, nothing logged"
        }
        if (reading != null) Text(reading, style = MaterialTheme.typography.bodyMedium)
        else Legend(ChartMark.Dashes to "Goal, near it on ${state.onTarget} of ${state.averageOver} ${if (state.averageOver == 1) "day" else "days"}")
        Canvas(
            Modifier.fillMaxWidth().height(200.dp)
                .semantics { contentDescription = "Bar chart of energy per day. The same figures are listed below." }
                .pointerInput(state.span, gutter) {
                    detectTapGestures { tap ->
                        val index = dayAt(tap.x, size.width)
                        selected = if (selected == index) null else index
                    }
                }
                .pointerInput(state.span, gutter) {
                    detectHorizontalDragGestures { change, _ -> selected = dayAt(change.position.x, size.width) }
                },
        ) {
            val plot = size.height - labels.toPx()
            fun y(value: Float) = plot - value / top * plot

            lines.forEach { line ->
                drawLine(colours.outlineVariant, Offset(gutter, y(line)), Offset(size.width, y(line)), 1.dp.toPx())
                val text = measurer.measure(Amounts.wholeNumber(line.toDouble()), axis)
                drawText(text, topLeft = Offset(gutter - text.size.width - 6.dp.toPx(), (y(line) - text.size.height / 2).coerceAtLeast(0f)))
            }
            val slot = (size.width - gutter) / state.span.days
            val width = minOf(slot - 2.dp.toPx(), 24.dp.toPx())
            val radius = CornerRadius(minOf(4.dp.toPx(), width / 2))
            values.forEach { (index, value) ->
                val left = gutter + index * slot + (slot - width) / 2
                val bar = Path().apply { addRoundRect(RoundRect(Rect(Offset(left, y(value)), Size(width, plot - y(value))), topLeft = radius, topRight = radius)) }
                drawPath(bar, if (selected == null || selected == index) colours.primary else colours.primary.copy(alpha = 0.35f))
            }
            val goalLine = Path().apply {
                moveTo(gutter, y(goals.first()))
                goals.forEachIndexed { index, goal ->
                    lineTo(gutter + index * slot, y(goal))
                    lineTo(gutter + (index + 1) * slot, y(goal))
                }
            }
            drawPath(goalLine, colours.onSurfaceVariant, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))))
            dayLabels(state, measurer, axis, plot + 5.dp.toPx()) { gutter + it * slot + slot / 2 }
        }
    }
}
