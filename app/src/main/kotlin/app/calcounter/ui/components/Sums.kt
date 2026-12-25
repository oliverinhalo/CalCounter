package app.calcounter.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.calcounter.domain.Amounts
import app.calcounter.domain.Tare

private val signs = listOf("−" to "Minus", "+" to "Plus", "×" to "Times", "÷" to "Divided by")
private const val SIGNS = "-−+*×÷"

internal const val LONGEST_SUM = "12500−380−450".length

internal fun isPartOfSum(c: Char) = isPartOfNumber(c) || c in SIGNS

fun resultOfSumOrNull(typed: String, unit: String?): String? =
    if (Amounts.parse(typed) != null) null else Amounts.sum(typed)?.let { listOfNotNull("=", Amounts.format(it), unit).joinToString(" ") }

/** The pans that food was weighed in before, and what to do with the next one. */
class Tares(val known: List<Tare>, val learnFrom: (String) -> Unit)

val LocalTares = compositionLocalOf { Tares(emptyList()) {} }

/** Shown while a sum is typed. */
@Composable
fun SumKeys(typed: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, isWeight: Boolean = true) = Column(modifier) {
    val tares = LocalTares.current
    val last by rememberUpdatedState(typed)
    if (isWeight) DisposableEffect(Unit) {
        val first = typed
        onDispose { if (last != first) tares.learnFrom(last) }
    }
    Signs(typed, onChange)
    val fitting = if (isWeight) Tare.fitting(tares.known, typed) else emptyList()
    val lastFitting = remember { mutableStateOf(fitting) }
    if (fitting.isNotEmpty()) lastFitting.value = fitting
    AnimatedVisibility(fitting.isNotEmpty()) { TakeOffPan(lastFitting.value) { pan -> onChange(typed.trimEnd { it in SIGNS } + "−" + Amounts.format(pan.grams)) } }
}

@Composable
private fun TakeOffPan(known: List<Tare>, onTake: (Tare) -> Unit) = FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Text("Less your pan", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    known.forEach { pan -> ChoiceChip("${Amounts.grams(pan.grams)} g", false, { onTake(pan) }) }
}

/** Number keyboards leave most of these out. */
@Composable
private fun Signs(typed: String, onChange: (String) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    val ready = typed.isNotBlank()
    signs.forEach { (sign, name) ->
        Box(
            Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(enabled = ready, role = Role.Button) { onChange(typed.trimEnd { it in SIGNS || it in "/ " } + sign) }
                .semantics { contentDescription = name }.alpha(if (ready) 1f else 0.4f),
            Alignment.Center,
        ) { Text(sign, style = MaterialTheme.typography.titleLarge) }
    }
}

@Composable
fun SumField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, suffix: String? = null, imeAction: ImeAction = ImeAction.Done) {
    var typing by remember { mutableStateOf(false) }
    Column(modifier) {
        AppField(
            value, onChange, label, Modifier.onFocusChanged { typing = it.hasFocus }, suffix, resultOfSumOrNull(value, suffix),
            typing = rememberTyping(value, onChange, LONGEST_SUM, ::isPartOfSum), keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = imeAction),
        )
        AnimatedVisibility(typing) { SumKeys(value, onChange, Modifier.fillMaxWidth().padding(top = 8.dp)) }
    }
}
