package app.calcounter.ui.diary

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.calcounter.R
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.isQuick
import app.calcounter.domain.Amounts
import app.calcounter.domain.Goals
import app.calcounter.domain.Nutrients
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.FoodPlate
import app.calcounter.ui.components.GoalBar
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.Note
import app.calcounter.ui.components.pictureOf
import app.calcounter.ui.inWords
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalLook
import app.calcounter.ui.theme.LocalMacroColours

enum class DayNutrient(val label: String, val of: (Nutrients) -> Double?, val aDay: (Goals) -> Double, val isLimit: Boolean = false, val advice: String? = null) {
    Protein("Protein", Nutrients::protein, { it.protein.toDouble() }),
    Carbs("Carbs", Nutrients::carbs, { it.carbs.toDouble() }),
    Fat("Fat", Nutrients::fat, { it.fat.toDouble() }),
    Fibre("Fibre", Nutrients::fibre, { 30.0 }, advice = "Adults are advised to have at least 30 g a day."),
    Sugars("Sugars", Nutrients::sugar, { 90.0 }, isLimit = true, advice = "Packs go by 90 g a day, with the sugar in fruit and milk included."),
    Saturates("Saturates", Nutrients::saturates, { 20.0 }, isLimit = true, advice = "Packs go by 20 g a day."),
    Salt("Salt", Nutrients::salt, { 6.0 }, isLimit = true, advice = "Adults are advised to have no more than 6 g a day."),
}

/** Where a day's grams of one nutrient came from. Foods that don't say how much they have are named, so that nobody takes the sum for all of it. */
class NutrientSources(entries: List<DiaryEntryEntity>, which: DayNutrient) {
    private val statedByFood: Map<String, List<Double?>> = entries.groupBy({ it.name }) { entry ->
        which.of(entry.nutrients.toDomain()).takeUnless { entry.isQuick && it == 0.0 }
    }
    val foods: List<Pair<String, Double>> = statedByFood.mapValues { (_, grams) -> grams.sumOf { it ?: 0.0 } }.toList().filter { it.second >= LEAST_GRAMS }.sortedByDescending { it.second }
    val notStated: List<String> = statedByFood.filterValues { null in it }.keys.toList()
    val grams: Double? = statedByFood.values.flatten().let { all -> if (all.isNotEmpty() && all.all { it == null }) null else all.sumOf { it ?: 0.0 } }

    private companion object {
        const val LEAST_GRAMS = 0.05
    }
}

/** @param opened the nutrient whose foods show from the start. */
@Composable
fun DayNutrients(title: String, entries: List<DiaryEntryEntity>, goals: Goals, opened: DayNutrient?) = Column(Modifier.fillMaxWidth()) {
    var open by rememberSaveable { mutableStateOf(opened) }
    Text(title, Modifier.padding(horizontal = Gutter, vertical = 6.dp), style = MaterialTheme.typography.titleLarge)
    DayNutrient.entries.forEach { which ->
        NutrientRow(which, remember(entries) { NutrientSources(entries, which) }, which.aDay(goals), which == open) { open = which.takeIf { it != open } }
    }
}

@Composable
private fun NutrientRow(which: DayNutrient, sources: NutrientSources, aDay: Double, isOpen: Boolean, onToggle: () -> Unit) {
    val colours = MaterialTheme.colorScheme
    val macros = LocalMacroColours.current
    val turn by animateFloatAsState(if (isOpen) 180f else 0f, label = "chevron")
    val isOver = which.isLimit && (sources.grams ?: 0.0) > aDay
    Column(Modifier.animateContentSize(spring(stiffness = 500f))) {
        Column(
            Modifier.fillMaxWidth().clickable(onClickLabel = if (isOpen) "Show less" else "Show the foods", role = Role.Button, onClick = onToggle).padding(horizontal = Gutter, vertical = 8.dp),
            Arrangement.spacedBy(5.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(which.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                if (sources.grams == null) Text("not stated", style = MaterialTheme.typography.bodyMedium, color = colours.onSurfaceVariant)
                else {
                    Text(Amounts.nutrient(sources.grams), Modifier.alignByBaseline(), style = Figures.Small, color = if (isOver) colours.error else colours.onSurface)
                    Text(" of ${Amounts.wholeNumber(aDay)} g", Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyMedium, color = colours.onSurfaceVariant)
                }
                AppIcon(R.drawable.ic_expand_more, null, Modifier.padding(start = 6.dp).size(20.dp).rotate(turn), tint = colours.onSurfaceVariant)
            }
            GoalBar(
                (sources.grams ?: 0.0) / aDay.coerceAtLeast(1.0),
                when (which) {
                    DayNutrient.Protein -> macros.protein
                    DayNutrient.Carbs -> macros.carbs
                    DayNutrient.Fat -> macros.fat
                    else -> if (isOver) colours.error else colours.primary
                },
                colours.surfaceContainerHighest,
            )
        }
        if (isOpen) Foods(which, sources)
    }
}

@Composable
private fun Foods(which: DayNutrient, sources: NutrientSources) = Column(Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(bottom = 12.dp), Arrangement.spacedBy(6.dp)) {
    val (shown, others) = sources.foods.let { if (it.size <= FOODS_SHOWN + 1) it to emptyList() else it.take(FOODS_SHOWN) to it.drop(FOODS_SHOWN) }
    shown.forEach { (name, grams) -> SourceRow(name, grams) { FoodPlate(pictureOf(name), size = 32.dp) } }
    if (others.isNotEmpty()) SourceRow("${others.size} other foods", others.sumOf { it.second }) {}
    val notStated = sources.notStated.let { if (it.size <= 3) it else it.take(2) + "${it.size - 2} other foods" }
    when {
        notStated.isNotEmpty() -> Note("Not stated for ${notStated.inWords()}, so it's likely to be more.")
        shown.isEmpty() -> Note("None so far.")
    }
    which.advice?.let { Note(it) }
}

private const val FOODS_SHOWN = 5

@Composable
private fun SourceRow(name: String, grams: Double, plate: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    if (!LocalLook.current.isMinimal) Box(Modifier.width(32.dp)) { plate() }
    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    Text("${Amounts.nutrient(grams)} g", style = Figures.Tiny)
}
