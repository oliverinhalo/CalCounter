package app.calcounter.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Reading and writing of quantities. */
object Amounts {
    private val fractions = mapOf('½' to 0.5, '¼' to 0.25, '¾' to 0.75, '⅓' to 1.0 / 3, '⅔' to 2.0 / 3)
    private val vulgar = Regex("(?:(\\d+)\\s+)?(\\d+)\\s*/\\s*(\\d+)")

    /** Accepts "150", "1.5", "1,5", "1/2", "1 1/2" and "1½". Returns null for anything else or for zero. */
    fun parse(text: String): Double? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        fractions[trimmed.last()]?.let { part ->
            val whole = trimmed.dropLast(1).trim()
            return if (whole.isEmpty()) part else whole.toIntOrNull()?.plus(part)
        }
        vulgar.matchEntire(trimmed)?.let { match ->
            val (whole, top, bottom) = match.destructured
            val divisor = bottom.toInt()
            return if (divisor == 0) null else (whole.toIntOrNull() ?: 0) + top.toDouble() / divisor
        }
        return trimmed.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
    }

    /** "2", "1.5", "0.25": as few digits as the value needs. */
    fun format(value: Double): String {
        val rounded = (value * 100).roundToLong() / 100.0
        return if (abs(rounded - rounded.roundToLong()) < 1e-9) rounded.roundToLong().toString()
        else String.format(Locale.UK, "%.2f", rounded).trimEnd('0')
    }

    /** Whole grams above 10 and half grams below, because kitchen scales don't resolve more. Tenths for a pinch of salt. */
    fun grams(value: Double): String = when {
        value >= 10 -> value.roundToLong().toString()
        value >= 2 -> format((value * 2).roundToLong() / 2.0)
        else -> format((value * 10).roundToLong() / 10.0)
    }

    /** One decimal below 10 g, none above, as food labels do. */
    fun nutrient(value: Double): String =
        if (value >= 10) value.roundToLong().toString() else format((value * 10).roundToLong() / 10.0)

    fun wholeNumber(value: Double): String = String.format(Locale.UK, "%,d", value.roundToLong())
}
