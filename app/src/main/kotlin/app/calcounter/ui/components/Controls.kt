package app.calcounter.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.calcounter.R
import app.calcounter.ui.theme.LocalLook
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** A spring, so that letting go early turns it round smoothly. */
@Composable
fun Modifier.pressScale(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
fun IconAction(@DrawableRes id: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier.size(48.dp).pressScale(interaction).clip(CircleShape)
            .clickable(interaction, LocalIndication.current, enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        Alignment.Center,
    ) { AppIcon(id, null, tint = LocalContentColor.current.copy(alpha = if (enabled) 1f else 0.38f)) }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, @DrawableRes icon: Int? = null) {
    val interaction = remember { MutableInteractionSource() }
    val colours = MaterialTheme.colorScheme
    val look = LocalLook.current
    val shape = RoundedCornerShape(18.dp)
    val fill by animateColorAsState(if (enabled) colours.primary else colours.surfaceContainerHighest, label = "button")
    val glaze = when {
        !enabled || look.isMinimal -> Modifier
        else -> Modifier.border(1.dp, Brush.verticalGradient(0f to Color.White.copy(alpha = 0.34f), 0.5f to Color.Transparent), shape)
    }
    val lift = if (!enabled || look.isMinimal || look.isDark) Modifier else Modifier.dropShadow(shape, Shadow(14.dp, colours.primary.copy(alpha = 0.28f), offset = DpOffset(0.dp, 5.dp)))
    ButtonRow(
        text, icon, if (enabled) colours.onPrimary else colours.onSurfaceVariant.copy(alpha = 0.7f),
        modifier.pressScale(interaction).then(lift).clip(shape).background(fill).then(glaze)
            .clickable(interaction, LocalIndication.current, enabled, role = Role.Button, onClick = onClick).heightIn(min = PrimaryHeight),
    )
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, @DrawableRes icon: Int? = null) {
    val interaction = remember { MutableInteractionSource() }
    val colours = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val surface = if (LocalLook.current.isMinimal) Modifier.border(1.dp, colours.outlineVariant, shape) else Modifier.background(colours.primaryContainer)
    ButtonRow(
        text, icon, if (LocalLook.current.isMinimal) colours.primary else colours.onPrimaryContainer,
        modifier.pressScale(interaction).graphicsLayer { alpha = if (enabled) 1f else 0.5f }.clip(shape).then(surface)
            .clickable(interaction, LocalIndication.current, enabled, role = Role.Button, onClick = onClick).heightIn(min = 50.dp),
    )
}

fun Modifier.asTallAsPrimary() = heightIn(min = PrimaryHeight)

private val PrimaryHeight = 56.dp

@Composable
private fun ButtonRow(text: String, icon: Int?, ink: Color, modifier: Modifier) {
    CompositionLocalProvider(LocalContentColor provides ink) {
        Row(modifier.padding(horizontal = 18.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            if (icon != null) AppIcon(icon, null, Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

/** How far the words of a [TextAction] stand in, to be taken off where they should line up with other text. */
val TextInset = 12.dp

@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, colour: Color = MaterialTheme.colorScheme.primary) {
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = TextInset),
        Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = colour.copy(alpha = if (enabled) 1f else 0.4f), textAlign = TextAlign.Center) }
}

/** @param selected -1 while nothing is chosen yet. */
@Composable
fun Choice(options: List<String>, selected: Int, modifier: Modifier = Modifier, onPanel: Boolean = false, onSelect: (Int) -> Unit) {
    val colours = MaterialTheme.colorScheme
    val look = LocalLook.current
    val at by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.82f, stiffness = 500f), label = "choice")
    val track = if (onPanel) look.panelTrack else colours.surfaceContainerHighest
    val tile = if (onPanel && !look.isMinimal) look.panelFill else if (look.isDark) colours.primary else Color.White
    val chosen = if (onPanel && !look.isMinimal) look.panel else if (look.isDark) colours.onPrimary else colours.primary
    val other = if (onPanel) look.onPanelMuted else colours.onSurfaceVariant
    val shape = RoundedCornerShape(12.dp)
    Layout(
        {
            Box(Modifier.background(tile, shape))
            options.forEachIndexed { index, option ->
                val ink by animateColorAsState(if (index == selected) chosen else other, label = "option")
                Box(
                    Modifier.clip(shape).selectable(index == selected, role = Role.RadioButton) { onSelect(index) }.heightIn(min = 44.dp).padding(horizontal = 4.dp),
                    Alignment.Center,
                ) { Text(option, style = MaterialTheme.typography.labelLarge, color = ink, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
        },
        modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(track).padding(3.dp).selectableGroup(),
    ) { all, constraints ->
        val choices = all.drop(1)
        val widths = shares(constraints.maxWidth, choices.map { it.minIntrinsicWidth(Constraints.Infinity)..it.maxIntrinsicWidth(Constraints.Infinity) })
        val height = choices.zip(widths).maxOf { (choice, width) -> choice.maxIntrinsicHeight(width) }
        val placed = choices.zip(widths).map { (choice, width) -> choice.measure(Constraints.fixed(width, height)) }
        val starts = widths.runningFold(0, Int::plus)
        layout(constraints.maxWidth, height) {
            val (left, right) = listOf(floor(at), ceil(at)).map { it.toInt().coerceIn(options.indices) }
            val between = (at - left).coerceIn(0f, 1f)
            val marker = all.first().measure(Constraints.fixed(lerp(widths[left], widths[right], between), height))
            if (at > -1f) marker.placeRelative(lerp(starts[left], starts[right], between), 0)
            placed.forEachIndexed { index, choice -> choice.placeRelative(starts[index], 0) }
        }
    }
}

/**
 * Equal shares, unless one text needs more and another has room to spare. If they don't all fit on one line, no word is broken while that can be helped.
 *
 * @param texts from the width of the longest word to that of the whole text.
 */
internal fun shares(width: Int, texts: List<IntRange>): List<Int> {
    val equal = width / texts.size
    val whole = texts.sumOf { it.last }
    val words = texts.sumOf { it.first }
    return when {
        texts.all { it.last <= equal } -> texts.map { equal }
        whole <= width -> texts.map { it.last + (width - whole) / texts.size }
        words <= width -> texts.map { it.first + (it.last - it.first) * (width - words) / (whole - words) }
        else -> texts.map { it.first * width / words }
    }
}

/** One line to swipe through, in which the [chosen] one stays in sight. */
@Composable
fun <T> ChipRow(options: List<T>, chosen: T?, modifier: Modifier = Modifier, sides: Dp = Gutter, end: @Composable RowScope.() -> Unit = {}, chip: @Composable (T) -> Unit) {
    val scroll = rememberScrollState()
    val peek = with(LocalDensity.current) { ChipPeek.roundToPx() }
    var place by remember { mutableStateOf<IntRange?>(null) }
    LaunchedEffect(place) {
        val (left, right) = place?.let { it.first to it.last } ?: return@LaunchedEffect
        if (left < scroll.value || right > scroll.value + scroll.viewportSize) scroll.scrollTo((left - peek).coerceAtLeast(0))
    }
    Row(modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = sides).selectableGroup(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        options.forEach { option ->
            val placed = if (option != chosen) Modifier else Modifier.onPlaced { chip ->
                val left = chip.positionInParent().x.roundToInt()
                place = left..left + chip.size.width
            }
            Box(placed) { chip(option) }
        }
        end()
    }
}

/** How much of the chip before the chosen one shows, so that nobody misses that there is one. */
private val ChipPeek = 44.dp

@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, detail: String? = null) =
    Chip(text, selected, Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick), detail)

@Composable
fun ToggleChip(text: String, on: Boolean, onChange: (Boolean) -> Unit) = Chip(text, on, Modifier.toggleable(on, role = Role.Checkbox, onValueChange = onChange))

/** Adds something, where a [ChoiceChip] chooses between things. */
@Composable
fun AddChip(text: String, detail: String?, onClick: () -> Unit) =
    Chip(text, false, Modifier.clickable(onClickLabel = "Add", role = Role.Button, onClick = onClick), detail) { AppIcon(R.drawable.ic_add, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) }

/** Adds something and takes it back. It keeps its place, or a second tap would add the one beside it. */
@Composable
fun OfferChip(text: String, isAdded: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val change = { wanted: Boolean ->
        if (wanted) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        onChange(wanted)
    }
    val colours = MaterialTheme.colorScheme
    Chip(text, isAdded, Modifier.toggleable(isAdded, role = Role.Checkbox, onValueChange = change), restingFill = colours.surface) {
        AppIcon(if (isAdded) R.drawable.ic_check else R.drawable.ic_add, null, Modifier.size(18.dp), tint = if (isAdded) colours.onPrimary else colours.primary)
    }
}

@Composable
private fun Chip(
    text: String, selected: Boolean, action: Modifier, detail: String? = null, restingFill: Color = MaterialTheme.colorScheme.surfaceContainerHigh, start: @Composable () -> Unit = {},
) {
    val colours = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    val fill by animateColorAsState(if (selected) colours.primary else if (LocalLook.current.isMinimal) colours.surface else restingFill, label = "chip")
    val ink by animateColorAsState(if (selected) colours.onPrimary else colours.onSurface, label = "chip text")
    val edge = if (LocalLook.current.isMinimal && !selected) Modifier.border(1.dp, colours.outlineVariant, shape) else Modifier
    Row(
        Modifier.clip(shape).background(fill).then(edge).then(action).heightIn(min = 44.dp).padding(horizontal = 14.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        start()
        Text(text, style = MaterialTheme.typography.labelLarge, color = ink)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = if (selected) ink.copy(alpha = 0.85f) else colours.onSurfaceVariant)
    }
}

@Composable
fun CheckMark(on: Boolean, modifier: Modifier = Modifier) {
    val colours = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (on) colours.primary else colours.surface, label = "tick")
    Box(modifier.size(22.dp).clip(CircleShape).background(fill).border(2.dp, if (on) colours.surface else colours.outline, CircleShape), Alignment.Center) {
        if (on) AppIcon(R.drawable.ic_check, null, Modifier.size(14.dp), tint = colours.onPrimary)
    }
}

