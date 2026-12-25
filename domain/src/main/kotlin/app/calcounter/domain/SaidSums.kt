package app.calcounter.domain

/** Works out "1250-380 g rice" to 870 g, "2 to 3 biscuits" to 3, and "500 g mince between 4" to 125 g. It takes text that is tidied up already. */
internal object SaidSums {
    private const val NUMBER = "\\d+(?:\\.\\d+)?"
    private const val UNIT = "(?:kg|g|gr|gms?|grams?|grammes?|ml|mls|millilitres?|oz|ounces?)\\b"
    private const val LEAST_BARE_GRAMS = 100.0
    private const val LEAST_DIVIDED = 10.0
    private const val FEWEST_OF_US = 2.0

    val numberWords = mapOf(
        "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0, "six" to 6.0, "seven" to 7.0, "eight" to 8.0, "nine" to 9.0, "ten" to 10.0, "twelve" to 12.0,
    )
    private val anyNumber = "$NUMBER|${numberWords.keys.joinToString("|")}"

    private val signsInWords = mapOf("minus" to "-", "less" to "-", "take away" to "-", "−" to "-", "plus" to "+", "divided by" to "/", "÷" to "/")
    private val anySign = "(?:[-−+/÷]|${signsInWords.keys.filter { it.length > 1 }.joinToString("|")})"
    private val sum = Regex("(?<![\\w./%-])$NUMBER(?: ?$UNIT)?(?: ?$anySign ?$NUMBER(?: ?$UNIT)?)+(?![\\w./%-])")
    private val signAtEnd = Regex("(?<=[\\da-z]) ?$anySign$")
    private val range = Regex("(?<![\\w./%-])(?<!omega )($anyNumber)( ?$UNIT)? ?(?:[-–—]| to | or ) ?($anyNumber)( ?$UNIT)?(?![\\w./%-])")
    private val unit = Regex(UNIT)
    private val noWeight = Regex("^ ?(?:k?cals?|calories?|kj|inch|inches|cm|days?|years?|months?)\\b")

    private val phraseBreak = Regex("[,;\\n]")
    private val nothingBefore = Regex("(?:^|\\b(?:and|with|on|plus|then|had|ate|drank|about|around|roughly|maybe|of|add|log|&)) *$")
    private val nothingAfter = Regex("^ *(?:$|(?:and|with|plus|on|&)\\b)")

    val sharers = listOf("people", "persons", "of us", "adults", "ways", "portions", "servings")
    private val anySharers = "(?: (?:${sharers.joinToString("|")}))"
    private val shared = Regex(
        " ?(?:(?:split|shared|divided) )?(?:(?:between|among|amongst) (?:the )?|(?<=divided |shared )by )($anyNumber|us)$anySharers?(?=$|[,;\\n]| and | with )" +
            "| ?(?:split|shared|divided) (?:by |into |in )?($anyNumber)$anySharers(?=$|[,;\\n]| and | with )",
    )
    private val foodsOfAPhrase = Regex("(?<= and | with | & )")
    private val weight = Regex("(?<![\\w./])($NUMBER)(?= ?$UNIT)")
    private val beforeAnAmount = setOf("i", "we", "had", "ate", "shared", "split", "and", "with", "then")

    fun workedOut(text: String): String = shareOf(text.replace(sum) { resultOf(it, text) ?: it.value }.replace(range, ::higherEnd))

    fun withoutSignAtEnd(text: String): String = text.replace(signAtEnd, "")

    fun endsWithSharers(text: String): Boolean = shared.findAll(text).any { it.range.last == text.lastIndex }

    private fun resultOf(sum: MatchResult, text: String): String? {
        val units = unit.findAll(sum.value).map { it.value }.toList()
        val plain = signsInWords.entries.fold(sum.value.replace(unit, "")) { said, (word, sign) -> said.replace(word, sign) }.filter { it != ' ' }
        val first = plain.takeWhile { it.isDigit() || it == '.' }.toDouble()
        val before = text.substring(0, sum.range.first).split(phraseBreak).last()
        val after = text.substring(sum.range.last + 1)
        val isOneAmount = nothingBefore.containsMatchIn(before) || nothingAfter.containsMatchIn(after.split(phraseBreak).first())
        val isWeight = units.isNotEmpty() || first >= LEAST_BARE_GRAMS && '/' !in plain && !noWeight.containsMatchIn(after)
        val isCount = '+' in plain && ' ' !in sum.value
        return when {
            !isOneAmount || units.map { it.first() }.distinct().size > 1 || !isWeight && !isCount || '/' in plain && first < LEAST_DIVIDED -> null
            else -> Amounts.sum(plain)?.let { Amounts.format(it) + if (isWeight) " ${units.firstOrNull() ?: "g"}" else "" }
        }
    }

    private fun higherEnd(range: MatchResult): String {
        val (from, firstUnit, to, lastUnit) = range.destructured
        return if (numberIn(from) < numberIn(to)) to + lastUnit.ifEmpty { firstUnit } else range.value
    }

    private fun numberIn(word: String): Double = if (word == "us") FEWEST_OF_US else numberWords[word] ?: word.toDouble()

    private fun shareOf(text: String): String {
        val match = shared.find(text) ?: return text
        val sharers = numberIn(match.groupValues.drop(1).first { it.isNotEmpty() })
        if (sharers < 2) return text
        val start = text.substring(0, match.range.first).indexOfLast { it in ",;\n" } + 1
        val foods = text.substring(start, match.range.first).split(foodsOfAPhrase).joinToString("") { dividedBy(sharers, it) }
        return shareOf(text.substring(0, start) + foods + text.substring(match.range.last + 1))
    }

    private fun dividedBy(sharers: Double, food: String): String {
        weight.find(food)?.let { return food.replaceRange(it.range, Amounts.format(it.value.toDouble() / sharers)) }
        val words = food.trimStart().split(' ').dropWhile { it in beforeAnAmount }.ifEmpty { return food }
        val (number, used) = MealText.numberAt(words)
        if (number == null && words.none(MealText::isSize)) return food
        val share = Amounts.format((number ?: 1.0) / sharers)
        return (listOf(share) + words.drop(used)).joinToString(" ", prefix = food.takeWhile { it == ' ' })
    }
}
