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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.calcounter.R
import app.calcounter.ui.theme.LocalLook

/** Shrinks slightly while pressed. A spring, so letting go early turns it round smoothly. */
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

/** The one thing a screen is for: glazed cobalt with a highlight along its top edge. */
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

/** Next to a [PrimaryButton], give it the height of one with [asTallAsPrimary]. */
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

/** An action written out, without a surface of its own. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, colour: Color = MaterialTheme.colorScheme.primary) {
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 12.dp),
        Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = colour.copy(alpha = if (enabled) 1f else 0.4f), textAlign = TextAlign.Center) }
}

/** Two or three options side by side, with a tile that slides to the chosen one. */
@Composable
fun Choice(options: List<String>, selected: Int, modifier: Modifier = Modifier, onPanel: Boolean = false, onSelect: (Int) -> Unit) {
    val colours = MaterialTheme.colorScheme
    val look = LocalLook.current
    val at by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.82f, stiffness = 500f), label = "choice")
    val track = if (onPanel) look.panelTrack else colours.surfaceContainerHighest
    val tile = if (onPanel && !look.isMinimal) look.panelFill else if (look.isDark) colours.primary else Color.White
    val chosen = if (onPanel && !look.isMinimal) look.panel else if (look.isDark) colours.onPrimary else colours.primary
    val other = if (onPanel) look.onPanelMuted else colours.onSurfaceVariant
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(track).padding(3.dp).drawBehind {
            val width = size.width / options.size
            drawRoundRect(tile, Offset(at * width, 0f), Size(width, size.height), CornerRadius(12.dp.toPx()))
        }.selectableGroup(),
    ) {
        options.forEachIndexed { index, option ->
            val ink by animateColorAsState(if (index == selected) chosen else other, label = "option")
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).selectable(index == selected, role = Role.RadioButton) { onSelect(index) }.heightIn(min = 44.dp).padding(horizontal = 4.dp),
                Alignment.Center,
            ) { Text(option, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** One of several options, with an optional [detail] such as its weight. */
@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, detail: String? = null) =
    Chip(text, selected, Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick), detail)

/** An option that can be on together with others. */
@Composable
fun ToggleChip(text: String, on: Boolean, onChange: (Boolean) -> Unit) = Chip(text, on, Modifier.toggleable(on, role = Role.Checkbox, onValueChange = onChange))

@Composable
private fun Chip(text: String, selected: Boolean, action: Modifier, detail: String? = null) {
    val colours = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    val fill by animateColorAsState(if (selected) colours.primary else if (LocalLook.current.isMinimal) colours.surface else colours.surfaceContainerHigh, label = "chip")
    val ink by animateColorAsState(if (selected) colours.onPrimary else colours.onSurface, label = "chip text")
    val edge = if (LocalLook.current.isMinimal && !selected) Modifier.border(1.dp, colours.outlineVariant, shape) else Modifier
    Row(
        Modifier.clip(shape).background(fill).then(edge).then(action).heightIn(min = 44.dp).padding(horizontal = 14.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = ink)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = if (selected) ink.copy(alpha = 0.85f) else colours.onSurfaceVariant)
    }
}

/** Only the picture of a tick box; the row around it is what gets tapped. */
@Composable
fun CheckMark(on: Boolean, modifier: Modifier = Modifier) {
    val colours = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (on) colours.primary else colours.surface, label = "tick")
    Box(modifier.size(22.dp).clip(CircleShape).background(fill).border(2.dp, if (on) colours.surface else colours.outline, CircleShape), Alignment.Center) {
        if (on) AppIcon(R.drawable.ic_check, null, Modifier.size(14.dp), tint = colours.onPrimary)
    }
}

/** Only the picture of a switch; the row around it is what gets tapped. */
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

/** A slider whose value belongs to the caller. */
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
