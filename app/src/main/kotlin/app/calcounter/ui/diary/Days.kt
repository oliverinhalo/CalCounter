package app.calcounter.ui.diary

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.calcounter.R
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.energy
import app.calcounter.ui.theme.LocalLook
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

private data class RingColours(val track: Color, val fill: Color, val over: Color, val onFill: Color, val ink: Color, val muted: Color)

/** A swipe goes to the seven days before or after. */
@Composable
fun DayStrip(state: DiaryState, onShow: (LocalDate) -> Unit) {
    val colours = LocalLook.current.run { RingColours(panelTrack, panelFill, panelOver, onFill = panel, ink = onPanel, muted = onPanelMuted) }
    var dragged by remember { mutableFloatStateOf(0f) }
    val enough = with(LocalDensity.current) { 56.dp.toPx() }
    val swipe = Modifier.draggable(
        rememberDraggableState { dragged += it }, Orientation.Horizontal, onDragStarted = { dragged = 0f },
        onDragStopped = { if (abs(dragged) > enough) onShow(state.date.plusDays(if (dragged < 0) DAYS_IN_STRIP else -DAYS_IN_STRIP)) },
    )
    Row(Modifier.fillMaxWidth().then(swipe).selectableGroup(), Arrangement.SpaceBetween) {
        firstDayInStrip(state.date, state.today).let { first -> (0 until DAYS_IN_STRIP).map(first::plusDays) }.forEach { day ->
            DayButton(day, state, state.week[day], day == state.date, colours, Modifier.weight(1f, fill = false), 2.dp, { onShow(day) }) { WeekdayLetter(day.dayOfWeek, colours.muted) }
        }
    }
}

/** @param above belongs to the button, so that a tap on it counts. */
@Composable
private fun DayButton(
    day: LocalDate, state: DiaryState, energy: DayEnergy?, isChosen: Boolean, colours: RingColours, modifier: Modifier, room: Dp, onClick: () -> Unit, above: @Composable () -> Unit = {},
) {
    val eaten = energy?.eatenKcal ?: 0.0
    val share by animateFloatAsState((eaten / state.settings.goalKcalOn(day, energy?.exerciseKcal ?: 0.0).coerceAtLeast(1.0)).toFloat(), spring(stiffness = 220f), label = "day")
    val description = "${day.format(SPOKEN_DAY)}, ${energy(eaten)}"
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).selectable(isChosen, role = Role.Tab, onClick = onClick).clearAndSetSemantics { contentDescription = description; selected = isChosen }
            .padding(horizontal = 3.dp, vertical = room),
        Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally,
    ) {
        above()
        val ink = if (isChosen) colours.onFill else if (day > state.today) colours.muted else colours.ink
        Box(
            Modifier.widthIn(max = 38.dp).fillMaxWidth().aspectRatio(1f).drawBehind {
                val line = 3.5.dp.toPx()
                val stroke = Stroke(line, cap = StrokeCap.Round)
                val inset = Offset(line / 2, line / 2)
                val ring = Size(size.width - line, size.height - line)
                if (isChosen) drawCircle(colours.fill, size.minDimension / 2 - line * 1.5f)
                drawArc(colours.track, 0f, 360f, false, inset, ring, style = stroke)
                if (share > 0.01f) drawArc(if (share > 1.1f) colours.over else colours.fill, -90f, 360f * share.coerceAtMost(1f), false, inset, ring, style = stroke)
                if (day == state.today) drawCircle(ink, 1.75.dp.toPx(), Offset(size.width / 2, size.height * 0.79f))
            },
            Alignment.Center,
        ) {
            Text("${day.dayOfMonth}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = ink)
        }
    }
}

@Composable
private fun WeekdayLetter(day: DayOfWeek, colour: Color, modifier: Modifier = Modifier) =
    Text(day.getDisplayName(TextStyle.NARROW, Locale.UK), modifier, style = MaterialTheme.typography.labelSmall, color = colour, textAlign = TextAlign.Center)

/** For choosing a day with a tap. A swipe goes to the month before or after. */
@Composable
fun MonthView(chosen: LocalDate, state: DiaryState, daysOf: (YearMonth) -> Flow<Map<LocalDate, DayEnergy>>, onChoose: (LocalDate) -> Unit) = Column(Modifier.fillMaxWidth()) {
    val pages = rememberPagerState(MONTHS_EACH_WAY) { 2 * MONTHS_EACH_WAY + 1 }
    val scope = rememberCoroutineScope()
    fun monthOn(page: Int) = YearMonth.from(chosen).plusMonths((page - MONTHS_EACH_WAY).toLong())
    fun turn(by: Int) = scope.launch { pages.animateScrollToPage(pages.targetPage + by) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(R.drawable.ic_chevron_left, "Previous month", { turn(-1) })
        Text(
            monthOn(pages.targetPage).format(MONTH_AND_YEAR), Modifier.weight(1f).semantics { heading(); liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
        )
        IconAction(R.drawable.ic_chevron_right, "Next month", { turn(1) })
    }
    HorizontalPager(pages, verticalAlignment = Alignment.Top) { page -> Month(monthOn(page), chosen, state, daysOf, onChoose) }
}

@Composable
private fun Month(month: YearMonth, chosen: LocalDate, state: DiaryState, daysOf: (YearMonth) -> Flow<Map<LocalDate, DayEnergy>>, onChoose: (LocalDate) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val colours = RingColours(scheme.surfaceContainerHighest, scheme.primary, scheme.error, scheme.onPrimary, scheme.onSurface, scheme.onSurfaceVariant)
    val days by remember(month) { daysOf(month) }.collectAsState(emptyMap())
    // Today isn't over yet, and a half-eaten day would drag the average down.
    val finished = days.filter { (day, energy) -> day < state.today && energy.eatenKcal > 0 }.values
    Column(Modifier.fillMaxWidth()) {
        Text(
            if (finished.isEmpty()) "Nothing logged" else "${if (finished.size == 1) "1 day" else "${finished.size} days"} logged, ${energy(finished.sumOf { it.eatenKcal } / finished.size)} a day",
            Modifier.fillMaxWidth().padding(bottom = 12.dp), scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
        )
        Row(Modifier.padding(horizontal = Gutter)) { DayOfWeek.entries.forEach { WeekdayLetter(it, scheme.onSurfaceVariant, Modifier.weight(1f)) } }
        val blanks = month.atDay(1).dayOfWeek.ordinal
        // Always six, so that the sheet doesn't change its height from month to month.
        repeat(6) { week ->
            Row(Modifier.fillMaxWidth().padding(horizontal = Gutter).selectableGroup()) {
                repeat(7) { weekday ->
                    val dayOfMonth = week * 7 + weekday - blanks + 1
                    if (month.isValidDay(dayOfMonth)) month.atDay(dayOfMonth).let { day -> DayButton(day, state, days[day], day == chosen, colours, Modifier.weight(1f), 5.dp, { onChoose(day) }) }
                    else Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private const val MONTHS_EACH_WAY = 600
private val MONTH_AND_YEAR = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)
private val SPOKEN_DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)
