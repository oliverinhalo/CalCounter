package app.calcounter.ui.trends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.calcounter.domain.Amounts
import app.calcounter.domain.EnergyNeed
import app.calcounter.domain.WeighIn
import app.calcounter.domain.WeightTrend
import app.calcounter.domain.WeightUnit
import app.calcounter.ui.body.BodyActions
import app.calcounter.ui.body.WeightSheet
import app.calcounter.ui.components.ActionRow
import app.calcounter.ui.components.BottomSheet
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.Note
import app.calcounter.ui.components.RowLine
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.components.TextCard
import app.calcounter.ui.energy
import app.calcounter.ui.label
import app.calcounter.ui.labelInSentence
import app.calcounter.ui.labelWithoutWeekday
import app.calcounter.ui.theme.Figures
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
fun WeightCard(state: TrendsState, actions: BodyActions) {
    val unit = state.settings.weightUnit
    var logging by remember { mutableStateOf<LocalDate?>(null) }
    var listing by remember { mutableStateOf(false) }
    var settingGoal by remember { mutableStateOf(false) }
    val points = remember(state.weighIns) { state.weighIns.map { it.toDomain() } }
    val shown = points.filter { it.day >= state.firstDay }
    Card {
        Row(Modifier.fillMaxWidth().padding(start = Gutter, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Weight", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            TextAction("Log weight", { logging = state.today })
        }
        if (points.isEmpty()) {
            Note("Log your weight now and then. With what you eat, it shows how many calories you really burn.", Modifier.padding(horizontal = Gutter).padding(bottom = 16.dp))
        } else {
            val now = WeightTrend.at(points.last().day, points) ?: points.last().kg
            val recent = remember(points) { points.filter { it.day >= state.today.toEpochDay() - EnergyNeed.WINDOW_DAYS } }
            Column(Modifier.padding(horizontal = Gutter).padding(bottom = 12.dp), Arrangement.spacedBy(4.dp)) {
                Row(Modifier.semantics(mergeDescendants = true) {}) {
                    Text(unit.text(now), Modifier.alignByBaseline(), style = Figures.Medium)
                    Text("trend", Modifier.alignByBaseline().padding(start = 8.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Note(pace(recent, now, unit, state))
            }
            if (shown.size >= 2) WeightChart(state, points, shown, Modifier.padding(horizontal = Gutter).padding(bottom = 12.dp))
            RowLine()
            ActionRow("Goal weight", { settingGoal = true }, value = state.settings.goalWeightKg?.let(unit::text) ?: "Not set")
            RowLine()
            ActionRow("Weigh-ins", { listing = true }, value = "${shown.size}")
        }
    }
    logging?.let { day ->
        val ofDay = state.weighIns.find { it.date == day.toEpochDay() }
        WeightSheet(
            if (day == state.today) "Weight" else "Weight, ${day.labelInSentence(state.today)}", (ofDay ?: state.weighIns.lastOrNull())?.kg, unit, actions.setWeightUnit, { logging = null },
            note = if (ofDay?.source != null) "Read from ${ofDay.source}. Saving here replaces it in CalCounter." else null,
            onDelete = ofDay?.takeIf { it.source == null }?.let { { logging = null; actions.deleteWeight(it) } },
        ) { logging = null; actions.saveWeight(day, it) }
    }
    if (settingGoal) {
        val height = state.settings.heightCm
        WeightSheet(
            "Goal weight", state.settings.goalWeightKg ?: state.weighIns.lastOrNull()?.kg, unit, actions.setWeightUnit, { settingGoal = false }, action = "Save goal weight",
            note = height?.let { "At your height, the NHS calls ${unit.text(kgAtBodyMassIndex(it, 18.5))} to ${unit.text(kgAtBodyMassIndex(it, 25.0))} a healthy weight for most adults." },
            onDelete = state.settings.goalWeightKg?.let { { settingGoal = false; actions.setGoalWeight(null) } }, deleteLabel = "Remove goal weight",
        ) { settingGoal = false; actions.setGoalWeight(it) }
    }
    if (listing) WeighInList(state, { listing = false }) { listing = false; logging = it }
}

private fun kgAtBodyMassIndex(heightCm: Double, index: Double) = index * heightCm * heightCm / 10_000

private fun pace(recent: List<WeighIn>, now: Double, unit: WeightUnit, state: TrendsState): String {
    fun List<WeighIn>.change() = takeIf { size > 1 && last().day - first().day >= 7 }?.let(WeightTrend::change)
    val settledFrom = state.settledFrom ?: Long.MIN_VALUE
    val settled = recent.filter { it.day >= settledFrom }.change()
    val change = settled ?: recent.change() ?: return "Its direction shows after a week or so."
    val isSteady = abs(change.perWeek) < 0.05 || abs(change.perDay) < change.standardError
    val way = if (isSteady) "Holding steady" else "${if (change.perDay < 0) "Down" else "Up"} ${unit.changeWithoutSign(change.perWeek)} a week"
    if (settled == null && !isSteady) return if (recent.first().day < settledFrom - EnergyNeed.SETTLING_DAYS) "$way." else "$way. At first that's mostly water."
    val goal = state.settings.goalWeightKg ?: return "$way."
    val left = goal - now
    val days = if (isSteady) null else WeightTrend.daysUntil(goal, now, change.perDay)
    return when {
        abs(left) < 0.3 -> "$way, and at your goal of ${unit.text(goal)}."
        days != null -> "$way. At this pace you reach ${unit.text(goal)} around ${state.today.plusDays(days.toLong()).labelWithoutWeekday(state.today)}."
        else -> "$way, with ${unit.changeWithoutSign(left)} to ${if (left < 0) "lose" else "gain"}."
    }
}

@Composable
private fun WeightChart(state: TrendsState, points: List<WeighIn>, shown: List<WeighIn>, modifier: Modifier) {
    val unit = state.settings.weightUnit
    val colours = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val axis = MaterialTheme.typography.labelSmall.copy(color = colours.onSurfaceVariant)
    val trend = remember(points, state.span) { (shown.first().day..shown.last().day).mapNotNull { day -> WeightTrend.at(day, points)?.let { WeighIn(day, it) } } }
    val goal = state.settings.goalWeightKg
    val values = shown.map { unit.value(it.kg) }
    val scale = Scale.around(values.min(), values.max(), goal?.let(unit::value), if (unit == WeightUnit.Stones) Scale.STONES else Scale.DECIMAL)
    val showsGoal = goal != null && unit.value(goal) in scale.from..scale.to
    val gutter = with(LocalDensity.current) { scale.lines.maxOf { measurer.measure(unit.mark(it), axis).size.width } + 8.dp.toPx() }
    val labels = measurer.dayLabelsHeight(axis)
    val days = state.span.days
    fun nearest(x: Float, width: Int): WeighIn {
        val day = state.firstDay + (x - gutter) / (width - gutter) * days - 0.5
        return shown.minBy { abs(it.day - day) }
    }
    var selected by remember(state.span) { mutableStateOf<WeighIn?>(null) }
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        val reading = selected?.let { "${LocalDate.ofEpochDay(it.day).label(state.today)}, ${unit.text(it.kg)}" }
        if (reading != null) Text(reading, style = MaterialTheme.typography.bodyMedium)
        else Legend(*listOfNotNull(ChartMark.Dot to "Weighed", ChartMark.Line to "Trend", (ChartMark.Dashes to "Goal").takeIf { showsGoal }).toTypedArray())
        Canvas(
            Modifier.fillMaxWidth().height(180.dp)
                .semantics { contentDescription = "Chart of your weight. The same figures are under Weigh-ins." }
                .pointerInput(state.span, shown) { detectTapGestures { tap -> nearest(tap.x, size.width).let { selected = if (selected == it) null else it } } }
                .pointerInput(state.span, shown) { detectHorizontalDragGestures { change, _ -> selected = nearest(change.position.x, size.width) } },
        ) {
            val plot = size.height - labels.toPx()
            fun x(day: Long) = gutter + ((day - state.firstDay) + 0.5f) / days * (size.width - gutter)
            fun y(value: Double) = (plot - (value - scale.from) / (scale.to - scale.from) * (plot - 8.dp.toPx())).toFloat()
            scale.lines.forEach { line ->
                drawLine(colours.outlineVariant, Offset(gutter, y(line)), Offset(size.width, y(line)), 1.dp.toPx())
                val text = measurer.measure(unit.mark(line), axis)
                drawText(text, topLeft = Offset(gutter - text.size.width - 6.dp.toPx(), (y(line) - text.size.height / 2).coerceAtLeast(0f)))
            }
            if (goal != null && showsGoal) {
                val at = y(unit.value(goal))
                drawLine(colours.onSurfaceVariant, Offset(gutter, at), Offset(size.width, at), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
            }
            shown.forEach { point ->
                val at = Offset(x(point.day), y(unit.value(point.kg)))
                drawCircle(colours.outline.copy(alpha = if (selected == null || selected == point) 0.75f else 0.3f), (if (days > 30) 2.5.dp else 4.dp).toPx(), at)
            }
            val line = Path().apply { trend.forEachIndexed { index, point -> if (index == 0) moveTo(x(point.day), y(unit.value(point.kg))) else lineTo(x(point.day), y(unit.value(point.kg))) } }
            drawPath(line, colours.primary, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            selected?.let { point ->
                val at = Offset(x(point.day), y(unit.value(point.kg)))
                drawCircle(colours.surface, 8.dp.toPx(), at)
                drawCircle(colours.primary, 6.dp.toPx(), at)
            }
            dayLabels(state, measurer, axis, plot + 5.dp.toPx()) { x(state.firstDay + it) }
        }
    }
}

/** Stones are cut into pounds: 172 lb says "12 st 4". */
private fun WeightUnit.mark(value: Double): String = if (this != WeightUnit.Stones) Amounts.format(value) else value.roundToInt().let { "${it / WeightUnit.POUNDS_PER_STONE} st ${it % WeightUnit.POUNDS_PER_STONE}" }

/** Fits the weights closely, because a kilogram is a lot and would vanish on a scale that starts at nothing. */
internal class Scale(val from: Double, val to: Double, private val step: Double) {
    val lines: List<Double> get() = generateSequence(ceil(from / step - 1e-6) * step) { it + step }.takeWhile { it <= to + step * 1e-6 }.toList()

    companion object {
        val DECIMAL = listOf(0.5, 1.0, 2.0, 5.0, 10.0, 20.0, 50.0)
        val STONES = listOf(1.0, 2.0, 7.0, 14.0, 28.0, 70.0)

        /** @param goal is only taken in when that doesn't squash the weights. */
        fun around(least: Double, most: Double, goal: Double?, steps: List<Double> = DECIMAL): Scale {
            val room = maxOf(most - least, 1.0)
            val near = goal?.takeIf { it > least - room && it < most + room }
            val low = minOf(least, near ?: least)
            val high = maxOf(most, near ?: most)
            val step = steps.firstOrNull { (high - low) / it <= 5 } ?: steps.last()
            return Scale(floor(low / step) * step, ceil(high / step) * step + if (high == low) step else 0.0, step)
        }
    }
}

@Composable
private fun WeighInList(state: TrendsState, onDismiss: () -> Unit, onOpen: (LocalDate) -> Unit) = BottomSheet(onDismiss, scrolls = false) {
    Text("Weigh-ins", Modifier.padding(horizontal = Gutter, vertical = 6.dp), style = MaterialTheme.typography.titleLarge)
    LazyColumn {
        items(state.weighIns.filter { it.date >= state.firstDay }.asReversed(), key = { it.date }) { weighIn ->
            val day = LocalDate.ofEpochDay(weighIn.date)
            ActionRow(day.label(state.today), { onOpen(day) }, body = weighIn.source, value = state.settings.weightUnit.text(weighIn.kg))
        }
    }
}

@Composable
fun NeedCard(state: TrendsState, onGoals: () -> Unit) {
    TextCard("What your body burns in a day") {
        when (val need = state.need) {
            is EnergyNeed.Measured -> {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("About ${energy(need.kcal.toDouble())}", style = Figures.Medium)
                    Note("Give or take ${energy(need.margin.toDouble())}, measured over ${need.days} days. Exercise is included.")
                }
                SecondaryButton("Set my goal from this", onGoals, Modifier.fillMaxWidth())
            }
            is EnergyNeed.NotYet -> {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (need.moreWeighIns > 0) StillNeeded(need.moreWeighIns, if (need.moreWeighIns == 1) "weigh-in to go" else "weigh-ins to go", Modifier.weight(1f))
                    if (need.moreLoggedDays > 0) StillNeeded(need.moreLoggedDays, "full ${if (need.moreLoggedDays == 1) "day" else "days"} of food to go", Modifier.weight(1f))
                }
                if (need.isSettling) Note("The first week doesn't count. It's mostly water.")
            }
            EnergyNeed.Unclear -> Note("Not clear yet. Log everything you eat, and weigh yourself at the same time of day.")
        }
    }
}

@Composable
private fun StillNeeded(count: Int, what: String, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(2.dp)) {
    Text("$count", style = Figures.Medium)
    Note(what)
}
