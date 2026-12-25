package app.calcounter.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.calcounter.ui.theme.LocalLook

/** Tiles of the same size, with [most] to a row where they fit. */
@Composable
fun <T> TileGrid(items: List<T>, modifier: Modifier = Modifier, most: Int = 3, tile: @Composable (T, Modifier) -> Unit) {
    val columns = if (isRoomTight()) 2 else most
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        items.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(8.dp)) {
                row.forEach { tile(it, Modifier.weight(1f).fillMaxHeight()) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * Something to tap that is quicker to recognise than to read.
 *
 * @param chosen null for a tile that does something at once instead of being one of several choices.
 */
@Composable
fun PictureTile(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, detail: String? = null, chosen: Boolean? = null, picture: (@Composable () -> Unit)? = null) {
    val colours = MaterialTheme.colorScheme
    val isPlain = LocalLook.current.isMinimal
    val shown = picture.takeUnless { isPlain }
    val shape = MaterialTheme.shapes.medium
    val interaction = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (chosen == true) colours.primary else if (isPlain) colours.surface else colours.surfaceContainerHigh, label = "tile")
    val ink by animateColorAsState(if (chosen == true) colours.onPrimary else colours.onSurface, label = "tile text")
    val action = if (chosen == null) Modifier.clickable(interaction, LocalIndication.current, role = Role.Button, onClick = onClick)
    else Modifier.selectable(chosen, interaction, LocalIndication.current, role = Role.RadioButton, onClick = onClick)
    Column(
        modifier.pressScale(interaction).clip(shape).background(fill).then(if (isPlain && chosen != true) Modifier.border(1.dp, colours.outlineVariant, shape) else Modifier)
            .then(action).heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 10.dp),
        if (shown == null) Arrangement.Center else Arrangement.Top, Alignment.CenterHorizontally,
    ) {
        if (shown != null) CompositionLocalProvider(LocalContentColor provides ink, content = shown)
        Text(label, if (shown == null) Modifier else Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge, color = ink, textAlign = TextAlign.Center)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = if (chosen == true) ink else colours.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
