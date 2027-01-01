package app.calcounter.domain

/** @property readings what the [kcal] could be for: the last food by itself, then with the one before it, and so on. */
data class SaidCalories(val kcal: Double, val readings: List<Reading>) {
    /** @property before the foods that these calories leave out. */
    data class Reading(val dish: String, val before: String)
}

/** @property after the foods behind the last calories. */
data class LineWithCalories(val counted: List<SaidCalories>, val after: String)

/** Menus print the calories of a whole dish: "fish and chips 1,240 kcal, a pint of lager". */
object CaloriesInText {
    private const val NUMBER = "\\d+(?:\\.\\d+)?"
    private const val KCAL = "kcals?|cals?|calories?"
    private const val ENERGY = "($NUMBER) ?($KCAL|kj)\\b"
    private const val SPRAY = "1 ?cal(?:orie)?s? (?:[a-z]+ ){0,3}(?:oil|sprays?)\\b"
    private const val JOIN = "(?:and|with|plus|then|on|&|\\+)"
    private const val BREAK = "[,;\\n]"
    private const val EACH = "each|apiece|a piece|per piece"

    /** The unit is recognised before it's complete, so that the list doesn't jump while it's typed. */
    private val calories = Regex(
        "[(\\[]?(?:\\b(?:about|around|roughly|approx(?:imately)?|circa|ca\\.?|only|just) |~ ?)?\\b(?!$SPRAY)(?:$ENERGY(?: ?[/|(,]? ?$ENERGY)?|($NUMBER) ?(?:kc|kca|calo|calor|calori)$|(\\d{3,}) ?k$)[)\\]]?",
    )
    private val phraseBreak = Regex(BREAK)
    private val join = Regex("\\s$JOIN\\s")
    private val foodBreak = Regex("$BREAK\\s*|\\s$JOIN\\s")

    private val nameBehind = Regex("^ ?(?:(?:of|for) |[-–:] ?)?(?!(?:$JOIN|$EACH|at|from|in|total|altogether|per|without|no)\\b)[a-z][^,;\\n]*")
    private val gaps = Regex(" {2,}")
    private val each = Regex("^ (?:$EACH)\\b")
    private val remark = Regex("^ (?:$EACH|at|from|in|total|altogether|per|without|no)\\b.*?(?=$|[,;\\n]| $JOIN )")
    private val endOfFoods = Regex("(?:^|[\\s,;:=(–-]|\\b(?:$JOIN|of|for|is|was|has|at|an?|the))+$")
    private val article = Regex("^(?:an?|the|my|some|one) (?!(?:few|couple|half|quarter|third|dozen)\\b)")

    private val burned = Regex("\\bburn(?:ed|t) (?:(?:about|around|roughly|off|over|nearly|another) )?[\\d,.]+ ?(?:$KCAL|kj)\\b", RegexOption.IGNORE_CASE)

    /** "Burned 300 calories" is the opposite of eating them. */
    fun areBurned(text: String): Boolean = burned.containsMatchIn(text)

    fun read(text: String): LineWithCalories {
        val said = MealText.workedOut(text)
        val counted = mutableListOf<SaidCalories>()
        var from = 0
        for (match in calories.findAll(said)) {
            if (match.range.first < from) continue
            val before = said.substring(from, match.range.first)
            val behind = said.substring(match.range.last + 1)
            val foods = before.replace(endOfFoods, "").trim(' ', ',', ';', '\n')
            val foodBehind = nameBehind.find(behind)?.value?.let(::untilNextAmount)
            val isPartOfTheName = foodBehind != null && match.value.endsWith(" calorie")
            val named = foodBehind?.takeIf { isPartOfTheName || before.split(phraseBreak).last().replace(endOfFoods, "").isBlank() }
            val isForEach = isPartOfTheName || each.containsMatchIn(behind)
            val readings = when {
                isPartOfTheName -> readings("$before$named".replace(gaps, " ").trim(' ', ',', ';', '\n')).take(1)
                named != null -> listOf(SaidCalories.Reading(dish(named), foods))
                isForEach -> readings(foods).take(1)
                else -> readings(foods)
            }
            counted += SaidCalories(match.kcal() * if (isForEach) MealText.countIn(readings.first().dish) else 1.0, readings)
            from = match.range.last + 1 + (named ?: remark.find(behind)?.value.orEmpty()).length
        }
        return if (counted.isEmpty()) LineWithCalories(counted, text) else LineWithCalories(counted, said.substring(from))
    }

    private fun MatchResult.kcal(): Double {
        val (first, firstUnit, second, secondUnit, begun, hundredsBegun) = destructured
        return when {
            begun.isNotEmpty() -> begun.toDouble()
            hundredsBegun.isNotEmpty() -> hundredsBegun.toDouble()
            firstUnit != KILOJOULES -> first.toDouble()
            secondUnit.isNotEmpty() && secondUnit != KILOJOULES -> second.toDouble()
            else -> first.toDouble() / Nutrients.KJ_PER_KCAL
        }
    }

    /** "And" joins what's on one plate, unless an amount comes next: "burger and chips", but "a burger and a coke". */
    private fun readings(foods: String): List<SaidCalories.Reading> {
        val readings = mutableListOf<SaidCalories.Reading>()
        var rest = foods
        while (true) {
            val join = foodBreak.findAll(rest).lastOrNull { phraseBreak.matchesAt(rest, it.range.first) || startsWithAmount(rest, it) }
            val before = join?.let { rest.substring(0, it.range.first) }.orEmpty()
            readings += SaidCalories.Reading(dish(foods.substring(join?.let { it.range.last + 1 } ?: 0)), before.replace(endOfFoods, ""))
            if (join == null || phraseBreak.matchesAt(rest, join.range.first) && isWeighed(before)) return readings
            rest = before
        }
    }

    /** What is on the scales at home isn't on a menu. */
    private fun isWeighed(foods: String) = MealText.lastFoodIn(foods)?.amount?.grams != null

    private fun startsWithAmount(text: String, join: MatchResult) = MealText.startsWithAmount(text.substring(join.range.last + 1))

    private fun untilNextAmount(foods: String): String = join.findAll(foods).firstOrNull { startsWithAmount(foods, it) }?.let { foods.substring(0, it.range.first) } ?: foods

    private fun dish(said: String): String =
        MealText.withoutIntroduction(SmallTalk.removedFrom(said.trim(' ', '.', '!', '-', '–', ':', '('))).removePrefix("of ").removePrefix("for ").replace(article, "")

    private const val KILOJOULES = "kj"
}
