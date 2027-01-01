package app.calcounter.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.calcounter.data.settings.ExtraNutrient
import app.calcounter.domain.Amounts
import app.calcounter.domain.Goals
import app.calcounter.domain.Nutrients
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalLook
import app.calcounter.ui.theme.LocalMacroColours

@Composable
fun MacroGoals(total: Nutrients, goals: Goals, modifier: Modifier = Modifier) {
    if (LocalLook.current.isMinimal) MacroText(total, goals, modifier) else MacroColumns(total, goals, modifier, onPanel = false) { Modifier }
}

/** @param macro makes the column of each macro, from protein to fat, do something. */
@Composable
fun MacroColumns(total: Nutrients, goals: Goals, modifier: Modifier = Modifier, onPanel: Boolean, macro: (Int) -> Modifier) {
    val look = LocalLook.current
    val macros = if (onPanel) look.panelMacros else LocalMacroColours.current
    val track = if (onPanel) look.panelTrack else MaterialTheme.colorScheme.surfaceContainerHighest
    val muted = if (onPanel) look.onPanelMuted else MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        MacroGoal("Protein", total.protein, goals.protein, macros.protein, track, muted, Modifier.weight(1f).then(macro(0)))
        MacroGoal("Carbs", total.carbs, goals.carbs, macros.carbs, track, muted, Modifier.weight(1f).then(macro(1)))
        MacroGoal("Fat", total.fat, goals.fat, macros.fat, track, muted, Modifier.weight(1f).then(macro(2)))
    }
}

@Composable
private fun MacroGoal(label: String, grams: Double, goal: Int, colour: Color, track: Color, muted: Color, modifier: Modifier) {
    Column(
        modifier.clearAndSetSemantics { contentDescription = "$label ${Amounts.nutrient(grams)} of $goal grams" },
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = muted)
        if (isRoomTight()) {
            Text(Amounts.wholeNumber(grams), style = Figures.Small)
            Text("of $goal g", style = MaterialTheme.typography.bodySmall, color = muted)
        } else Row(verticalAlignment = Alignment.Bottom) {
            Text(Amounts.wholeNumber(grams), Modifier.alignByBaseline(), style = Figures.Small)
            Text(" / $goal g", Modifier.alignByBaseline(), style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1)
        }
        GoalBar(grams / goal.coerceAtLeast(1), colour, track)
    }
}

@Composable
fun GoalBar(share: Double, colour: Color, track: Color) {
    val filled by animateFloatAsState(share.toFloat().coerceIn(0f, 1f), spring(stiffness = 220f), label = "share")
    Box(
        Modifier.fillMaxWidth().height(7.dp).drawBehind {
            val corner = CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = corner)
            if (filled > 0f) drawRoundRect(colour, size = Size(maxOf(size.width * filled, size.height), size.height), cornerRadius = corner)
        },
    )
}

@Composable
fun MacroText(total: Nutrients, goals: Goals, modifier: Modifier) {
    val said = "Protein ${Amounts.wholeNumber(total.protein)} of ${goals.protein} grams, carbs ${Amounts.wholeNumber(total.carbs)} of ${goals.carbs}, fat ${Amounts.wholeNumber(total.fat)} of ${goals.fat}"
    FlowRow(modifier.clearAndSetSemantics { contentDescription = said }, Arrangement.spacedBy(12.dp)) {
        listOf(
            "Protein ${Amounts.wholeNumber(total.protein)}/${goals.protein}", "Carbs ${Amounts.wholeNumber(total.carbs)}/${goals.carbs}",
            "Fat ${Amounts.wholeNumber(total.fat)}/${goals.fat} g",
        ).forEach { Detail(it) }
    }
}

@Composable
fun MacroLine(n: Nutrients, modifier: Modifier = Modifier) {
    val macros = LocalMacroColours.current
    val leastGap = Modifier.padding(end = 12.dp)
    FlowRow(modifier.fillMaxWidth(), AcrossIfAllFit, Arrangement.spacedBy(4.dp)) {
        MacroValue("Protein", n.protein, macros.protein, leastGap)
        MacroValue("Carbs", n.carbs, macros.carbs, leastGap)
        MacroValue("Fat", n.fat, macros.fat)
    }
}

/** With large text, two macros at opposite edges above a third look lost. Then they all begin on the left. */
private object AcrossIfAllFit : Arrangement.Horizontal {
    private const val MACROS = 3

    override fun Density.arrange(totalSize: Int, sizes: IntArray, layoutDirection: LayoutDirection, outPositions: IntArray) {
        val arrangement = if (sizes.size == MACROS) Arrangement.SpaceBetween else Arrangement.Start
        with(arrangement) { arrange(totalSize, sizes, layoutDirection, outPositions) }
    }
}

@Composable
private fun MacroValue(label: String, grams: Double, colour: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Dot(colour)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("${Amounts.nutrient(grams)} g", style = Figures.Tiny)
    }
}

fun Nutrients.extra(which: ExtraNutrient): Double? = when (which) {
    ExtraNutrient.Fibre -> fibre
    ExtraNutrient.Sugar -> sugar
    ExtraNutrient.Saturates -> saturates
    ExtraNutrient.Salt -> salt
}

/** Values that the source doesn't give say so, instead of showing zero. */
@Composable
fun ExtraNutrients(n: Nutrients, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        ExtraNutrient.entries.forEachIndexed { index, which ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp).semantics(mergeDescendants = true) {}) {
                Text(which.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                val value = n.extra(which)
                Text(
                    if (value == null) "not stated" else "${Amounts.nutrient(value)} g",
                    style = if (value == null) MaterialTheme.typography.bodyMedium else Figures.Tiny,
                    color = if (value == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
