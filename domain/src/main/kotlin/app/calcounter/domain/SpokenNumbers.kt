package app.calcounter.domain

/** Numbers written out, as some speech input leaves them: "two hundred and fifty grams", "seventy eight point four". */
internal object SpokenNumbers {
    private val ones = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
        .withIndex().associate { (value, word) -> word to value }
    private val tens = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety").withIndex().associate { (index, word) -> word to (index + 2) * 10 }

    private val one = ones.keys.sortedByDescending { it.length }.joinToString("|")
    private val ten = tens.keys.joinToString("|")
    private val belowHundred = "(?:(?:$ten)(?:[ -](?:$one))?|$one)"
    private val written = Regex("\\b(?:(?:(?:an? |$belowHundred )hundred)(?:(?: and)? $belowHundred)?|$belowHundred)\\b")
    private val point = Regex("(\\d+) point ((?:(?:\\d+|$one)(?: |$))+)")
    private val gap = Regex("[ -]")

    /** @param from smaller numbers stay as they are, because a food's name can start with them: "five guys", "three bean salad". */
    fun toDigits(text: String, from: Int = 0): String {
        val digits = written.replace(text) { match -> value(match.value).let { if (it < from) match.value else "$it" } }
        return point.replace(digits) { match ->
            val (whole, decimals) = match.destructured
            "$whole." + decimals.trim().split(' ').joinToString("") { "${ones[it] ?: it}" } + if (decimals.endsWith(' ')) " " else ""
        }
    }

    private fun value(words: String): Int = words.split(gap).fold(0) { total, word ->
        when (word) {
            "a", "an" -> 1
            "and" -> total
            "hundred" -> total * 100
            else -> total + (ones[word] ?: tens.getValue(word))
        }
    }
}
