package app.calcounter.ui.body

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.calcounter.domain.Amounts
import kotlin.math.roundToInt

@Stable
class HeightTyping(val inFeet: Boolean, feetOrCm: String, inches: String) {
    var feetOrCm by mutableStateOf(feetOrCm)
    var inches by mutableStateOf(inches)

    val cm: Double? get() {
        val whole = Amounts.parse(feetOrCm) ?: return null
        val inchesTyped = if (!inFeet || inches.isBlank() || inches.trim() == "0") 0.0 else Amounts.parse(inches)?.takeIf { it < INCHES_PER_FOOT } ?: return null
        return (if (inFeet) (whole * INCHES_PER_FOOT + inchesTyped) * CM_PER_INCH else whole).takeIf { it in POSSIBLE_CM }
    }
    val text: String get() = if (inFeet) "$feetOrCm ft ${inches.ifBlank { "0" }} in" else "$feetOrCm cm"
    val isWrong: Boolean get() = cm == null && feetOrCm.length >= if (inFeet) 1 else 3

    companion object {
        private const val INCHES_PER_FOOT = 12
        private const val CM_PER_INCH = 2.54
        private val POSSIBLE_CM = 120.0..230.0

        fun of(inFeet: Boolean, cm: Double?): HeightTyping {
            if (cm == null) return HeightTyping(inFeet, "", "")
            if (!inFeet) return HeightTyping(false, Amounts.format(cm.roundToInt().toDouble()), "")
            val inches = (cm / CM_PER_INCH).roundToInt()
            return HeightTyping(true, "${inches / INCHES_PER_FOOT}", "${inches % INCHES_PER_FOOT}")
        }
    }
}

@Composable
fun rememberHeightTyping(inFeet: Boolean, cm: Double?): HeightTyping {
    var known by rememberSaveable { mutableStateOf(cm) }
    val typing = rememberSaveable(inFeet, saver = listSaver({ listOf(it.feetOrCm, it.inches) }, { HeightTyping(inFeet, it[0], it[1]) })) { HeightTyping.of(inFeet, known) }
    SideEffect { typing.cm?.let { known = it } }
    return typing
}
