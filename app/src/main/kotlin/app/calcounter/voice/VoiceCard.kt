package app.calcounter.voice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calcounter.R
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.settings.Settings
import app.calcounter.ui.add.ReadMealList
import app.calcounter.ui.amountText
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.CheckMark
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.FoodLine
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.Menu
import app.calcounter.ui.components.MenuItem
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.components.asTallAsPrimary
import app.calcounter.ui.components.pictureOf
import app.calcounter.ui.components.tags
import app.calcounter.ui.cookingText
import app.calcounter.ui.energy
import app.calcounter.ui.foods
import app.calcounter.ui.labelInside
import app.calcounter.ui.theme.Figures
import java.time.LocalDate

data class VoiceActions(
    val listen: () -> Unit = {},
    val setMeal: (MealSlotEntity) -> Unit = {},
    /** Gets the minutes when exercise still lacked them. */
    val add: (Int?) -> Unit = {},
    val change: () -> Unit = {},
    val undo: () -> Unit = {},
    val redo: () -> Unit = {},
    /** Shows the diary. */
    val open: () -> Unit = {},
    /** Goes on in the app, with the words that were heard. */
    val type: (String) -> Unit = {},
)

/** What became of the words, on a sheet over whatever was on the screen. */
@Composable
fun ColumnScope.VoiceCard(state: VoiceState, meals: List<MealSlotEntity>, settings: Settings, actions: VoiceActions) = when (state) {
    VoiceState.Listening, VoiceState.Working, VoiceState.Over -> Box(Modifier.fillMaxWidth().heightIn(min = 160.dp), Alignment.Center) { CircularProgressIndicator() }
    is VoiceState.Added -> Added(state.logged, settings, actions)
    is VoiceState.Checking -> Checking(state, meals, settings, actions)
    is VoiceState.Asking -> Asking(state, settings, actions)
    is VoiceState.SoFar -> SoFar(state.day, settings, actions)
    is VoiceState.TookBack -> Message(
        state.logged.takenBack(settings), if (state.logged == null) "This only takes back what was just added by voice. You can remove anything else in the diary." else null, null,
        { SecondaryButton("Open diary", actions.open, it.asTallAsPrimary()) }, { if (state.logged != null) PrimaryButton("Put it back", actions.redo, it) else AddMore(actions, it) },
    )
    is VoiceState.NoRepeat -> Message(state.nothing.title(), state.nothing.reason(), null, { SecondaryButton("Open diary", actions.open, it.asTallAsPrimary()) }, { SayItAgain(actions, it) })
    is VoiceState.NoFood -> Message(
        "No food in that", "Say it as you would to somebody: “a red apple”, “a pint of water”, or “how much have I got left?”", state.said,
        { SecondaryButton("Type it", { actions.type(state.said) }, it.asTallAsPrimary()) }, { SayItAgain(actions, it) },
    )
}

@Composable
private fun ColumnScope.Added(logged: Logged, settings: Settings, actions: VoiceActions) {
    // A meal that was repeated has no words to change.
    val change = actions.change.takeIf { logged is LoggedWords && logged.items.isNotEmpty() }
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = Gutter, end = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        CheckMark(true)
        Title(logged.title(settings), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
        TextAction("Undo", actions.undo)
    }
    if (logged is LoggedWords) {
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(logged.entries) { entry ->
                FoodLine(entry.name, pictureOf(entry.name), entry.amountText(), tags = entry.tags(), kcal = entry.nutrients.kcal, note = entry.cookingText(), onClick = change ?: actions.open, clickLabel = if (change != null) "Change" else "Open diary")
            }
        }
    }
    val result = logged.result(settings)
    val isOver = logged.left < 0 && (logged is LoggedWords || settings.exerciseCounts && (logged as? LoggedChange)?.change is Change.Workout)
    if (result.isNotEmpty()) Text(result, Modifier.padding(horizontal = Gutter, vertical = 12.dp), style = MaterialTheme.typography.bodyLarge, color = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    Buttons({ if (change != null) SecondaryButton("Change", change, it.asTallAsPrimary()) else SecondaryButton("Open diary", actions.open, it.asTallAsPrimary()) }, { AddMore(actions, it) })
}

