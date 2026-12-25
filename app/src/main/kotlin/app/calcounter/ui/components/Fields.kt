package app.calcounter.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calcounter.ui.theme.Figures
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.takeWhile

/**
 * Every keystroke is reported before the box itself shows it, so a caller that stores the string in snapshot state can never
 * be behind and put an older text back while somebody types.
 */
@Stable
class Typing internal constructor(initial: String, private val allowed: (Char) -> Boolean, private val longest: Int, private val report: (String) -> Unit) {
    val box = TextFieldState(initial)
    private var known = initial

    val filter: InputTransformation = InputTransformation {
        val typed = asCharSequence().toString()
        val kept = typed.filter(allowed).take(longest)
        if (kept != typed) replace(0, length, kept)
        if (kept != known) {
            known = kept
            report(kept)
        }
    }

    internal fun follow(value: String) {
        if (value == known) return
        known = value
        box.setTextAndPlaceCursorAtEnd(value)
    }
}

@Composable
fun rememberTyping(value: String, onChange: (String) -> Unit, longest: Int = 300, allowed: (Char) -> Boolean = { it != '\n' }): Typing {
    val report by rememberUpdatedState(onChange)
    val typing = remember { Typing(value, allowed, longest) { report(it) } }
    SideEffect { typing.follow(value) }
    return typing
}

/** @param isSuggestion what's in it was suggested, so the first letter typed replaces all of it. */
@Composable
fun AppField(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, suffix: String? = null, supporting: String? = null, isError: Boolean = false,
    typing: Typing = rememberTyping(value, onChange), secret: Boolean = false, lines: TextFieldLineLimits = TextFieldLineLimits.SingleLine,
    isSuggestion: Boolean = false,
    keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), onAction: KeyboardActionHandler? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused && isSuggestion) typing.box.edit { selectAll() } }
    val colours = MaterialTheme.colorScheme
    val edge by animateColorAsState(if (isError) colours.error else if (focused) colours.primary else Color.Transparent, label = "edge")
    val style = MaterialTheme.typography.bodyLarge.copy(color = colours.onSurface)
    val decorator = TextFieldDecorator { inner ->
        val shape = MaterialTheme.shapes.medium
        Column(
            Modifier.fillMaxWidth().clip(shape).background(colours.surfaceContainerHigh).border(2.dp, edge, shape).heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = if (isError) colours.error else if (focused) colours.primary else colours.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.weight(1f).alignByBaseline()) { inner() }
                if (suffix != null) Text(suffix, Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyMedium, color = colours.onSurfaceVariant)
            }
        }
    }
    Column(modifier, Arrangement.spacedBy(4.dp)) {
        val field = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { if (isError) error(supporting ?: "Not valid") }
        if (secret) {
            BasicSecureTextField(
                typing.box, field, inputTransformation = typing.filter, textStyle = style, keyboardOptions = keyboard, onKeyboardAction = onAction,
                interactionSource = interaction, cursorBrush = SolidColor(colours.primary), decorator = decorator,
            )
        } else {
            BasicTextField(
                typing.box, field, inputTransformation = typing.filter, textStyle = style, keyboardOptions = keyboard, onKeyboardAction = onAction, lineLimits = lines,
                interactionSource = interaction, cursorBrush = SolidColor(colours.primary), decorator = decorator,
            )
        }
        if (supporting != null) {
            Text(supporting, Modifier.padding(horizontal = 14.dp), style = MaterialTheme.typography.bodySmall, color = if (isError) colours.error else colours.onSurfaceVariant)
        }
    }
}

@Composable
fun SideBySide(vararg fields: @Composable (Modifier) -> Unit) {
    if (isRoomTight()) {
        fields.forEach { it(Modifier.fillMaxWidth()) }
    } else {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { fields.forEach { it(Modifier.weight(1f)) } }
    }
}

internal fun isPartOfNumber(c: Char) = c.isDigit() || c in ".,/½¼¾ "

@Composable
fun NumberField(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    suffix: String? = null, isError: Boolean = false, supporting: String? = null, imeAction: ImeAction = ImeAction.Next,
) = AppField(
    value, onChange, label, modifier, suffix, supporting, isError, rememberTyping(value, onChange, longest = 8, allowed = ::isPartOfNumber),
    keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = imeAction),
)

@Composable
fun FigureField(amount: String, onChange: (String) -> Unit, label: String, modifier: Modifier, sums: Boolean = false) {
    val focus = LocalFocusManager.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val typing = if (sums) rememberTyping(amount, onChange, LONGEST_SUM, ::isPartOfSum) else rememberTyping(amount, onChange, longest = 7, ::isPartOfNumber)
    // What was there stays selected until something is typed, however often it's tapped, so that a new weight replaces the old one.
    LaunchedEffect(focused) {
        if (!focused) return@LaunchedEffect
        val before = typing.box.text.toString()
        typing.box.edit { selectAll() }
        interaction.interactions.filterIsInstance<PressInteraction.Release>().takeWhile { typing.box.text.contentEquals(before) }.collect { typing.box.edit { selectAll() } }
    }
    BasicTextField(
        typing.box, modifier.width(IntrinsicSize.Min).widthIn(min = 44.dp).semantics { contentDescription = label }, inputTransformation = typing.filter,
        textStyle = (if (amount.length > (if (isRoomTight()) 6 else 9)) Figures.Medium else if (amount.length > 5) Figures.Large else Figures.Display).copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), lineLimits = TextFieldLineLimits.SingleLine, interactionSource = interaction,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), onKeyboardAction = { focus.clearFocus() },
    )
}
