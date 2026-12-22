package app.calcounter.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.calcounter.ui.theme.LocalLook
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The day drawn as a ruler on the panel: filled from the left, one block per meal, with the goal marked on the scale. Past
 * the goal the scale stretches and the overshoot changes colour, so going over is never hidden.
 *
 * @param parts energy of each meal, in the same unit as [goal].
 */
@Composable
fun DayRuler(parts: List<Double>, goal: Double, description: String, modifier: Modifier = Modifier) {
    val eaten = parts.sum()
    val look = LocalLook.current
    val scale by animateFloatAsState(maxOf(goal, eaten * 1.04, 1.0).toFloat(), spring(stiffness = 220f), label = "scale")
    val fill by animateFloatAsState(eaten.toFloat(), spring(stiffness = 220f), label = "fill")
    Canvas(modifier.fillMaxWidth().height(34.dp).semantics { contentDescription = description }) {
        val bar = 18.dp.toPx()
        val corner = CornerRadius(6.dp.toPx())
        val gap = 2.dp.toPx()
        fun x(value: Float) = value / scale * size.width

        drawRoundRect(look.panelTrack, size = Size(size.width, bar), cornerRadius = corner)
        var start = 0f
        val shown = if (eaten > 0) fill / eaten.toFloat() else 0f
        parts.filter { it > 0 }.forEach { part ->
            val end = start + part.toFloat() * shown
            val left = x(start)
            val right = (x(end) - gap).coerceAtLeast(left + 1f)
            drawRoundRect(look.panelFill, Offset(left, 0f), Size(right - left, bar), corner)
            val over = x(goal.toFloat())
            if (right > over) {
                val from = maxOf(left, over)
                drawRoundRect(look.panelOver, Offset(from, 0f), Size(right - from, bar), corner)
            }
            start = end
        }

        val major = majorStep(scale)
        var tick = 0
        while (tick * major / 5 <= scale) {
            val at = x(tick * major / 5).coerceIn(0.5f, size.width - 0.5f)
            val length = if (tick % 5 == 0) 10.dp.toPx() else 5.dp.toPx()
            drawLine(look.onPanelMuted.copy(alpha = if (tick % 5 == 0) 0.9f else 0.5f), Offset(at, bar + 6.dp.toPx()), Offset(at, bar + 6.dp.toPx() + length), 1.dp.toPx())
            tick++
        }
        val mark = x(goal.toFloat()).coerceAtMost(size.width - 1.dp.toPx())
        drawLine(look.onPanel, Offset(mark, -3.dp.toPx()), Offset(mark, size.height), 2.dp.toPx(), StrokeCap.Round)
    }
}

/** 100, 250, 500, 1,000…: the round number that gives between four and ten labelled ticks. */
internal fun majorStep(scale: Float): Float {
    var step = 100f
    val factors = floatArrayOf(2.5f, 2f, 2f)
    var i = 0
    while (scale / step > 9) step *= factors[i++ % 3]
    return step
}

/**
 * A ruler that slides under a fixed pointer, like the scale on a kitchen balance. Each step gives a haptic tick.
 *
 * @param step value of one tick; dragging snaps to it, while [value] itself may lie between ticks after typing.
 */
@Composable
fun RulerDial(
    value: Double, step: Double, max: Double, description: String, valueText: String,
    onChange: (Double) -> Unit, modifier: Modifier = Modifier, spacing: Dp = 11.dp,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val spacingPx = with(LocalDensity.current) { spacing.toPx() }
    val report by rememberUpdatedState(onChange)
    var dragging by remember { mutableStateOf(false) }
    var last by remember { mutableIntStateOf((value / step).roundToInt()) }
    val position = remember { Animatable((value / step).toFloat()) }
    val end = (max / step).toFloat()
    LaunchedEffect(value, step) {
        last = (value / step).roundToInt()
        if (!dragging) position.animateTo((value / step).toFloat(), spring(stiffness = 500f))
    }
    val drag = rememberDraggableState { delta ->
        scope.launch {
            position.snapTo((position.value - delta / spacingPx).coerceIn(1f, end))
            val now = position.value.roundToInt()
            if (now != last) {
                last = now
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                report(now * step)
            }
        }
    }
    val colours = MaterialTheme.colorScheme
    Canvas(
        modifier.fillMaxWidth().height(60.dp)
            .draggable(
                drag, Orientation.Horizontal,
                onDragStarted = { dragging = true },
                onDragStopped = { velocity ->
                    dragging = false
                    val target = (position.value - velocity / spacingPx * 0.12f).roundToInt().toFloat().coerceIn(1f, end)
                    if (target.roundToInt() != last) report(target * step)
                    position.animateTo(target, spring(stiffness = 300f))
                },
            )
            .semantics {
                contentDescription = description
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat().coerceIn(0f, max.toFloat()), 0f..max.toFloat())
                setProgress { target ->
                    report((target / step).roundToInt().coerceAtLeast(1) * step)
                    true
                }
            },
    ) {
        val centre = size.width / 2
        val reach = (centre / spacingPx).toInt() + 1
        val here = position.value
        for (tick in (here.toInt() - reach)..(here.toInt() + reach + 1)) {
            if (tick < 0 || tick > end) continue
            val at = centre + (tick - here) * spacingPx
            val fade = (1.15f - abs(at - centre) / centre).coerceIn(0f, 1f)
            val length = when { tick % 10 == 0 -> 30.dp; tick % 5 == 0 -> 22.dp; else -> 13.dp }.toPx()
            val colour: Color = if (tick % 5 == 0) colours.onSurfaceVariant else colours.outline
            drawLine(colour.copy(alpha = fade), Offset(at, 8.dp.toPx()), Offset(at, 8.dp.toPx() + length), 1.5.dp.toPx(), StrokeCap.Round)
        }
        drawLine(colours.tertiary, Offset(centre, 0f), Offset(centre, 46.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
    }
}
