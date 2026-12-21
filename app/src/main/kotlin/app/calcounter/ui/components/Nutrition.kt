package app.calcounter.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.calcounter.data.settings.ExtraNutrient
import app.calcounter.domain.Amounts
import app.calcounter.domain.Goals
import app.calcounter.domain.Nutrients
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.theme.LocalMacroColours

/** Protein, carbs and fat against their goals. */
@Composable
fun MacroGoals(total: Nutrients, goals: Goals, modifier: Modifier = Modifier) {
    val macros = LocalMacroColours.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        MacroGoal("Protein", total.protein, goals.protein, macros.protein, Modifier.weight(1f))
        MacroGoal("Carbs", total.carbs, goals.carbs, macros.carbs, Modifier.weight(1f))
        MacroGoal("Fat", total.fat, goals.fat, macros.fat, Modifier.weight(1f))
    }
}

@Composable
private fun MacroGoal(label: String, grams: Double, goal: Int, colour: Color, modifier: Modifier) {
    val share by animateFloatAsState((grams / goal.coerceAtLeast(1)).toFloat().coerceIn(0f, 1f), label = label)
    Column(
        modifier.clearAndSetSemantics { contentDescription = "$label ${Amounts.nutrient(grams)} of $goal grams" },
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(Amounts.wholeNumber(grams), Modifier.alignByBaseline(), style = Figures.Small)
            Text(" / $goal g", Modifier.alignByBaseline(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Box(Modifier.fillMaxWidth(share).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(colour))
        }
    }
}

/** Protein, carbs and fat of one portion. */
@Composable
fun MacroLine(n: Nutrients, modifier: Modifier = Modifier) {
    val macros = LocalMacroColours.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        MacroValue("Protein", n.protein, macros.protein)
        MacroValue("Carbs", n.carbs, macros.carbs)
        MacroValue("Fat", n.fat, macros.fat)
    }
}

@Composable
private fun MacroValue(label: String, grams: Double, colour: Color) {
    Row(
        Modifier.semantics(mergeDescendants = true) {},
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

/** The nutrients labels list under the macros. Values the source doesn't give say so instead of showing zero. */
@Composable
fun ExtraNutrients(n: Nutrients, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        ExtraNutrient.entries.forEachIndexed { index, which ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