@Composable
fun SwitchMark(on: Boolean) {
    val colours = MaterialTheme.colorScheme
    val at by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.75f, stiffness = 600f), label = "switch")
    val track by animateColorAsState(if (on) colours.primary else colours.outline.copy(alpha = 0.55f), label = "track")
    val thumb = if (on) colours.onPrimary else Color.White
    Box(
        Modifier.size(50.dp, 30.dp).drawBehind {
            drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2))
            val radius = size.height / 2 - 3.dp.toPx()
            drawCircle(thumb, radius, Offset(size.height / 2 + at * (size.width - size.height), size.height / 2))
        },
    )
}

@Composable
fun ValueSlider(value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, modifier: Modifier = Modifier, steps: Int = 0) {
    val colours = MaterialTheme.colorScheme
    val state = remember(range, steps) { SliderState(value, steps, range) }
    SideEffect { if (state.value != value) state.value = value }
    Slider(
        state, onChange, modifier,
        thumb = {
            Box(Modifier.size(28.dp).softShadow(CircleShape, 2f).clip(CircleShape).background(if (LocalLook.current.isDark) colours.primary else Color.White).border(3.dp, colours.primary, CircleShape))
        },
        track = { slider ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = 10.dp).drawBehind {
                    val share = (slider.value - range.start) / (range.endInclusive - range.start)
                    val corner = CornerRadius(size.height / 2)
                    drawRoundRect(colours.surfaceContainerHighest, cornerRadius = corner)
                    drawRoundRect(colours.primary, size = Size(size.width * share, size.height), cornerRadius = corner)
                },
            )
        },
    )
}
