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

/** A height being typed, in centimetres or in feet and inches, whichever goes with the unit for weight. */
@Stable
class HeightTyping(val inFeet: Boolean, large: String, small: String) {
    /** Feet, or all the centimetres. */
    var large by mutableStateOf(large)

    /** Inches; not used with centimetres. */
    var small by mutableStateOf(small)

    val cm: Double? get() {
        val whole = Amounts.parse(large) ?: return null
        val rest = if (!inFeet || small.isBlank() || small.trim() == "0") 0.0 else Amounts.parse(small)?.takeIf { it < INCHES_PER_FOOT } ?: return null
        return (if (inFeet) (whole * INCHES_PER_FOOT + rest) * CM_PER_INCH else whole).takeIf { it in POSSIBLE_CM }
    }
    val isWrong: Boolean get() = cm == null && large.length >= if (inFeet) 1 else 3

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

/** Starts anew with [cm] when the unit changes. */
@Composable
fun rememberHeightTyping(inFeet: Boolean, cm: Double?): HeightTyping {
    var known by rememberSaveable { mutableStateOf(cm) }
    val typing = rememberSaveable(inFeet, saver = listSaver({ listOf(it.large, it.small) }, { HeightTyping(inFeet, it[0], it[1]) })) { HeightTyping.of(inFeet, known) }
    SideEffect { typing.cm?.let { known = it } }
    return typing
}
