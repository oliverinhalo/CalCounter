package app.calcounter.domain

import kotlin.math.abs
import kotlinx.serialization.Serializable

/**
 * What food is weighed in, known from a sum such as "1250−380".
 * @property isSure whether to offer it. What was taken off once may also be what was left over, or a jar after some was taken out of it.
 */
@Serializable
data class Tare(val grams: Double, val isSure: Boolean) {
    companion object {
        private const val LIGHTEST = 5.0
        private const val LIGHTEST_SURE = 100.0
        private const val DIFFERENCE_BETWEEN_TWO_WEIGHINGS = 2.0
        private const val KEPT = 12
        private const val OFFERED = 3

        /** @param tares the one used last comes first. */
        fun learn(tares: List<Tare>, typed: String): List<Tare> {
            val food = Amounts.sum(typed) ?: return tares
            return Amounts.takenOff(typed).filter { it >= LIGHTEST }.fold(tares) { known, grams ->
                val (same, others) = known.partition { abs(it.grams - grams) <= DIFFERENCE_BETWEEN_TWO_WEIGHINGS }
                (listOf(Tare(grams, isSure = same.isNotEmpty() || grams >= LIGHTEST_SURE && food >= grams / 3)) + others).take(KEPT)
            }
        }

        /** The ones that a typed weight can have been weighed in, also when its "−" is already there. */
        fun fitting(tares: List<Tare>, typed: String): List<Tare> {
            val weight = Amounts.parse(typed.trimEnd('−', '-')) ?: return emptyList()
            return tares.filter { it.isSure && it.grams < weight }.take(OFFERED)
        }
    }
}
