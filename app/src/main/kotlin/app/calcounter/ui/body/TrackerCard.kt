package app.calcounter.ui.body

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.calcounter.R
import app.calcounter.data.BodyDay
import app.calcounter.data.db.ExerciseEntity
import app.calcounter.data.db.WeighInEntity
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.Tracker
import app.calcounter.domain.Amounts
import app.calcounter.domain.WeightUnit
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.LogButton
import app.calcounter.ui.components.NameAndDetail
import app.calcounter.ui.components.Plate
import app.calcounter.ui.components.RowLine
import app.calcounter.ui.energy
import app.calcounter.ui.label
import app.calcounter.ui.labelInside
import app.calcounter.ui.number
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalEnergyUnit
import app.calcounter.ui.theme.LocalLook
import java.time.LocalDate

/** Water, exercise and weight at the end of a day, as far as the user wants to keep them. */
@Composable
fun TrackerCard(date: LocalDate, today: LocalDate, body: BodyDay, settings: Settings, actions: BodyActions, modifier: Modifier = Modifier) {
    var opened by remember(date) { mutableStateOf<Tracker?>(null) }
    var changing by remember(date) { mutableStateOf<ExerciseEntity?>(null) }
    Card(modifier) {
        Column(Modifier.padding(vertical = if (LocalLook.current.isMinimal) 0.dp else 4.dp)) {
            Tracker.entries.filter { it in settings.trackers }.forEachIndexed { index, tracker ->
                if (index > 0 && !LocalLook.current.isMinimal) RowLine(Modifier.padding(start = 52.dp))
                when (tracker) {
                    Tracker.Water -> TrackerRow(
                        "Water", "${Amounts.wholeNumber(body.waterMl.toDouble())} of ${Amounts.wholeNumber(settings.waterGoalMl.toDouble())} ml",
                        { WaterGlass(body.waterMl.toFloat() / settings.waterGoalMl.coerceAtLeast(1)) }, { opened = Tracker.Water },
                    ) { LogButton("Add ${settings.glassMl} ml of water") { actions.addGlass(date) } }
                    Tracker.Exercise -> {
                        TrackerRow("Exercise", exerciseText(body, settings.exerciseCounts), { PlateIcon(R.drawable.ic_exercise) }, { opened = Tracker.Exercise }) {
                            Add(R.drawable.ic_add, "Add exercise") { opened = Tracker.Exercise }
                        }
                        body.exercise.forEach { key(it.source, it.startedAt, it.id) { ExerciseLine(it) { changing = it } } }
                    }
                    Tracker.Weight -> {
                        val isOfDay = body.weight?.date == date.toEpochDay()
                        TrackerRow("Weight", weightText(body.weight, isOfDay, settings.weightUnit, today), { PlateIcon(R.drawable.ic_monitor_weight) }, { opened = Tracker.Weight }) {
                            Add(if (isOfDay) R.drawable.ic_edit else R.drawable.ic_add, if (isOfDay) "Change weight" else "Log weight") { opened = Tracker.Weight }
                        }
                    }
                }
            }
        }
    }
    val close = { opened = null; changing = null }
    val ofDay = body.weight?.takeIf { it.date == date.toEpochDay() }
    when {
        changing != null || opened == Tracker.Exercise -> ExerciseSheet(date, changing, body.weight?.kg, settings.exerciseCounts, actions, close)
        opened == Tracker.Water -> WaterSheet(
            if (date == today) "Water" else "Water, ${date.labelInside(today)}", WaterPlan(body.waterMl, settings.waterGoalMl, settings.glassMl), close,
        ) { close(); actions.saveWater(date, it) }
        opened == Tracker.Weight -> WeightSheet(
            if (date == today) "Weight" else "Weight, ${date.labelInside(today)}", body.weight?.kg, settings.weightUnit, actions.setWeightUnit, close,
            note = if (ofDay?.source != null) "Read from ${ofDay.source}. Saving here replaces it in CalCounter." else "The same time each day works best, such as before breakfast.",
            onDelete = ofDay?.takeIf { it.source == null }?.let { { close(); actions.deleteWeight(it) } },
        ) { close(); actions.saveWeight(date, it) }
    }
}

