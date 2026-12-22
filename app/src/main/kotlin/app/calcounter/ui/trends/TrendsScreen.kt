package app.calcounter.ui.trends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Spacer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.data.db.DayTotal
import app.calcounter.data.settings.Settings
import app.calcounter.domain.Amounts
import app.calcounter.domain.Nutrients
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.FormCard
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.MacroGoals
import app.calcounter.ui.components.RollingFigure
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.majorStep
import app.calcounter.ui.components.Choice
import app.calcounter.ui.label
import app.calcounter.ui.number
import app.calcounter.ui.text
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import app.calcounter.ui.value
import java.time.LocalDate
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

data class TrendsState(val span: Span, val today: LocalDate, val days: List<DayTotal>, val settings: Settings) {
    /** Today is left out of averages until it's over, because a half-eaten day would drag them down. */
    private val finished = days.filter { it.date < today.toEpochDay() }.ifEmpty { days }
    val averageOver: Int = finished.size
    val average: Nutrients = if (finished.isEmpty()) Nutrients.Zero else finished.fold(Nutrients.Zero) { sum, day ->
        sum + Nutrients(day.kcal, day.protein, day.carbs, day.fat)
    } * (1.0 / finished.size)
    val onTarget: Int = finished.count { abs(it.kcal - settings.goalKcal) <= settings.goalKcal * 0.1 }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TrendsViewModel(app: AppContainer) : ViewModel() {
    private val span = MutableStateFlow(Span.Week)

    val state: StateFlow<TrendsState?> = span.flatMapLatest { span ->
        val today = LocalDate.now()
        app.diary.observeTotals(today.minusDays(span.days - 1L), today).map { Triple(span, today, it) }
    }.combine(app.settings.settings) { (span, today, days), settings -> TrendsState(span, today, days, settings) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun show(which: Span) {
        span.value = which
    }
}

@Composable
fun TrendsScreen(viewModel: TrendsViewModel, onDay: (LocalDate) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state?.let { TrendsContent(it, viewModel::show, onDay) }
}

@Composable
fun TrendsContent(state: TrendsState, onSpan: (Span) -> Unit, onDay: (LocalDate) -> Unit) = Screen(
    "Trends", header = { Choice(Span.entries.map { it.label }, state.span.ordinal, Modifier.padding(horizontal = CardMargin).padding(bottom = 12.dp), onPanel = true) { onSpan(Span.entries[it]) } },
) {
    if (state.days.isEmpty()) {
        EmptyState("Nothing logged in this time", "Your daily energy and averages appear here once you've logged some food.")
        return@Screen
    }
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card {
                Average(state)
                EnergyChart(state, Modifier.padding(horizontal = Gutter, vertical = 16.dp))
            }
        }
        item {
            FormCard {
                Text("Average macros", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                MacroGoals(state.average, state.settings.goals)
            }
        }
        item {
            Card {
                Text("Days", Modifier.padding(start = Gutter, top = 14.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                state.days.asReversed().forEach { day -> key(day.date) { DayRow(day, state, onDay) } }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun Average(state: TrendsState) {
    val unit = LocalEnergyUnit.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(horizontal = Gutter).padding(top = 14.dp), Arrangement.spacedBy(4.dp)) {
        Row(Modifier.semantics(mergeDescendants = true) {}) {
            RollingFigure(unit.number(state.average.kcal), Figures.Large, Modifier.alignByBaseline())
            Text("${unit.label} a day on average", Modifier.alignByBaseline().padding(start = 8.dp), style = MaterialTheme.typography.titleMedium, color = muted)
        }
        Text(
            "Over ${state.averageOver} logged ${if (state.averageOver == 1) "day" else "days"}. ${state.onTarget} within 10% of your goal.",
            style = MaterialTheme.typography.bodyMedium, color = muted,
        )
    }
}

@Composable
private fun DayRow(day: DayTotal, state: TrendsState, onDay: (LocalDate) -> Unit) {
    val date = LocalDate.ofEpochDay(day.date)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open this day", role = Role.Button) { onDay(date) }.heightIn(min = 52.dp).padding(horizontal = Gutter, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(date.label(state.today), style = MaterialTheme.typography.bodyLarge)
            Text(
                "Protein ${Amounts.wholeNumber(day.protein)} g, carbs ${Amounts.wholeNumber(day.carbs)} g, fat ${Amounts.wholeNumber(day.fat)} g",
                style = MaterialTheme.typography.bodySmall, color = muted,
            )
        }
        Text(LocalEnergyUnit.current.number(day.kcal), style = Figures.Small)
        AppIcon(R.drawable.ic_chevron_right, null, Modifier.padding(start = 4.dp).size(20.dp), tint = muted)
    }
}

/** Energy per day against the goal. Touch or drag to read one day. */
@Composable
private fun EnergyChart(state: TrendsState, modifier: Modifier = Modifier) {
    val unit = LocalEnergyUnit.current
    val colours = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val axis = MaterialTheme.typography.labelSmall.copy(color = colours.onSurfaceVariant)
    val first = state.today.toEpochDay() - state.span.days + 1
    val values = remember(state.days, unit) { state.days.associate { (it.date - first).toInt() to unit.value(it.kcal).toFloat() } }
    val goal = unit.value(state.settings.goalKcal.toDouble()).toFloat()
    val gutter = with(LocalDensity.current) { 38.dp.toPx() }
    fun dayAt(x: Float, width: Int) = ((x - gutter) / (width - gutter) * state.span.days).toInt().coerceIn(0, state.span.days - 1)
    var selected by remember(state.span) { mutableStateOf<Int?>(null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val reading = selected?.let { index ->
            val day = LocalDate.ofEpochDay(first + index).label(state.today)
            values[index]?.let { "$day, ${Amounts.wholeNumber(it.toDouble())} ${unit.label}" } ?: "$day, nothing logged"
        }
        Text(
            reading ?: "Dashed line: goal, ${unit.text(state.settings.goalKcal.toDouble())}",
            style = MaterialTheme.typography.bodyMedium, color = if (reading != null) colours.onSurface else colours.onSurfaceVariant,
        )
        Canvas(
            Modifier.fillMaxWidth().height(200.dp)
                .semantics { contentDescription = "Bar chart of energy per day. The same figures are listed below." }
                .pointerInput(state.span) {
                    detectTapGestures { tap ->
                        val index = dayAt(tap.x, size.width)
                        selected = if (selected == index) null else index
                    }
                }
                .pointerInput(state.span) {
                    detectHorizontalDragGestures { change, _ -> selected = dayAt(change.position.x, size.width) }
                },
        ) {
            val labels = 22.dp.toPx()
            val plot = size.height - labels
            val top = maxOf(goal, values.values.maxOrNull() ?: 0f) * 1.08f
            fun y(value: Float) = plot - value / top * plot

            val step = majorStep(top) * 2
            var line = 0f
            while (line <= top) {
                drawLine(colours.outlineVariant, Offset(gutter, y(line)), Offset(size.width, y(line)), 1.dp.toPx())
                val text = measurer.measure(Amounts.wholeNumber(line.toDouble()), axis)
                drawText(text, topLeft = Offset(gutter - text.size.width - 6.dp.toPx(), (y(line) - text.size.height / 2).coerceAtLeast(0f)))
                line += step
            }
            val slot = (size.width - gutter) / state.span.days
            val width = minOf(slot - 2.dp.toPx(), 24.dp.toPx())
            val radius = CornerRadius(minOf(4.dp.toPx(), width / 2))
            values.forEach { (index, value) ->
                val left = gutter + index * slot + (slot - width) / 2
                val bar = Path().apply { addRoundRect(RoundRect(Rect(Offset(left, y(value)), Size(width, plot - y(value))), topLeft = radius, topRight = radius)) }
                drawPath(bar, if (selected == null || selected == index) colours.primary else colours.primary.copy(alpha = 0.35f))
            }
            drawLine(
                colours.onSurfaceVariant, Offset(gutter, y(goal)), Offset(size.width, y(goal)), 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
            )
            val every = when (state.span) { Span.Week -> 1; Span.Month -> 7; Span.Quarter -> 30 }
            for (index in state.span.days - 1 downTo 0 step every) {
                val date = LocalDate.ofEpochDay(first + index)
                val text = measurer.measure(if (state.span == Span.Week) date.dayOfWeek.name.take(3).lowercase().replaceFirstChar(Char::uppercase) else "${date.dayOfMonth}/${date.monthValue}", axis)
                val x = (gutter + index * slot + slot / 2 - text.size.width / 2).coerceIn(0f, size.width - text.size.width)
                drawText(text, topLeft = Offset(x, plot + 5.dp.toPx()))
            }
        }
    }
}
