package app.calcounter.ui.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.units.Energy
import app.calcounter.R
import app.calcounter.data.Portion
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.domain.Food
import app.calcounter.domain.FoodPicture
import app.calcounter.domain.FoodState
import app.calcounter.domain.StateKind
import app.calcounter.ui.energy
import app.calcounter.ui.number
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import app.calcounter.ui.theme.LocalLook
import kotlinx.coroutines.delay

@Composable
fun pictureOf(food: Food, state: FoodState = food.defaultState): FoodPicture = remember(food.name, food.category, state.label) { FoodPicture.of(food.name, food.category, state.label) }

@Composable
fun pictureOf(portion: Portion): FoodPicture = pictureOf(portion.food, portion.state)

@Composable
fun pictureOf(name: String, state: String? = null): FoodPicture = remember(name, state) { FoodPicture.of(name, state = state) }

data class Tag(val label: String, val kind: StateKind)

/**
 * The minimal view puts it all on one line if it can, but never leaves out which state a weight means.
 *
 * @param source where the amount comes from, unless it was given.
 * @param besideAmount something small to tap that belongs to the food.
 * @param chosen null unless several foods are being selected.
 */
@Composable
fun FoodLine(
    name: String, picture: FoodPicture, amount: String, modifier: Modifier = Modifier, tags: List<Tag> = emptyList(), kcal: Double? = null, source: String? = null, note: String? = null,
    besideAmount: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null, clickLabel: String? = null, onLongClick: (() -> Unit)? = null, chosen: Boolean? = null, end: (@Composable RowScope.() -> Unit)? = null,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val minimal = LocalLook.current.isMinimal
    val flight = LocalPlateFlight.current
    var plate by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Row(
        modifier.fillMaxWidth()
            .then(
                if (onClick == null) Modifier.semantics(mergeDescendants = true) {} else Modifier.combinedClickable(
                    onClickLabel = clickLabel.takeIf { chosen == null }, role = if (chosen == null) Role.Button else Role.Checkbox,
                    onLongClickLabel = if (onLongClick != null && chosen == null) "More options" else null, onLongClick = onLongClick,
                    onClick = {
                        plate?.takeIf { it.isAttached }?.let { flight?.tapped(picture, it) }
                        onClick()
                    },
                ),
            )
            .semantics { if (chosen != null) toggleableState = ToggleableState(chosen) }
            .heightIn(min = if (minimal) 48.dp else 64.dp)
            .padding(start = if (minimal) Gutter else 12.dp, end = if (end == null) Gutter else 4.dp, top = if (minimal) 4.dp else 7.dp, bottom = if (minimal) 4.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (minimal) {
            if (chosen != null) CheckMark(chosen, Modifier.padding(end = 12.dp))
            val weighed = (listOf(amount) + tags.map { it.label.lowercase() }).filter { it.isNotEmpty() }.joinToString(" ")
            NameAndDetail(name, listOfNotNull(weighed, source).joinToString(", "), Modifier.weight(1f).padding(vertical = 4.dp), besideAmount)
        } else {
            Box {
                FoodPlate(picture, Modifier.onPlaced { plate = it })
                if (chosen != null) CheckMark(chosen, Modifier.align(Alignment.BottomEnd).offset(3.dp, 3.dp))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp, top = 3.dp, bottom = 3.dp), Arrangement.spacedBy(2.dp)) {
                Text(name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), maxLines = if (isRoomTight()) 8 else 3, overflow = TextOverflow.Ellipsis)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(2.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    if (amount.isNotEmpty()) Text(listOfNotNull(amount, source).joinToString(", "), style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = if (isRoomTight()) 5 else 2, overflow = TextOverflow.Ellipsis)
                    tags.forEach { StateTag(it.label, it.kind) }
                    besideAmount?.invoke()
                }
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = if (isRoomTight()) 4 else 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (kcal != null) Energy(kcal)
        end?.invoke(this)
    }
}

/** On one line if both fit there whole, and under each other otherwise. */
@Composable
internal fun NameAndDetail(name: String, detail: String, modifier: Modifier = Modifier, besideDetail: (@Composable () -> Unit)? = null) = Layout(
    {
        Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 4, overflow = TextOverflow.Ellipsis)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(detail, Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (besideDetail != null) Box(Modifier.alignByBaseline()) { besideDetail() }
        }
    },
    modifier,
) { texts, constraints ->
    val gap = 8.dp.roundToPx()
    val (first, second) = texts.map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }
    val isUnder = second.width > 0 && first.width + gap + second.width > constraints.maxWidth
    val baseline = maxOf(first[FirstBaseline], second[FirstBaseline])
    val top = if (isUnder) 0 else baseline - first[FirstBaseline]
    val secondTop = if (isUnder) first.height else baseline - second[FirstBaseline]
    layout(constraints.maxWidth, maxOf(top + first.height, secondTop + second.height)) {
        first.placeRelative(0, top)
        second.placeRelative(if (isUnder) 0 else first.width + gap, secondTop)
    }
}

/** Every row has one, so only a screen reader says the unit. */
@Composable
private fun Energy(kcal: Double) {
    val withUnit = energy(kcal)
    Text(LocalEnergyUnit.current.number(kcal), Modifier.padding(start = 12.dp).semantics { contentDescription = withUnit }, style = Figures.Small)
}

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

fun Portion.tags(): List<Tag> = listOfNotNull(state.label?.takeIf { state.kind != StateKind.AsEaten }?.let { Tag(it, state.kind) })
