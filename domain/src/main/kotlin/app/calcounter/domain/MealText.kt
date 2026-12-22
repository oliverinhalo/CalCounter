package app.calcounter.domain

/**
 * An amount as people say it: "200 g", "2 large", "half a tin", "a handful".
 *
 * @property number null when only a size or a unit was said.
 * @property unit a word such as "slice" or "tin", in the singular; null for weights and for foods counted by themselves.
 * @property grams the weight (or millilitres) when it was given exactly.
 */
data class SaidAmount(val number: Double? = null, val unit: String? = null, val size: String? = null, val grams: Double? = null) {
    val isEmpty: Boolean get() = number == null && unit == null && size == null && grams == null
}

/**
 * One food as typed or spoken.
 *
 * @property name the words to search for.
 * @property kcal set for "lunch out 650 kcal", where the energy is all that's known.
 * @property times how often exactly the same was already said, which tells two coffees on one list apart.
 * @property cooking how it was cooked, when that isn't a state it could have been weighed in.
 * @property inFull the name with the words about cooking still in it, because some foods are sold by such a name.
 */
data class SaidFood(
    val name: String, val amount: SaidAmount = SaidAmount(), val kcal: Double? = null, val times: Int = 0,
    val cooking: SaidCooking? = null, val inFull: String? = null,
)

/**
 * Something mentioned in a list of foods.
 *
 * "Macaroni and cheese" is one food and "chicken and rice" are two. Only the food database can tell them apart, so the
 * places where it could be split are kept.
 */
class Mention internal constructor(private val words: List<String>, private val joins: List<String>) {
    /** How many foods this is if every "and" stands between two of them. */
    val size: Int get() = words.size

    /** Reads parts [from] until [to] as one food. */
    fun food(from: Int = 0, to: Int = size): SaidFood? =
        MealText.food((from until to).joinToString("") { words[it] + if (it < to - 1) joins[it] else "" })
}

/** Reads "2 eggs, 2 slices of toast with 10g butter and a flat white" into foods and amounts. */
object MealText {
    private const val NUMBER = "\\d+(?:[.,]\\d+)?"
    private const val PINT = 568.0

    private val numberWords = mapOf(
        "a" to 1.0, "an" to 1.0, "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0, "six" to 6.0, "seven" to 7.0,
        "eight" to 8.0, "nine" to 9.0, "ten" to 10.0, "eleven" to 11.0, "twelve" to 12.0, "dozen" to 12.0, "couple" to 2.0, "few" to 3.0, "another" to 1.0,
        "half" to 0.5, "quarter" to 0.25, "third" to 1.0 / 3,
    )

    /** Weights in grams, volumes in millilitres. */
    private val measured = mapOf(
        "g" to 1.0, "gr" to 1.0, "gm" to 1.0, "gms" to 1.0, "gram" to 1.0, "grams" to 1.0, "gramme" to 1.0, "grammes" to 1.0,
        "kg" to 1000.0, "kilo" to 1000.0, "kilos" to 1000.0, "kilogram" to 1000.0, "kilograms" to 1000.0,
        "oz" to 28.35, "ounce" to 28.35, "ounces" to 28.35, "lb" to 453.6, "lbs" to 453.6, "pound" to 453.6, "pounds" to 453.6,
        "ml" to 1.0, "mls" to 1.0, "millilitre" to 1.0, "millilitres" to 1.0, "cl" to 10.0,
        "l" to 1000.0, "litre" to 1000.0, "litres" to 1000.0, "liter" to 1000.0, "liters" to 1000.0,
        "pint" to PINT, "pints" to PINT,
    )

    private val energy = setOf("kcal", "kcals", "cal", "cals", "calorie", "calories")

