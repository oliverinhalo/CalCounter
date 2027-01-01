package app.calcounter.ui.body

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.calcounter.R
import app.calcounter.data.BodyDay
import app.calcounter.data.db.ExerciseEntity
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.Tracker
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.Detail
import app.calcounter.ui.components.FoodLinePadding
import app.calcounter.ui.components.FoodRowLine
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.LogButton
import app.calcounter.ui.components.NameAndDetail
import app.calcounter.ui.components.Plate
import app.calcounter.ui.components.isRoomTight
import app.calcounter.ui.components.softShadow
import app.calcounter.ui.components.usualPlateSize
import app.calcounter.ui.energy
import app.calcounter.ui.label
import app.calcounter.ui.labelInSentence
import app.calcounter.ui.theme.LocalLook
import java.time.LocalDate

private enum class Sheet { Water, Weight, Exercises, NewExercise }

@Composable
fun TrackerCard(date: LocalDate, today: LocalDate, body: BodyDay, settings: Settings, actions: BodyActions, modifier: Modifier = Modifier) {
    var sheet by remember(date) { mutableStateOf<Sheet?>(null) }
    var changing by remember(date) { mutableStateOf<ExerciseEntity?>(null) }
    val ofDay = body.latestWeight?.takeIf { it.date == date.toEpochDay() }
    val exercise = if (body.exercise.isEmpty()) "None yet" else energy(body.exerciseKcal)
    val weight = body.latestWeight?.let { settings.weightUnit.text(it.kg) } ?: "None yet"
    val water = WaterPlan(body.waterMl, settings.waterGoalMl, settings.glassMl)
    val trackers = Tracker.entries.filter { it in settings.trackers }.map { tracker ->
        when (tracker) {
            Tracker.Water -> TrackerLook(
                "Water", "${ml(body.waterMl)} ml", "${ml(body.waterMl)} of ${ml(settings.waterGoalMl)} ml",
                { WaterGlass(water.share) }, { sheet = Sheet.Water },
            ) { LogButton("Add ${settings.glassMl} ml of water") { actions.addWater(date, settings.glassMl) } }
            Tracker.Exercise -> TrackerLook(
                "Exercise", exercise, if (settings.exerciseCounts && body.exercise.isNotEmpty()) "$exercise, added to your goal" else exercise,
                { PlateIcon(body.exercise.lastOrNull()?.kind?.icon ?: R.drawable.ic_exercise) }, { sheet = if (body.exercise.isEmpty()) Sheet.NewExercise else Sheet.Exercises },
            ) { Add(R.drawable.ic_add, "Add exercise") { sheet = Sheet.NewExercise } }
            Tracker.Weight -> TrackerLook(
                "Weight", weight, if (body.latestWeight == null || ofDay != null) weight else "$weight, ${LocalDate.ofEpochDay(body.latestWeight.date).labelInSentence(today)}",
                { PlateIcon(R.drawable.ic_monitor_weight) }, { sheet = Sheet.Weight },
            ) { Add(if (ofDay != null) R.drawable.ic_edit else R.drawable.ic_add, if (ofDay != null) "Change weight" else "Log weight") { sheet = Sheet.Weight } }
        }
    }
    if (LocalLook.current.isMinimal || isRoomTight() || trackers.size == 1) Card(modifier) {
        trackers.forEachIndexed { index, tracker ->
            if (index > 0 && !LocalLook.current.isMinimal) FoodRowLine()
            TrackerRow(tracker)
        }
    } else Row(modifier.fillMaxWidth().padding(horizontal = CardMargin).height(IntrinsicSize.Max), Arrangement.spacedBy(8.dp)) {
        trackers.forEach { TrackerTile(it, Modifier.weight(1f).fillMaxHeight()) }
    }
    val close = { sheet = null; changing = null }
    fun title(name: String) = if (date == today) name else "$name, ${date.labelInSentence(today)}"
    when {
        changing != null || sheet == Sheet.NewExercise -> ExerciseSheet(date, changing, body, actions, close)
        sheet == Sheet.Exercises -> ExercisesSheet(title("Exercise"), body.exercise, settings, actions.setExerciseCounts, { changing = it }, { sheet = Sheet.NewExercise }, close)
        sheet == Sheet.Water -> WaterSheet(title("Water"), water, close, { close(); actions.addWater(date, it) }) { close(); actions.saveWater(date, it) }
        sheet == Sheet.Weight -> WeightSheet(
            title("Weight"), body.latestWeight?.kg, settings.weightUnit, actions.setWeightUnit, close,
            note = ofDay?.source?.let { "Read from $it. Saving here replaces it in CalCounter." },
            onDelete = ofDay?.takeIf { it.source == null }?.let { { close(); actions.deleteWeight(it) } },
        ) { close(); actions.saveWeight(date, it) }
    }
}

private class TrackerLook(val name: String, val value: String, val inFull: String, val picture: @Composable () -> Unit, val onOpen: () -> Unit, val action: @Composable () -> Unit)

@Composable
private fun TrackerTile(tracker: TrackerLook, modifier: Modifier) {
    val shape = MaterialTheme.shapes.large
    Column(
        modifier.softShadow(shape).clip(shape).background(MaterialTheme.colorScheme.surface).clickable(onClickLabel = "Change", role = Role.Button, onClick = tracker.onOpen)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 12.dp),
        Arrangement.spacedBy(2.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            tracker.picture()
            tracker.action()
        }
        Text(tracker.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(tracker.value, Modifier.semantics { contentDescription = tracker.inFull }, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun TrackerRow(tracker: TrackerLook) {
    val minimal = LocalLook.current.isMinimal
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Change", role = Role.Button, onClick = tracker.onOpen).heightIn(min = if (minimal) 48.dp else 64.dp)
            .padding(start = if (minimal) Gutter else FoodLinePadding, end = 4.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (minimal) {
            NameAndDetail(tracker.name, tracker.inFull, Modifier.weight(1f))
        } else {
            tracker.picture()
            Column(Modifier.weight(1f).padding(horizontal = FoodLinePadding), Arrangement.spacedBy(2.dp)) {
                Text(tracker.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                Detail(tracker.inFull)
            }
        }
        tracker.action()
    }
}

@Composable
private fun Add(@DrawableRes icon: Int, description: String, onClick: () -> Unit) =
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) { IconAction(icon, description, onClick) }

@Composable
internal fun PlateIcon(@DrawableRes icon: Int) = Plate {
    AppIcon(icon, null, Modifier.size(23.dp), tint = if (LocalLook.current.isDark) LocalLook.current.panel else MaterialTheme.colorScheme.primary)
}

@Composable
fun WaterGlass(share: Float, modifier: Modifier = Modifier, size: Dp = usualPlateSize()) {
    val level by animateFloatAsState(share.coerceIn(0f, 1f), spring(dampingRatio = 0.6f, stiffness = 180f), label = "water")
    Plate(modifier, size) {
        Canvas(Modifier.fillMaxSize(0.7f)) {
            val (width, height) = this.size
            val unit = width / 64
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
                    drawRect(Color(0xFF5B9DF0), Offset(0f, top), Size(width, height - top))
                    drawRect(Color(0xFF3F7FDB), Offset(39 * unit, top), Size(width, height - top))
                }
            }
            drawLine(Color.White.copy(alpha = 0.7f), Offset(24 * unit, 22 * unit), Offset(26 * unit, 45 * unit), 2.8f * unit, StrokeCap.Round)
        }
    }
}