/** Where the day stands, and which meals made it so. */
@Composable
private fun SoFar(day: DaySoFar, settings: Settings, actions: VoiceActions) = Column(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(16.dp)) {
    Column(Modifier.padding(horizontal = Gutter), Arrangement.spacedBy(2.dp)) {
        Title(day.title(settings), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, if (day.left < 0) MaterialTheme.colorScheme.error else Color.Unspecified)
        Text(day.result(settings), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (day.meals.isNotEmpty()) {
        Column(Modifier.padding(horizontal = Gutter), Arrangement.spacedBy(8.dp)) {
            day.meals.forEach { (meal, kcal) ->
                Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp)) {
                    Text(meal, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(energy(kcal), style = Figures.Small)
                }
            }
        }
    }
    Buttons({ SecondaryButton("Open diary", actions.open, it.asTallAsPrimary()) }, { AddMore(actions, it, "Add food") })
}

/** A change that isn't certain, or exercise that lacks its minutes. */
@Composable
private fun Asking(state: VoiceState.Asking, settings: Settings, actions: VoiceActions) = Column(Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = 6.dp), Arrangement.spacedBy(14.dp)) {
    val change = state.change
    val needsMinutes = change is Change.Workout && change.minutes == null
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Title(if (needsMinutes) "How long was it?" else "Is this right?")
        Heard(state.said)
    }
    val what = change.what(settings).replaceFirstChar { it.uppercase() } + change.day.unlessToday()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(what, style = MaterialTheme.typography.titleMedium)
        change.context(settings)?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (needsMinutes) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            usualMinutes.forEach { minutes -> ChoiceChip("$minutes min", false, { actions.add(minutes) }) }
        }
    } else {
        PrimaryButton(change.action(settings), { actions.add(null) }, Modifier.fillMaxWidth())
    }
    TextAction("Say it again", actions.listen, Modifier.align(Alignment.CenterHorizontally))
}

private val usualMinutes = listOf(10, 15, 20, 30, 45, 60, 90)

@Composable
private fun ColumnScope.Checking(state: VoiceState.Checking, meals: List<MealSlotEntity>, settings: Settings, actions: VoiceActions) {
    val meal = state.draft.meal
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = 6.dp), Arrangement.spacedBy(2.dp)) {
        Title(if (state.isQuestion) meal.total(settings) else if (state.said != null) "Is this right?" else "Change it, then add it")
        if (state.said != null) Heard(state.said)
    }
    MealAndDay(state, meals, actions.setMeal)
    ReadMealList(meal, state.draft.actions, Modifier.weight(1f, fill = false))
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        PrimaryButton("Add ${foods(meal.known.size)}, ${energy(meal.kcal)}", { actions.add(null) }, Modifier.fillMaxWidth(), enabled = meal.known.isNotEmpty())
        TextAction("Say it again", actions.listen)
    }
}

@Composable
private fun MealAndDay(state: VoiceState.Checking, meals: List<MealSlotEntity>, onMeal: (MealSlotEntity) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.padding(horizontal = Gutter - 8.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Change meal", role = Role.Button) { menu = true }.heightIn(min = 48.dp).padding(horizontal = 8.dp),
            Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
        ) {
            val day = if (state.day == LocalDate.now()) "" else ", ${state.day.labelInside()}"
            Text("${state.meal.name}$day", style = MaterialTheme.typography.titleMedium)
            AppIcon(R.drawable.ic_expand_more, null)
        }
        Menu(menu, { menu = false }) { meals.forEach { meal -> MenuItem(meal.name, { menu = false; onMeal(meal) }) } }
    }
}

/** Something to read, and two ways to go on. */
@Composable
private fun Message(title: String, text: String?, said: String?, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(12.dp)) {
    Column(Modifier.padding(horizontal = Gutter), Arrangement.spacedBy(2.dp)) {
        Title(title, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (!said.isNullOrBlank()) Heard(said)
    }
    if (text != null) Text(text, Modifier.padding(horizontal = Gutter), style = MaterialTheme.typography.bodyLarge)
    Buttons(first, second)
}

@Composable
private fun Buttons(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = Gutter), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        first(Modifier.weight(1f))
        second(Modifier.weight(1f))
    }

@Composable
private fun AddMore(actions: VoiceActions, modifier: Modifier, text: String = "Add more") = PrimaryButton(text, actions.listen, modifier, icon = R.drawable.ic_mic)

@Composable
private fun SayItAgain(actions: VoiceActions, modifier: Modifier) = PrimaryButton("Say it again", actions.listen, modifier, icon = R.drawable.ic_mic)

@Composable
private fun Title(text: String, modifier: Modifier = Modifier, colour: Color = Color.Unspecified) = Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = colour)

@Composable
private fun Heard(said: String) = Text("Heard “${said.trim()}”", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
