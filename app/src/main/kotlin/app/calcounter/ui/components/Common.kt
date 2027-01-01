package app.calcounter.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calcounter.R
import app.calcounter.domain.StateKind
import app.calcounter.ui.theme.LocalLook

val Gutter = 18.dp

private val numberWithUnit = Regex("(?<=\\d) (?=(?:g|ml|kg|kcal|kJ|st|lb)\\b)")

/** Muted text in which "(100 g)" never ends a line with "(100". Whatever reads the screen still gets the plain text. */
@Composable
fun Detail(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyMedium, maxLines: Int = Int.MAX_VALUE) = Text(
    text.replace(numberWithUnit, "\u00A0"), modifier.semantics { this.text = AnnotatedString(text) },
    style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = maxLines, overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
)

/** Few words fit beside each other when the text is large, or the window narrow. A phone's own "Screen zoom" goes down to 320 dp. */
@Composable
@ReadOnlyComposable
fun isRoomTight(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() / fontScale } < 328.dp

/** The name of an action under its icon. It gets smaller rather than break a word in two, because a line for each word is always enough. */
@Composable
fun ActionName(text: String, lines: Int = text.count { it == ' ' } + 1) {
    val style = MaterialTheme.typography.labelMedium
    Text(text, style = style, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, maxLines = lines, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize))
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier) = Detail(text, modifier)

/** Lines text on the page up with the text inside cards. */
val PageGutter = CardMargin + 10.dp

/** @param description null when nearby text already says the same. */
@Composable
fun AppIcon(@DrawableRes id: Int, description: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    Icon(painterResource(id), description, modifier, tint)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    val start = if (LocalLook.current.isMinimal) Gutter else PageGutter
    Row(modifier.fillMaxWidth().padding(start = start, end = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        trailing()
    }
}

@Composable
fun TextCard(title: String, content: @Composable ColumnScope.() -> Unit) = Card {
    Column(Modifier.padding(horizontal = Gutter, vertical = 14.dp), Arrangement.spacedBy(12.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
fun RowLine(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().padding(horizontal = Gutter).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)))

/** Begins where the names do, beside the plates. */
@Composable
fun FoodRowLine() = RowLine(Modifier.padding(start = FoodLinePadding + usualPlateSize() + FoodLinePadding - Gutter))

/** Uncooked is an outline and cooked is filled, so the two can be told apart without reading or relying on colour. */
@Composable
fun StateTag(label: String, kind: StateKind, modifier: Modifier = Modifier) {
    val colours = MaterialTheme.colorScheme
    val filled = kind == StateKind.Cooked
    val shape = RoundedCornerShape(7.dp)
    Text(
        label,
        modifier.clip(shape).background(if (filled) colours.primaryContainer else Color.Transparent).border(1.dp, if (filled) Color.Transparent else colours.outline.copy(alpha = 0.7f), shape)
            .padding(horizontal = 7.dp, vertical = 1.dp),
        style = MaterialTheme.typography.labelSmall, color = if (filled) colours.onPrimaryContainer else colours.onSurfaceVariant, maxLines = 2,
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

/** Points down while there is more to see. */
@Composable
fun Chevron(isOpen: Boolean, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val turn by animateFloatAsState(if (isOpen) 180f else 0f, label = "chevron")
    AppIcon(R.drawable.ic_expand_more, null, modifier.size(20.dp).rotate(turn), tint)
}

/**
 * A row of a card that opens to show what belongs to it.
 *
 * @param sides none for rows of food, which stand in by themselves.
 */
@Composable
fun FoldedRow(title: String, body: String? = null, sides: Dp = Gutter, content: @Composable ColumnScope.() -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.animateContentSize(spring(stiffness = 500f))) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = if (isOpen) "Show less" else "Show more", role = Role.Button) { isOpen = !isOpen }.heightIn(min = 56.dp).padding(horizontal = Gutter, vertical = 10.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Words(title, body)
            Chevron(isOpen)
        }
        if (isOpen) Column(Modifier.padding(horizontal = sides).padding(bottom = 16.dp), Arrangement.spacedBy(12.dp), content = content)
    }
}

/** A line that shows more or less of what belongs to it. */
@Composable
fun Expander(text: String, isOpen: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, start: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().clickable(onClickLabel = if (isOpen) "Show less" else "Show more", role = Role.Button, onClick = onToggle).heightIn(min = 48.dp).padding(horizontal = Gutter, vertical = 6.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        start()
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Chevron(isOpen)
    }
}

@Composable
fun Labelled(label: String, note: String? = null, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        if (note != null) Detail(note)
    }
    content()
}

@Composable
private fun RowScope.Words(title: String, body: String?) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (body != null) Detail(body)
    }
}

@Composable
fun Badge(@DrawableRes icon: Int, modifier: Modifier = Modifier) {
    if (LocalLook.current.isMinimal) return
    Box(modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
        AppIcon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
fun Dot(colour: Color, modifier: Modifier = Modifier) = Box(modifier.size(8.dp).background(colour, CircleShape))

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
