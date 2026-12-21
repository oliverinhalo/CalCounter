package app.calcounter.domain

/** A piece of recognised text with its position. Units don't matter as long as they are consistent. */
data class TextBox(val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val centerY: Float get() = (top + bottom) / 2
    val centerX: Float get() = (left + right) / 2
    val height: Float get() = bottom - top
}

data class LabelReading(
    val kcal: Double? = null,
    val protein: Double? = null,
    val carbs: Double? = null,
    val fat: Double? = null,
    val sugar: Double? = null,
    val saturates: Double? = null,
    val fibre: Double? = null,
    val salt: Double? = null,
    val servingGrams: Double? = null,
    val isLiquid: Boolean = false,
) {
    /** Values per 100 g, once all four required values have been read. */
    val per100: Nutrients?
        get() = Nutrients(
            kcal = kcal ?: return null,
            protein = protein ?: return null,
            carbs = carbs ?: return null,
            fat = fat ?: return null,
            sugar = sugar, saturates = saturates, fibre = fibre, salt = salt,
        )

    /** True when every required value was read and the macronutrients add up to the stated energy. */
    val isTrustworthy: Boolean get() = per100?.isConsistent() == true

    val valuesFound: Int
        get() = listOfNotNull(kcal, protein, carbs, fat, sugar, saturates, fibre, salt).size
}

/**
 * Reads UK/EU nutrition tables, from camera text or from a web page.
 *
 * Text recognition often mistakes the unit "g" for the digit 9 ("12.5g" becomes "12.59"). The parser keeps both
 * readings of a suspicious number and picks the combination that agrees with the stated energy.
 */
object LabelParser {
    private enum class Key(val pattern: Regex) {
        // Order matters: "of which saturates" must be tested before "fat", "of which sugars" before "carbohydrate".
        Saturates(Regex("satur", RegexOption.IGNORE_CASE)),
        Unsaturated(Regex("mono-?un|poly-?un|polyols|starch|trans fat", RegexOption.IGNORE_CASE)),
        Sugar(Regex("sugar", RegexOption.IGNORE_CASE)),
        Energy(Regex("energy|\\bkcal\\b|\\bkj\\b|calories", RegexOption.IGNORE_CASE)),
        Fat(Regex("\\bfat\\b|\\bfats\\b|\\bfat[\\d<]", RegexOption.IGNORE_CASE)),
        Carbs(Regex("carbohydrate|\\bcarbs?\\b", RegexOption.IGNORE_CASE)),
        Fibre(Regex("fibre|fiber", RegexOption.IGNORE_CASE)),
        Protein(Regex("protein", RegexOption.IGNORE_CASE)),
        Salt(Regex("\\bsalt\\b", RegexOption.IGNORE_CASE)),
        Sodium(Regex("sodium", RegexOption.IGNORE_CASE)),
    }

    private class Cell(val text: String, val x: Float)

