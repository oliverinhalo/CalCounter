package app.calcounter.voice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.calcounter.R
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.ui.add.ReadMealList
import app.calcounter.ui.amountText
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.CheckMark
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
import app.calcounter.ui.lowercaseFirst
import java.time.LocalDate
import kotlin.math.abs

data class VoiceActions(
    val listen: () -> Unit = {},
    val setMeal: (MealSlotEntity) -> Unit = {},
    val add: () -> Unit = {},
    val change: () -> Unit = {},
    val undo: () -> Unit = {},
    /** Goes on in the app, with the words that were heard. */
    val type: (String) -> Unit = {},
)

/** What became of the words, on a sheet over whatever was on the screen. */
@Composable
fun ColumnScope.VoiceCard(state: VoiceState, meals: List<MealSlotEntity>, actions: VoiceActions) = when (state) {
    VoiceState.Listening, VoiceState.Working -> Box(Modifier.fillMaxWidth().heightIn(min = 160.dp), Alignment.Center) { CircularProgressIndicator() }
    is VoiceState.Added -> Added(state.logged, actions)
    is VoiceState.Checking -> Checking(state, meals, actions)
    is VoiceState.NoFood -> NoFood(state.said, actions)
}

@Composable
private fun ColumnScope.Added(logged: LoggedWords, actions: VoiceActions) {
    val day = if (logged.day == LocalDate.now()) "" else ", ${logged.day.labelInside()}"
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = Gutter, end = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        CheckMark(true)
        Title("Added to ${logged.meal.name.lowercaseFirst()}$day", Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
        TextAction("Undo", actions.undo)
    }
    LazyColumn(Modifier.weight(1f, fill = false)) {
        items(logged.entries) { entry ->
            FoodLine(entry.name, pictureOf(entry.name), entry.amountText(), tags = entry.tags(), kcal = entry.nutrients.kcal, note = entry.cookingText(), onClick = actions.change, clickLabel = "Change")
        }
    }
    val left = "${energy(abs(logged.left))} ${if (logged.left < 0) "over" else "left"} for ${logged.day.labelInside()}"
    Text(
        if (logged.entries.size > 1) "${energy(logged.kcal)} added, $left" else left,
        Modifier.padding(horizontal = Gutter, vertical = 12.dp), style = MaterialTheme.typography.bodyLarge, color = if (logged.left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = Gutter), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        SecondaryButton("Change", actions.change, Modifier.weight(1f).asTallAsPrimary())
        PrimaryButton("Add more", actions.listen, Modifier.weight(1f), icon = R.drawable.ic_mic)
    }
}

@Composable
private fun ColumnScope.Checking(state: VoiceState.Checking, meals: List<MealSlotEntity>, actions: VoiceActions) {
    val meal = state.draft.meal
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = 6.dp), Arrangement.spacedBy(2.dp)) {
        Title(if (state.said != null) "Is this right?" else "Change it, then add it")
        if (state.said != null) Heard(state.said)
    }
    MealAndDay(state, meals, actions.setMeal)
    ReadMealList(meal, state.draft.actions, Modifier.weight(1f, fill = false))
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        PrimaryButton("Add ${foods(meal.known.size)}, ${energy(meal.kcal)}", actions.add, Modifier.fillMaxWidth(), enabled = meal.known.isNotEmpty())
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

@Composable
private fun NoFood(said: String, actions: VoiceActions) = Column(Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = 6.dp), Arrangement.spacedBy(12.dp)) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Title("No food in that")
        if (said.isNotBlank()) Heard(said)
    }
    Text("Say it as you would to somebody: “a red apple”, or “250 grams of sirloin steak in a frying pan with a large plate of chips”.", style = MaterialTheme.typography.bodyLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        SecondaryButton("Type it", { actions.type(said) }, Modifier.weight(1f).asTallAsPrimary())
        PrimaryButton("Say it again", actions.listen, Modifier.weight(1f), icon = R.drawable.ic_mic)
    }
}

@Composable
private fun Title(text: String, modifier: Modifier = Modifier) = Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)

@Composable
private fun Heard(said: String) = Text("Heard “${said.trim()}”", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
