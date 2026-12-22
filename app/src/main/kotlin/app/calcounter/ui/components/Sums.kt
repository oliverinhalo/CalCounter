package app.calcounter.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

private val signs = listOf("−" to "Minus", "+" to "Plus", "×" to "Times", "÷" to "Divided by")
private const val SIGNS = "-−+*×÷"

/** Long enough for "1250−380−45". */
internal const val LONGEST_SUM = 13

internal fun isPartOfSum(c: Char) = isPartOfNumber(c) || c in SIGNS

/** What a sum comes to, such as "= 36 g" for "512−476". Null for a plain number, and for anything that makes no sense yet. */
fun sumText(typed: String, unit: String?): String? =
    if (Amounts.parse(typed) != null) null else Amounts.sum(typed)?.let { listOfNotNull("=", Amounts.format(it), unit).joinToString(" ") }

/** The signs for a sum, because number keyboards leave most of them out. */
@Composable
fun SumKeys(typed: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(8.dp)) {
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

/** A weight or count that may be typed as a sum: a full jar less the empty one, a pot less its pan, or ten biscuits divided by ten. */
@Composable
fun SumField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, suffix: String? = null, imeAction: ImeAction = ImeAction.Done) {
    var typing by remember { mutableStateOf(false) }
    Column(modifier) {
        AppField(
            value, onChange, label, Modifier.onFocusChanged { typing = it.hasFocus }, suffix, sumText(value, suffix),
            typing = rememberTyping(value, onChange, LONGEST_SUM, ::isPartOfSum), keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = imeAction),
        )
        AnimatedVisibility(typing) { SumKeys(value, onChange, Modifier.fillMaxWidth().padding(top = 8.dp)) }
    }
}
