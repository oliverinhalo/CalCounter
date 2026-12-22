package app.calcounter.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import app.calcounter.domain.StateKind
import app.calcounter.ui.theme.LocalLook

/** Side margin of everything inside a card or a page. */
val Gutter = 18.dp

/** Where text on the page starts, so that it lines up with the text inside cards. */
val PageGutter = CardMargin + 10.dp

/** @param description null when nearby text already says the same. */
@Composable
fun AppIcon(@DrawableRes id: Int, description: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    Icon(painterResource(id), description, modifier, tint)

/** Names the cards below it. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    val start = if (LocalLook.current.isMinimal) Gutter else PageGutter
    Row(modifier.fillMaxWidth().padding(start = start, end = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        trailing()
    }
}

/** A hairline between rows, lined up with their text. */
@Composable
fun RowLine(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().padding(horizontal = Gutter).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)))

/**
 * Says which state a weight refers to. Uncooked is an outline and cooked is filled, so the two can be told apart
 * without reading or relying on colour.
 */
@Composable
fun StateTag(label: String, kind: StateKind, modifier: Modifier = Modifier) {
    val colours = MaterialTheme.colorScheme
    val filled = kind == StateKind.Cooked
    val shape = RoundedCornerShape(7.dp)
    Text(
        label,
        modifier.clip(shape).background(if (filled) colours.primaryContainer else Color.Transparent).border(1.dp, if (filled) Color.Transparent else colours.outline.copy(alpha = 0.7f), shape)
            .padding(horizontal = 7.dp, vertical = 1.dp),
        style = MaterialTheme.typography.labelSmall, color = if (filled) colours.onPrimaryContainer else colours.onSurfaceVariant, maxLines = 1,
    )
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(body, Modifier.widthIn(max = 420.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.padding(top = 8.dp)) { action() }
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, body: String? = null, @DrawableRes icon: Int? = null) {
    Row(
        modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 60.dp).padding(horizontal = Gutter, vertical = 10.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        if (icon != null) Badge(icon)
        Words(title, body)
        SwitchMark(checked)
    }
}

@Composable
fun ActionRow(title: String, onClick: () -> Unit, modifier: Modifier = Modifier, body: String? = null, @DrawableRes icon: Int? = null, value: String? = null) {
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(horizontal = Gutter, vertical = 10.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        if (icon != null) Badge(icon)
        Words(title, body)
        if (value != null) Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A control under the question it answers, with a line to explain it where the question alone isn't clear. */
@Composable
fun Labelled(label: String, note: String? = null, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    content()
}

@Composable
private fun RowScope.Words(title: String, body: String?) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** An icon on a tinted tile. Left out of the minimal view, where the words are enough. */
@Composable
fun Badge(@DrawableRes icon: Int, modifier: Modifier = Modifier) {
    if (LocalLook.current.isMinimal) return
    Box(modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
        AppIcon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

/** A coloured dot that ties a label to its bar. */
@Composable
fun Dot(colour: Color, modifier: Modifier = Modifier) = Box(modifier.size(8.dp).background(colour, CircleShape))

/** A number whose digits roll to their new value, each in its own place. */
@Composable
fun RollingFigure(text: String, style: TextStyle, modifier: Modifier = Modifier, colour: Color = LocalContentColor.current) {
    Row(modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }) {
        text.forEachIndexed { index, character ->
            // Counted from the right, so tens stay tens when a digit is added in front.
            key(text.length - index) {
                AnimatedContent(
                    character, label = "digit",
                    transitionSpec = {
                        val up = if (targetState > initialState) 1 else -1
                        (slideInVertically(tween(260)) { it * up / 2 } + fadeIn(tween(200))) togetherWith (slideOutVertically(tween(200)) { -it * up / 2 } + fadeOut(tween(120)))
                    },
                ) { Text(it.toString(), style = style, color = colour) }
            }
        }
    }
}
