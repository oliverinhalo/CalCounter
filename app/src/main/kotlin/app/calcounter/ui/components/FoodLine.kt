package app.calcounter.ui.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.units.Energy
import app.calcounter.R
import app.calcounter.data.Portion
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.domain.Food
import app.calcounter.domain.FoodPicture
import app.calcounter.domain.StateKind
import app.calcounter.ui.number
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import app.calcounter.ui.theme.LocalLook
import kotlinx.coroutines.delay

@Composable
fun pictureOf(food: Food): FoodPicture = remember(food.name, food.category) { FoodPicture.of(food.name, food.category) }

@Composable
fun pictureOf(name: String): FoodPicture = remember(name) { FoodPicture.of(name) }

/** The state a weight refers to, such as "Raw" or "Grilled". */
data class Tag(val label: String, val kind: StateKind)

/**
 * A food in any list: what it is, how much, and its energy.
 *
 * The full view gives it a plate and two lines. The minimal view puts it all on one line, with the state written out next to
 * the weight, because which state a weight means is never left out.
 *
 * @param chosen whether it is ticked, while several foods are being selected.
 * @param note a further line, such as what it was cooked with.
 * @param end buttons after the energy; they bring their own margin.
 */
@Composable
fun FoodLine(
    name: String, picture: FoodPicture, amount: String, modifier: Modifier = Modifier, tags: List<Tag> = emptyList(), kcal: Double? = null, showUnit: Boolean = true, note: String? = null,
    onClick: () -> Unit, clickLabel: String? = null, onLongClick: (() -> Unit)? = null, chosen: Boolean? = null, end: (@Composable RowScope.() -> Unit)? = null,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val minimal = LocalLook.current.isMinimal
    Row(
        modifier.fillMaxWidth()
            .combinedClickable(
                onClickLabel = clickLabel.takeIf { chosen == null }, role = if (chosen == null) Role.Button else Role.Checkbox,
                onLongClickLabel = if (onLongClick != null && chosen == null) "More options" else null, onLongClick = onLongClick, onClick = onClick,
            )
            .semantics { if (chosen != null) toggleableState = ToggleableState(chosen) }
            .heightIn(min = if (minimal) 48.dp else 64.dp)
            .padding(start = if (minimal) Gutter else 12.dp, end = if (end == null) Gutter else 4.dp, top = if (minimal) 4.dp else 7.dp, bottom = if (minimal) 4.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (minimal) {
            if (chosen != null) CheckMark(chosen, Modifier.padding(end = 12.dp))
            val detail = (listOf(amount) + tags.map { it.label.lowercase() }).filter { it.isNotEmpty() }.joinToString(" ")
            NameAndDetail(name, detail, Modifier.weight(1f))
        } else {
            Box {
                FoodPlate(picture)
                if (chosen != null) CheckMark(chosen, Modifier.align(Alignment.BottomEnd).offset(3.dp, 3.dp))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp), Arrangement.spacedBy(2.dp)) {
                Text(name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (amount.isNotEmpty()) Text(amount, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    tags.forEach { StateTag(it.label, it.kind) }
                }
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (kcal != null) Energy(kcal, showUnit && !minimal)
        end?.invoke(this)
    }
}

/** Both on one line. A long name is cut short before the weight is, but never to less than half of the line. */
@Composable
internal fun NameAndDetail(name: String, detail: String, modifier: Modifier) = Layout(
    {
        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    },
    modifier,
) { (first, second), constraints ->
    val gap = 8.dp.roundToPx()
    val room = (constraints.maxWidth - gap).coerceAtLeast(0)
    val right = second.measure(Constraints(maxWidth = maxOf(room / 2, room - first.maxIntrinsicWidth(Constraints.Infinity))))
    val left = first.measure(Constraints(maxWidth = room - right.width))
    val baseline = maxOf(left[FirstBaseline], right[FirstBaseline])
    val tops = listOf(left, right).map { it to baseline - it[FirstBaseline] }
    layout(constraints.maxWidth, tops.maxOf { (text, top) -> top + text.height }) {
        left.placeRelative(0, tops[0].second)
        right.placeRelative(left.width + gap, tops[1].second)
    }
}

/** Just the number where the unit is said once at the top. */
@Composable
private fun Energy(kcal: Double, showUnit: Boolean) {
    val unit = LocalEnergyUnit.current
    if (!showUnit) {
        Text(unit.number(kcal), Modifier.padding(start = 12.dp), style = Figures.Small)
        return
    }
    Text(
        buildAnnotatedString {
            append(unit.number(kcal))
            withStyle(SpanStyle(fontSize = MaterialTheme.typography.labelSmall.fontSize, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)) { append(" ${unit.label}") }
        },
        Modifier.padding(start = 10.dp), style = Figures.Small, maxLines = 1,
    )
}

/** Logs with one tap, and shows a tick for a moment so it's clear that it worked. */
@Composable
fun LogButton(description: String, onLog: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    var logged by remember { mutableIntStateOf(0) }
    LaunchedEffect(logged) {
        if (logged > 0) {
            delay(1_100)
            logged = 0
        }
    }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
        IconAction(if (logged > 0) R.drawable.ic_check else R.drawable.ic_add, description, {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            logged++
            onLog()
        })
    }
}

fun DiaryEntryEntity.tags(): List<Tag> = listOfNotNull(stateLabel?.takeIf { stateKind != StateKind.AsEaten }?.let { Tag(it, stateKind) })

/** The state is worth showing beside a portion's weight unless nobody could confuse it. */
fun Portion.tags(): List<Tag> = listOfNotNull(state.label?.takeIf { state.kind != StateKind.AsEaten }?.let { Tag(it, state.kind) })