    /** Words people count food in, and the one word each is known by here. */
    private val units: Map<String, String> = buildMap {
        fun unit(name: String, vararg others: String) {
            put(name, name)
            others.forEach { put(it, name) }
        }
        unit("teaspoon", "teaspoons", "tsp", "tsps", "teaspoonful")
        unit("dessertspoon", "dessertspoons", "dsp")
        unit("tablespoon", "tablespoons", "tbsp", "tbsps", "tbs", "tablespoonful")
        unit("spoon", "spoons", "spoonful", "spoonfuls")
        unit("handful", "handfuls", "fistful")
        unit("splash", "splashes", "dash")
        unit("tin", "tins", "can", "cans")
        unit("pack", "packs", "packet", "packets", "pkt", "bag", "bags", "sachet", "sachets", "box", "boxes")
        unit("pot", "pots", "tub", "tubs", "punnet", "punnets")
        unit("portion", "portions", "serving", "servings", "helping", "helpings", "plate", "plates", "plateful")
        listOf(
            "slice", "rasher", "piece", "chunk", "ladle", "cup", "mug", "glass", "drizzle", "bowl", "jar", "bottle", "carton", "bar", "scoop", "knob", "pinch",
            "clove", "stick", "square", "ball", "wedge", "nest", "spear", "floret", "head", "cob", "measure", "shot", "cube", "segment", "finger",
            "fillet", "leaf", "flute",
        ).forEach { unit(it, if (it.endsWith("s") || it.endsWith("ch")) "${it}es" else "${it}s") }
        unit("bowl", "bowlful")
        unit("slice", "round", "rounds")
        unit("tablespoon", "dollop", "dollops")
        unit("leaf", "leaves")
    }

    private val sizes = mapOf(
        "small" to "small", "little" to "small", "mini" to "mini", "medium" to "medium", "large" to "large", "big" to "large", "thin" to "thin", "thick" to "thick",
        "heaped" to "heaped", "heaping" to "heaped",
    )

    /** Foods whose names start with a number. */
    private val numberedNames = Regex("^(half (fat|and half)|quarter pounder|7 ?up|five (guys|alive)|three bean|\\d+ bean|a la)\\b.*")

    /** Foods whose names start with a size or a unit. */
    private val measuredNames = Regex(
        "^(pot noodle|cup ?a ?soup|square crisps|glass noodle|big mac|mini (egg|roll|cheddar|babybel)|thin crust|thick cut|bar snack|finger roll|cob salad|ball park|stick of rock).*",
    )

    /** "A whole avocado" has a size, "whole milk" doesn't, and "a double vodka" isn't like double cream. */
    private val wholeNames = Regex("^whole (milk|grain|wheat|nut|earth|foods).*")
    private val shots = Regex("^(double|single) (vodka|gin|rum|whisky|whiskey|tequila|brandy|cognac|bourbon|spirit).*")
    private val eggOmelette = Regex("^(?:an? )?($NUMBER|two|three|four)[- ]eggs? (omelettes?|omelets?)\\b(.*)$")
    private val thousands = Regex("(?<=\\d),(?=\\d{3}\\b)")
    private val decimalComma = Regex("(?<=\\d),(?=\\d)")
    private val multiplied = Regex("^($NUMBER) ?x ?($NUMBER) ?([a-z]+) (.+)$")
    private val spaces = Regex("\\s+")
    private val listMarks = Regex("^\\s*(?:[-•*–]|\\d+[.)])\\s+")
    private val hardBreaks = Regex("[,;\\n]|\\s\\+\\s|\\s(?:then|plus|as well as|followed by)\\s")
    private val softBreaks = Regex("\\s(?:and|with|&|on)\\s")
    private val andAHalf = Regex("^a (half|quarter)\\b")
    private val joiningWords = setOf("and", "with", "on", "in", "of", "then", "plus", "a", "an", "the", "some")
    private val introductions = Regex("^(?:i (?:just )?(?:had|ate|drank)|had|ate|just had|for (?:breakfast|lunch|dinner|tea|a snack)(?: i had)?|and|with|also|some|then|plus)\\s+")

    /** "A pound and a half of mince", but not "a burger and a half portion of chips". */
    private val halfBehind = Regex("\\b(?:an?|one|1) ([a-z]+) and a half of\\b")

    /** One way of writing for apostrophes, fractions, "times", thousands and halves. */
    internal fun tidy(text: String): String =
        text.lowercase().replace('’', '\'').replace('×', 'x').replace("⁄", "/").replace(thousands, "").replace(decimalComma, ".")
            .replace(halfBehind) { match -> match.groupValues[1].let { if (it in measured || it in units) "one and a half $it of" else match.value } }

    fun read(text: String): List<Mention> =
        CookingWords.joined(tidy(text)).split(hardBreaks).map { it.replace(listMarks, "").trim(' ', '.', '!', '?', '-', '–', ':') }
            .flatMap(::splitAtAmounts).flatMap { splitRun(withoutIntroduction(it)) }.mapNotNull(::mention)