@Composable
private fun exerciseText(body: BodyDay, counts: Boolean): String =
    if (body.exercise.isEmpty()) "Nothing yet" else energy(body.exerciseKcal) + if (counts) ", added to your goal" else ""

private fun weightText(weight: WeighInEntity?, isOfDay: Boolean, unit: WeightUnit, today: LocalDate): String = when {
    weight == null -> "Not logged yet"
    isOfDay -> unit.text(weight.kg)
    else -> "${unit.text(weight.kg)}, ${LocalDate.ofEpochDay(weight.date).labelInside(today)}"
}

@Composable
private fun TrackerRow(title: String, detail: String, picture: @Composable () -> Unit, onOpen: () -> Unit, action: @Composable () -> Unit) {
    val minimal = LocalLook.current.isMinimal
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Change", role = Role.Button, onClick = onOpen).heightIn(min = if (minimal) 48.dp else 64.dp)
            .padding(start = if (minimal) Gutter else 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (minimal) {
            NameAndDetail(title, detail, Modifier.weight(1f))
        } else {
            picture()
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        action()
    }
}

@Composable
private fun ExerciseLine(exercise: ExerciseEntity, onOpen: () -> Unit) {
    val from = exercise.source?.let { ", $it" }.orEmpty()
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open", role = Role.Button, onClick = onOpen).heightIn(min = 48.dp)
            .padding(start = if (LocalLook.current.isMinimal) Gutter + 12.dp else 70.dp, end = Gutter, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NameAndDetail(exercise.kind.label, "${exercise.minutes} min$from", Modifier.weight(1f))
        Text(LocalEnergyUnit.current.number(exercise.kcal), Modifier.padding(start = 12.dp), style = Figures.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Add(@DrawableRes icon: Int, description: String, onClick: () -> Unit) =
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) { IconAction(icon, description, onClick) }

@Composable
private fun PlateIcon(@DrawableRes icon: Int) = Plate {
    AppIcon(icon, null, Modifier.size(23.dp), tint = if (LocalLook.current.isDark) LocalLook.current.panel else MaterialTheme.colorScheme.primary)
}

/** A glass that fills up as the day's water is drunk. */
@Composable
fun WaterGlass(share: Float, modifier: Modifier = Modifier) {
    val level by animateFloatAsState(share.coerceIn(0f, 1f), spring(dampingRatio = 0.6f, stiffness = 180f), label = "water")
    Plate(modifier) {
        Canvas(Modifier.size(32.dp)) {
            val unit = size.width / 64
            val glass = Path().apply {
                moveTo(17 * unit, 12 * unit)
                lineTo(47 * unit, 12 * unit)
                lineTo(43.5f * unit, 50 * unit)
                quadraticTo(43 * unit, 54 * unit, 39 * unit, 54 * unit)
                lineTo(25 * unit, 54 * unit)
                quadraticTo(21 * unit, 54 * unit, 20.5f * unit, 50 * unit)
                close()
            }
            drawPath(glass, Color(0xFFC9DAFB))
            val top = (54 - 37 * level) * unit
            clipPath(glass) {
                if (level > 0.01f) {
                    drawRect(Color(0xFF5B9DF0), Offset(0f, top), Size(size.width, size.height - top))
                    drawRect(Color(0xFF3F7FDB), Offset(39 * unit, top), Size(size.width, size.height - top))
                }
            }
            drawLine(Color.White.copy(alpha = 0.7f), Offset(24 * unit, 22 * unit), Offset(26 * unit, 45 * unit), 2.8f * unit, StrokeCap.Round)
        }
    }
}