    private val per100 = Regex("\\b(per)?\\s*1[0o]{2}\\s*(g|ml|9)\\b", RegexOption.IGNORE_CASE)
    private val per100ml = Regex("\\b1[0o]{2}\\s*ml\\b", RegexOption.IGNORE_CASE)
    private val servingWeight = Regex(
        "(?:serving|portion|per|slice|biscuit|bar|pot)[^\\d]{0,24}(\\d{1,3}(?:[.,]\\d)?)\\s*(g|ml)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val kcalValue = Regex("(\\d[\\d.,]*)\\s*k\\s?cal", RegexOption.IGNORE_CASE)
    private val kcalAfter = Regex("k\\s?cal[^\\d]{0,4}(\\d[\\d.,]*)", RegexOption.IGNORE_CASE)
    private val kjValue = Regex("(\\d[\\d.,]*)\\s*k\\s?j", RegexOption.IGNORE_CASE)
    private val amount = Regex("(<\\s*)?(\\d+(?:[.,]\\d+)?)\\s*(mg|g|%)?", RegexOption.IGNORE_CASE)
    private val traceWord = Regex("\\b(nil|trace|traces|none)\\b", RegexOption.IGNORE_CASE)

    /** Parses camera text by first rebuilding table rows from the positions. */
    fun parseBoxes(boxes: List<TextBox>): LabelReading {
        val rows = mutableListOf<MutableList<TextBox>>()
        for (box in boxes.sortedBy { it.centerY }) {
            val row = rows.lastOrNull()?.takeIf { existing ->
                val center = existing.map { it.centerY }.average()
                val height = existing.map { it.height }.average()
                kotlin.math.abs(box.centerY - center) < height * 0.55
            }
            if (row != null) row += box else rows += mutableListOf(box)
        }
        return parse(rows.map { row -> row.sortedBy { it.left }.map { Cell(it.text, it.centerX) } })
    }

    /** Parses plain text such as a web page, where tabs or runs of spaces separate the columns. */
    fun parseText(text: String): LabelReading {
        val rows = text.lines().filter { it.isNotBlank() }.map { line ->
            line.trim().split(Regex("\t|\\s{2,}|\\|")).filter { it.isNotBlank() }
                .mapIndexed { index, cell -> Cell(cell.trim(), index.toFloat()) }
        }
        return parse(joinSplitRows(rows))
    }

    /** Some pages put each cell on its own line; glue a bare label to the value lines that follow it. */
    private fun joinSplitRows(rows: List<List<Cell>>): List<List<Cell>> {
        val result = mutableListOf<List<Cell>>()
        for (row in rows) {
            val previous = result.lastOrNull()
            val isValueOnly = row.all { cell -> cell.text.first().let { it.isDigit() || it == '<' } } && keyOf(row) != Key.Energy ||
                row.size == 1 && Regex("^[\\d.,]+\\s*k(j|cal)\\b.*", RegexOption.IGNORE_CASE).matches(row[0].text)
            if (isValueOnly && previous != null && keyOf(previous) != null) {
                val start = previous.last().x
                result[result.lastIndex] = previous + row.mapIndexed { i, cell -> Cell(cell.text, start + 1 + i) }
            } else {
                result += row
            }
        }
        return result
    }

    private fun keyOf(row: List<Cell>): Key? {
        val text = row.joinToString(" ") { it.text }
        return Key.entries.firstOrNull { it.pattern.containsMatchIn(text) }
    }

    private fun parse(rows: List<List<Cell>>): LabelReading {
        val headerX = rows.firstNotNullOfOrNull { row -> row.firstOrNull { per100.containsMatchIn(it.text) }?.x }
        val allText = rows.joinToString("\n") { row -> row.joinToString(" ") { it.text } }

        var kcal: Double? = null
        var kj: Double? = null
        val candidates = mutableMapOf<Key, List<Double>>()
        for (row in rows) {
            when (val key = keyOf(row)) {
                null, Key.Unsaturated -> Unit
                Key.Energy -> {
                    val text = row.joinToString(" ") { it.text }
                    kcal = kcal ?: pickEnergy(row, headerX, kcalValue, text) ?: kcalAfter.find(text)?.let { number(it.groupValues[1]) }
                    kj = kj ?: pickEnergy(row, headerX, kjValue, text)
                }
                else -> if (key !in candidates) readings(row, key, headerX)?.let { candidates[key] = it }
            }
        }
        // A front-of-pack traffic light can add a stray kcal; kJ settles which reading is right.
        val energy = when {
            kcal == null -> kj?.div(Nutrients.KJ_PER_KCAL)
            kcal > 950 && kj == null -> kcal / Nutrients.KJ_PER_KCAL
            else -> kcal
        }
        val chosen = resolve(energy, candidates)
        return LabelReading(
            kcal = energy?.let { Math.round(it).toDouble() },
            protein = chosen[Key.Protein],
            carbs = chosen[Key.Carbs],
            fat = chosen[Key.Fat],
            sugar = chosen[Key.Sugar],
            saturates = chosen[Key.Saturates],
            fibre = chosen[Key.Fibre],
            salt = chosen[Key.Salt] ?: chosen[Key.Sodium]?.times(2.5),
            servingGrams = servingWeight.findAll(allText).mapNotNull { number(it.groupValues[1]) }
                .firstOrNull { it != 100.0 && it > 0 },
            isLiquid = per100ml.containsMatchIn(allText),
        )
    }

    private fun pickEnergy(row: List<Cell>, headerX: Float?, pattern: Regex, text: String): Double? {
        val cells = row.flatMap { cell -> pattern.findAll(cell.text).mapNotNull { number(it.groupValues[1])?.let { n -> cell.x to n } } }
        if (cells.isEmpty()) return pattern.find(text)?.let { number(it.groupValues[1]) }
        return nearest(cells, headerX)
    }

    /** The per-100 g column is the one under its heading or, failing that, the first one. */
    private fun <T> nearest(cells: List<Pair<Float, T>>, headerX: Float?): T =
        if (headerX == null) cells.first().second else cells.minBy { kotlin.math.abs(it.first - headerX) }.second

    /** All plausible readings of the value in [row], best first. */
    private fun readings(row: List<Cell>, key: Key, headerX: Float?): List<Double>? {
        val cells = row.flatMap { cell ->
            val afterLabel = cell.text.substringAfterLast("per 100g", cell.text)
            amount.findAll(repairDigits(afterLabel)).filter { it.groupValues[3] != "%" }.map { cell.x to it }.toList()
        }
        if (cells.isEmpty()) {
            return if (row.any { traceWord.containsMatchIn(it.text) }) listOf(0.0) else null
        }
        val match = nearest(cells, headerX)
        val value = number(match.groupValues[2]) ?: return null
        val unit = match.groupValues[3].lowercase()
        val base = if (unit == "mg") value / 1000 else value
        val withoutTrailingNine = match.groupValues[2]
            .takeIf { unit.isEmpty() && it.length > 1 && it.endsWith("9") }
            ?.dropLast(1)?.trimEnd('.', ',')?.let(::number)
        val limit = if (key == Key.Salt || key == Key.Sodium) 40.0 else 100.0
        // With no unit seen, a final 9 is more likely to be the missing "g".
        return listOfNotNull(withoutTrailingNine, base).filter { it <= limit }.ifEmpty { null }
    }

    /** Chooses between alternative readings so that the macronutrients best explain the energy. */
    private fun resolve(kcal: Double?, candidates: Map<Key, List<Double>>): Map<Key, Double> {
        val first = candidates.mapValues { it.value.first() }
        if (kcal == null) return first
        var best = first
        var bestError = Double.MAX_VALUE
        val options = listOf(Key.Fat, Key.Carbs, Key.Protein, Key.Fibre).map { key -> candidates[key].orEmpty().ifEmpty { listOf(null) } }
        for (fat in options[0]) for (carbs in options[1]) for (protein in options[2]) for (fibre in options[3]) {
            val error = kotlin.math.abs(9 * (fat ?: 0.0) + 4 * (carbs ?: 0.0) + 4 * (protein ?: 0.0) + 2 * (fibre ?: 0.0) - kcal)
            if (error < bestError - 0.5) {
                bestError = error
                best = first + listOfNotNull(
                    fat?.let { Key.Fat to it }, carbs?.let { Key.Carbs to it },
                    protein?.let { Key.Protein to it }, fibre?.let { Key.Fibre to it },
                )
            }
        }
        // "Of which" values can't exceed their parent; use that to settle them too.
        fun within(child: Key, parent: Key): Pair<Key, Double>? {
            val limit = best[parent] ?: return null
            return candidates[child]?.firstOrNull { it <= limit + 0.05 }?.let { child to it }
        }
        return best + listOfNotNull(within(Key.Saturates, Key.Fat), within(Key.Sugar, Key.Carbs))
    }

    /** Fixes letters recognised inside numbers: "O.5g" and "l2g". */
    private fun repairDigits(text: String): String = text
        .replace(Regex("(?<![A-Za-z])[oO](?=[.,]\\d)"), "0")
        .replace(Regex("(?<=\\d[.,])[oO]"), "0")
        .replace(Regex("(?<![A-Za-z])[lI|](?=\\d)"), "1")

    private fun number(text: String): Double? {
        val cleaned = text.trimEnd('.', ',')
        // "1,046" is a thousand separator; "0,5" is a decimal comma.
        val normal = if (Regex("\\d,\\d{3}").matches(cleaned)) cleaned.replace(",", "") else cleaned.replace(',', '.')
        return normal.toDoubleOrNull()
    }
}