    /**
     * Splits foods that follow each other without anything between, as speech comes: "two eggs two slices of toast".
     *
     * An amount after a food starts the next one, unless amounts are given behind their foods: "chicken 200g rice 150g".
     */
    private fun splitRun(phrase: String): List<String> {
        val (first, rest) = leading(phrase.trim())
        val words = rest.split(' ')
        for (index in 1 until words.size) {
            val word = words[index]
            val before = words[index - 1]
            if (words.take(index).none { it.length > 1 && it[0].isLetter() } || before in joiningWords || before == "x") continue
            val canStart = word.first().isDigit() || word.first() in "½¼¾" || word in numberWords && (!first.isEmpty || word !in setOf("a", "an", "half", "quarter", "third"))
            if (!canStart || '%' in word) continue
            val tail = words.drop(index).joinToString(" ")
            val (amount, food) = leading(tail)
            // "Toast 2 slices"
            if (food.split(' ').all { it in units || it in sizes }) continue
            // "Pizza 12 inch"
            if (food.substringBefore(' ') in setOf("inch", "inches", "cm", "seed", "seeds", "grain", "pack")) continue
            if (amount.isEmpty || food.length < 2 || energy.any { food.startsWith(it) }) continue
            val name = words.take(index).joinToString(" ")
            // "Pan fried 150g salmon"
            if (first.isEmpty && (CookingWords.isWay(name) || Condition.isOnly(words.take(index)))) return splitRun(tail.removeSuffix(food) + "$name $food")
            // "Chicken breast 200g grilled"
            if (first.isEmpty && Condition.isOnly(food.split(' '))) return listOf(tail.removeSuffix(food) + "$name $food")
            if (first.isEmpty && amount.grams != null && !trailing(food).first.isEmpty) return listOf("$name ${tail.removeSuffix(food)}".trim()) + splitRun(food)
            return listOf(phrase.trim().removeSuffix(tail).trim()) + splitRun(tail)
        }
        return listOf(phrase)
    }

    /** "Toast with 10g butter": a new amount always starts a new food. */
    private fun splitAtAmounts(phrase: String): List<String> {
        var from = 0
        val result = mutableListOf<String>()
        for (match in softBreaks.findAll(phrase)) {
            val next = phrase.substring(match.range.last + 1).trim()
            val startsWithAmount = !leading(next).first.isEmpty && !andAHalf.containsMatchIn(next)
            if (startsWithAmount && phrase.substring(from, match.range.first).isNotBlank()) {
                result += phrase.substring(from, match.range.first)
                from = match.range.last + 1
            }
        }
        return result + phrase.substring(from)
    }

    private fun mention(phrase: String): Mention? {
        val clean = withoutIntroduction(phrase)
        val whole = food(clean) ?: return null
        val joins = if (whole.kcal != null) emptyList() else softBreaks.findAll(clean).map { it.value }.toList()
        val words = if (joins.isEmpty()) listOf(clean) else clean.split(softBreaks)
        return Mention(words, joins)
    }

    /** Takes off "for lunch I had" and the like. */
    private fun withoutIntroduction(phrase: String): String =
        generateSequence(phrase.trim()) { it.replace(introductions, "").trim() }.zipWithNext().first { (a, b) -> a == b }.first

    /** Null when no food is named. */
    internal fun food(phrase: String): SaidFood? {
        val text = phrase.replace(spaces, " ").trim()
        val (cooking, rest) = CookingWords.split(text) ?: return plainFood(text)
        return plainFood(rest)?.copy(cooking = cooking.takeIf { it != SaidCooking() }, inFull = plainFood(text)?.name)
    }

    private fun plainFood(text: String): SaidFood? {
        if (text.none { it.isLetter() } || text in joiningWords) return null
        eggOmelette.matchEntire(text)?.let { match ->
            val (eggs, name, rest) = match.destructured
            return SaidFood("$name$rest".trim(), SaidAmount(1.0, size = Amounts.format(numberWords[eggs] ?: number(eggs) ?: 2.0)))
        }
        kcalIn(text)?.let { return it }
        val (first, rest) = leading(text)
        if (rest.length >= 2) {
            if (!first.isEmpty) return SaidFood(rest, first)
            val (last, before) = trailing(text)
            if (!last.isEmpty && before.length >= 2) return SaidFood(before, last)
        }
        return SaidFood(text)
    }

