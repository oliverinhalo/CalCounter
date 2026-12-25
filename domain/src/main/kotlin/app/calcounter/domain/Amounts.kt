package app.calcounter.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object Amounts {
    private val fractionSigns = mapOf('½' to 0.5, '¼' to 0.25, '¾' to 0.75, '⅓' to 1.0 / 3, '⅔' to 2.0 / 3)
    private val unfinishedOperator = Regex("[-+*/\\s]+$")
    private val terms = Regex("([-+]?)([^-+]+)")
    private val factors = Regex("([*/]?)([^*/]+)")
    private val fraction = Regex("(?:(\\d+)\\s+)?(\\d+)\\s*/\\s*(\\d+)")

    /** Reads "150", "1.5", "1,5", "1/2", "1 1/2" and "1½". */
    fun parse(text: String): Double? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        fractionSigns[trimmed.last()]?.let { part ->
            val whole = trimmed.dropLast(1).trim()
            return if (whole.isEmpty()) part else whole.toIntOrNull()?.plus(part)
        }
        fraction.matchEntire(trimmed)?.let { match ->
            val (whole, top, bottom) = match.destructured
            return ((whole.toDoubleOrNull() ?: 0.0) + top.toDouble() / bottom.toDouble()).takeIf { it > 0 && it.isFinite() }
        }
        return trimmed.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
    }

    /** Also works out "1250−380" for a pot without its pan, "3×35" and "250/3". */
    fun sum(text: String): Double? {
        val plain = inPlainSigns(text)
        parse(plain)?.let { return it }
        val parts = terms.findAll(plain).toList()
        if (parts.sumOf { it.value.length } != plain.length) return null
        var total = 0.0
        for (part in parts) {
            val (sign, term) = part.destructured
            val value = product(term) ?: return null
            total += if (sign == "-") -value else value
        }
        return total.takeIf { it > 0 && it.isFinite() }
    }

    /** The 380 and the 45 of "1250−380−45". */
    fun takenOff(text: String): List<Double> =
        if (sum(text) == null) emptyList() else terms.findAll(inPlainSigns(text)).filter { it.groupValues[1] == "-" }.mapNotNull { parse(it.groupValues[2]) }.toList()

    private fun inPlainSigns(text: String) = text.replace('−', '-').replace('×', '*').replace('÷', '/').replace(unfinishedOperator, "").trim()

    private fun product(term: String): Double? {
        parse(term)?.let { return it }
        val parts = factors.findAll(term).toList()
        if (parts.sumOf { it.value.length } != term.length) return null
        var result = 1.0
        for (part in parts) {
            val (operator, factor) = part.destructured
            val value = parse(factor)?.takeIf { operator.isEmpty() == (part.range.first == 0) } ?: return null
            result = if (operator == "/") result / value else result * value
        }
        return result
    }

    fun format(value: Double): String {
        if (!value.isFinite()) return UNKNOWN
        val rounded = (value * 100).roundToLong() / 100.0
        return if (abs(rounded - rounded.roundToLong()) < 1e-9) rounded.roundToLong().toString()
        else String.format(Locale.UK, "%.2f", rounded).trimEnd('0')
    }

    /** No finer than kitchen scales are, except for a pinch of salt. */
    fun grams(value: Double): String = when {
        !value.isFinite() -> UNKNOWN
        value >= 10 -> value.roundToLong().toString()
        value >= 2 -> format((value * 2).roundToLong() / 2.0)
        else -> format((value * 10).roundToLong() / 10.0)
    }

    fun nutrient(value: Double): String = when {
        !value.isFinite() -> UNKNOWN
        value >= 10 -> value.roundToLong().toString()
        else -> format((value * 10).roundToLong() / 10.0)
    }

    fun wholeNumber(value: Double): String = if (value.isFinite()) String.format(Locale.UK, "%,d", value.roundToLong()) else UNKNOWN

    /** Rounding such a value would end the app, and calling it 0 would be a lie. */
    private const val UNKNOWN = "?"
}