    private val aroundKcal = Regex("^\\s*(of|for)\\s+|\\s+(of|for)\\s*$|[():=-]")
    private val kcalPattern = Regex("($NUMBER) ?(${energy.joinToString("|")})\\b")

    private fun kcalIn(text: String): SaidFood? {
        val match = kcalPattern.find(text) ?: return null
        val kcal = number(match.groupValues[1]) ?: return null
        val name = text.removeRange(match.range).replace(aroundKcal, " ").replace(spaces, " ").trim()
        return SaidFood(name, kcal = kcal)
    }

    private val stuckTogether = Regex("^($NUMBER)([a-z]+)\\b")
    private val timesSign = Regex("^($NUMBER) ?x ")

    /** Reads an amount at the start. @return the amount, and what follows it. */
    private fun leading(text: String): Pair<SaidAmount, String> {
        val nothing = SaidAmount() to text
        if (numberedNames.matches(text)) return nothing
        multiplied.matchEntire(text)?.let { match ->
            val (times, each, unit, rest) = match.destructured
            measured[unit]?.let { return SaidAmount(grams = (number(times) ?: 1.0) * (number(each) ?: 1.0) * it) to withoutOf(withoutContainer(rest)) }
        }
        var words = text.replace(stuckTogether, "$1 $2").replace(timesSign, "$1 ").split(' ')
        val (number, used) = numberAt(words)
        words = words.drop(used)
        if (words.isEmpty()) return nothing
        val saidArticle = used > 0
        val next = words.first()
        measured[next]?.takeIf { saidArticle || words.getOrNull(1) == "of" }?.let { grams ->
            val rest = withoutOf(words.drop(1))
            val amount = SaidAmount(number ?: 1.0, "pint".takeIf { grams == PINT }, grams = rounded((number ?: 1.0) * grams))
            return if (rest.isEmpty()) nothing else (if (amount.unit == null) amount.copy(number = null) else amount) to rest
        }
        if (next == "fl" && words.getOrNull(1) in setOf("oz", "ounce", "ounces")) return SaidAmount(grams = rounded((number ?: 1.0) * 28.4)) to withoutOf(words.drop(2))
        // "7up" and "5% fat mince" start with a digit but not with an amount.
        if (words.first().firstOrNull()?.isLetter() != true) return nothing

        val name = words.joinToString(" ")
        if (measuredNames.matches(name)) return (if (number == null) SaidAmount() else SaidAmount(number)) to name
        var size = when {
            words.size < 2 -> null
            shots.matches(name) || next == "whole" && !wholeNames.matches(name) -> next
            else -> sizes[next]
        }
        if (size != null) words = words.drop(1)
        if (words.first() == "dessert" && words.getOrNull(1) == "spoon") words = listOf("dessertspoon") + words.drop(2)
        if (words.first() == "serving" && words.getOrNull(1) in setOf("spoon", "spoons", "spoonfuls")) {
            size = "large"
            words = words.drop(1)
        }
        val unit = units[words.first()]
        val of = words.getOrNull(1) == "of"
        if (unit != null && words.size > 1 && (saidArticle || size != null || of)) {
            val rest = withoutOf(words.drop(1))
            return if (rest.isEmpty()) nothing else SaidAmount(number ?: 1.0, unit, size) to rest
        }
        // "2 loins of cod": counted in something not on the list, which may be the name of one of the food's pieces.
        if (number != null && of && words.size > 2) return SaidAmount(number, FoodRanker.singular(words.first()), size) to withoutOf(words.drop(1))
        return if (number == null && size == null) nothing else SaidAmount(number, size = size) to words.joinToString(" ")
    }

    private val brackets = Regex("[()]")
    private val dashBeforeAmount = Regex("\\s[-–:=]\\s?(?=\\S+$|\\S+ \\S+$)")
    private val amountAtEnd = Regex("^(.*?[a-z%].*?) (x ?)?($NUMBER(?:/\\d+)?[½¼¾⅓⅔]?|[½¼¾⅓⅔]|a|an|one|two|three|four|five|six|half)( ?[a-z]+)?( [a-z]+)?$")

    /** Reads an amount at the end: "chicken breast 200g", "toast (2 slices)", "eggs x2". */
    private fun trailing(text: String): Pair<SaidAmount, String> {
        val nothing = SaidAmount() to text
        val tidy = text.replace(brackets, " ").replace(dashBeforeAmount, " ").replace(spaces, " ").trim()
        val match = amountAtEnd.matchEntire(tidy) ?: return nothing
        val (food, times, digits, first, second) = match.destructured
        val number = numberWords[digits] ?: Amounts.parse(digits) ?: return nothing
        val words = listOf(first, second).map { it.trim() }.filter { it.isNotEmpty() }
        val size = words.firstNotNullOfOrNull { sizes[it] }
        val rest = words.filter { it !in sizes }
        val exact = rest.singleOrNull()?.let { measured[it] }
        return when {
            exact != null && size == null -> SaidAmount(grams = rounded(number * exact)) to food
            rest.size == 1 && rest.single() in units -> SaidAmount(number, units[rest.single()], size) to food
            rest.isEmpty() && (times.isNotEmpty() || size != null) -> SaidAmount(number, size = size) to food
            // A bare number at the end is a weight if it's big enough, or a count if it isn't part of a name ("Heinz 57").
            rest.isEmpty() && number >= 20 && number != 57.0 -> SaidAmount(grams = number) to food
            rest.isEmpty() && digits.first().isDigit() && number <= 12 -> SaidAmount(number) to food
            else -> nothing
        }
    }

    private val fractions = Regex("[½¼¾⅓⅔]|[1-9]/[2-9]")

    /** @return the number the words start with, and how many of them it took. */
    private fun numberAt(words: List<String>): Pair<Double?, Int> {
        val first = words.first()
        val second = words.getOrNull(1)
        // "½ a tin", "1 1/2 cups", "one and a half pints", "half a dozen", "a couple of", "three quarters of"
        val start = if (first == "a" && second in setOf("couple", "few", "half", "quarter", "third", "dozen") || first == "another" && second != null && (second in numberWords || number(second) != null)) 1 else 0
        val word = words[start]
        if (word == "half" && words.drop(start + 1).take(2) == listOf("a", "dozen")) return 6.0 to start + 3
        if (word in setOf("three", "3") && words.getOrNull(start + 1) in setOf("quarter", "quarters")) return 0.75 to skipOf(words, start + 2)
        if (word in setOf("two", "2") && words.getOrNull(start + 1) == "thirds") return 2.0 / 3 to skipOf(words, start + 2)
        val value = numberWords[word] ?: number(word) ?: return null to 0
        var used = start + 1
        var total: Double = value
        val fraction = words.getOrNull(used)
        if (word !in setOf("a", "an") && fraction != null && fractions.matches(fraction)) {
            total += Amounts.parse(fraction) ?: 0.0
            used++
        } else if (words.drop(used).take(3) == listOf("and", "a", "half")) {
            total += 0.5
            used += 3
        }
        return total to if (word in setOf("half", "quarter", "third", "couple", "few", "dozen") || total < 1) skipOf(words, used) else used
    }

    /** Steps over the "a" in "half a tin" and the "of" in "a couple of eggs". */
    private fun skipOf(words: List<String>, from: Int): Int {
        var index = from
        if (words.getOrNull(index) == "of") index++
        if (words.getOrNull(index) in setOf("a", "an", "the")) index++
        return index
    }

    /** Nobody means 170.1 g by six ounces. */
    private fun rounded(grams: Double): Double = if (grams >= 20) Math.round(grams).toDouble() else grams

    private fun number(word: String): Double? = when {
        word.isEmpty() || word.last() == '%' -> null
        '/' in word -> word.takeIf { fractions.matches(it) }?.let(Amounts::parse)
        word.first().isDigit() || word.first() in "½¼¾⅓⅔" -> Amounts.parse(word)
        else -> null
    }

    /** "2 x 330ml cans of cola" */
    private fun withoutContainer(rest: String): String = if (units[rest.substringBefore(' ')] != null && ' ' in rest) rest.substringAfter(' ') else rest

    private fun withoutOf(text: String): String = withoutOf(text.split(' '))

    private fun withoutOf(words: List<String>): String = words.dropWhile { it == "of" || it == "the" }.joinToString(" ")
}
