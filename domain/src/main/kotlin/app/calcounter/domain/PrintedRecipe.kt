package app.calcounter.domain

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin

/** Finds the recipe on a photo of a page, where the list may stand beside the method, in two columns or in a table, and long lines run on. */
object PrintedRecipe {
    private const val NUMBER = "(?:\\d+(?:[.,/]\\d+)?(?: ?[½¼¾⅓⅔⅛]| \\d/\\d)?|[½¼¾⅓⅔⅛])"
    private const val UNIT = "(?:kg|g|ml|cl|l|litres?|tbsps?|tsps?|tablespoons?|teaspoons?|cups?|oz|lbs?|pints?|sachets?|tins?|cans?|cartons?|jars?|packs?|pots?|bags?|blocks?|cloves?|slices?|bunch(?:es)?|pinch|knob|handfuls?)"
    private const val AMOUNT = "$NUMBER ?$UNIT?"

    private val amountOnly = Regex("^(?:$NUMBER ?[x×] ?)?(?:$AMOUNT(?: ?(?:-|–|to) ?$AMOUNT)?|pinch|knob|handful)$", RegexOption.IGNORE_CASE)
    private val startsWithNumber = Regex("^(?:[•·*\\-–▢☐]\\s*)?[\\d½¼¾⅓⅔⅛]")
    private val amountsOnly = Regex("^$AMOUNT(?:\\s+$AMOUNT)*$", RegexOption.IGNORE_CASE)
    private val nameThenAmounts = Regex("^(\\p{L}[^\\d½¼¾⅓⅔⅛]*?)\\s+($AMOUNT)(?:\\s+$AMOUNT)*$", RegexOption.IGNORE_CASE)
    private val footnoteMarks = Regex("[*†‡°]+|(?<= )\\d{1,2}\\)")
    private val noFood = Regex("^(?:step|page|chapter|serves|makes|servings|prep|cook|time|total|difficulty)\\b", RegexOption.IGNORE_CASE)
    private val nutrition = Regex("^(?:energy|calories|k?cals?|kj|(?:sat\\.? )?fat|(?:of which )?(?:saturates|saturated|sugars?)|carb\\w*|protein|salt|sodium|fibre|typical values|per)\\b", RegexOption.IGNORE_CASE)

    private val besideTheList = Regex(
        "^(?:macros|nutrition|per (?:serving|portion|person|bowl)|calories|k?cals?|\\d+ ?k?cals?)\\b|\\d ?g (?:of )?(?:protein|carbs|fat)(?:[,;/|.]|$)|" +
            "^[\\d,.]+[km]? ?(?:likes?|views?|comments?|ratings?|reviews?|stars?|steps?|ingredients?|minutes?|mins?|hours?|hrs?|days?|weeks?)\\b",
        RegexOption.IGNORE_CASE,
    )

    private val leftOpen = Regex("(?:\\([^)]*|[(/&+]|\\b(?:plus|about|and|or|with|of|a|an|the|x|for))$", RegexOption.IGNORE_CASE)
    private val numberedStep = Regex("^(?:step )?\\d{1,2}[.):] ?\\p{L}|^step \\d", RegexOption.IGNORE_CASE)
    private val instruction = Regex(
        "^(?:\\d{1,2} )?(?:add|arrange|bake|beat|blend|boil|bring|brush|chill|combine|cook|cover|cut|divide|drain|drizzle|flake|fold|fry|gently|grease|grill|heat|in a|knead|leave|line|make|meanwhile|" +
            "melt|mix|once|place|pour|preheat|put|reduce|remove|repeat|return|rinse|roast|roll|season|serve|set|sift|simmer|slice|spoon|spread|sprinkle|stir|take|tip|toss|transfer|turn|using|wash|when|whisk|" +
            "while) (?:the|a|an|in|into|to|with|for|on|over|up|until|together|all|your|it|them|and|\\d)\\b|^cream (?:the|together)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val twoSentences = Regex("\\p{L}{3,}\\. \\p{Lu}")

    private val servings = Regex("\\b(?:serves|servings|makes|feeds|portions)\\b:?\\D{0,12}(\\d{1,2})\\b|\\b(\\d{1,2}) ?(?:servings|portions|people|persons|p\\b)", RegexOption.IGNORE_CASE)
    private val kcal = Regex("(?<![\\d./])(\\d{2,4}) ?(?:k?cals?|calories)\\b|^(?:k?cals?|calories):? (\\d{2,4})$", RegexOption.IGNORE_CASE)

    private val spaces = Regex("\\s+")
    private val oneReadAsLetter = Regex("^[Il|] (?=\\p{Ll})")
    private val zeroReadAsLetter = Regex("(?<=\\d)[oO](?=[\\doO]*(?: ?(?:g|kg|ml)\\b|\\b))")

    /** @return null unless there are at least three ingredients with an amount, because a page about something else has numbers too. */
    fun read(print: List<TextBox>): Recipe? {
        val all = print.map { it.copy(text = tidy(it.text)) }.filter { it.text.isNotEmpty() && it.height > 0 }
        val lines = withWholeLines(if (LabelParser.parseBoxes(all).valuesFound > 3) all.filterNot { nutrition.containsMatchIn(it.text) } else all)
        val lists = blocks(withAmountsJoined(lines)).map(::ingredientsIn).filter { it.lines.isNotEmpty() }
        val inTable = ingredientsInTable(lines)
        val inLists = readingOrder(withoutStrayNumbers(lists)).flatMap { it.lines }
        val ingredients = if (inTable.size > inLists.count(::hasAmount)) inTable else inLists
        if (ingredients.count(::hasAmount) < 3) return null
        return Recipe(name(lines, ingredients), servings(lines) ?: 1.0, ingredients, all.firstNotNullOfOrNull { statedKcal(it.text) })
    }

    private fun tidy(text: String) = text.trim().replace(oneReadAsLetter, "1 ").replace(zeroReadAsLetter, "0")

    /** Text recognition may end a box where its letters end, and then "tomatoes" looks like smaller print than "chopped" above it. */
    private fun withWholeLines(lines: List<TextBox>): List<TextBox> {
        val neighbours = lines.mapNotNull { above -> lines.filter { it.top > above.top && it.sharedWidth(above) > 0 }.minByOrNull { it.top }?.let { above to it } }
        val differences = neighbours.map { (above, below) -> ln(below.height / above.height) to ln(LetterHeight.of(below.text).total / LetterHeight.of(above.text).total) }
            .filter { (ofBoxes) -> abs(ofBoxes) < 0.5f }
        val boxesFollowLetters = differences.sumOf { (ofBoxes, ofLetters) -> (ofBoxes * ofLetters - ofLetters * ofLetters / 2).toDouble() } > 0
        return if (boxesFollowLetters) lines.map(LetterHeight::toWholeLine) else lines
    }

    /** How far the letters of a line reach above and below the line they stand on, as shares of the size of the print. */
    private class LetterHeight(val above: Float, val below: Float) {
        val total = above + below

        companion object {
            private val wholeLine = LetterHeight(0.9f, 0.21f)
            private val tall = Regex("[\\p{Lu}\\dbdfhkl()/½¼¾⅓⅔⅛]")

            fun of(text: String) = LetterHeight(
                above = if (tall.containsMatchIn(text)) 0.73f else if (text.any { it in "tij" }) 0.64f else 0.53f,
                below = if (text.any { it in "gjpqy,;()" }) 0.21f else 0f,
            )

            fun toWholeLine(line: TextBox): TextBox {
                val letters = of(line.text)
                val size = line.height / letters.total
                val baseline = line.bottom - size * letters.below
                return line.copy(top = baseline - size * wholeLine.above, bottom = baseline + size * wholeLine.below)
            }
        }
    }

    /** Many books set the amounts in a column of their own. */
    private fun withAmountsJoined(lines: List<TextBox>): List<TextBox> {
        val amounts = lines.filter { amountOnly.matches(it.text) }
        val foodOfAmount = amounts.associateWith { amount ->
            lines.filter { it !in amounts && it.isOnRowOf(amount) && it.left >= amount.right && it.left - amount.right < amount.height * 8 }.minByOrNull { it.left }
        }
        val joined = foodOfAmount.mapNotNull { (amount, food) -> food?.let { TextBox("${amount.text} ${it.text}", amount.left, minOf(amount.top, it.top), it.right, maxOf(amount.bottom, it.bottom)) } }
        return lines.filter { it !in foodOfAmount.values && foodOfAmount[it] == null } + joined
    }

    /** Lines of the same print right below each other. */
    private fun blocks(lines: List<TextBox>): List<List<TextBox>> {
        val blocks = mutableListOf<MutableList<TextBox>>()
        for (line in lines.sortedBy { it.centerY }) {
            val above = blocks.filter { line.continues(it) }.minByOrNull { line.top - it.last().bottom }
            if (above != null) above += line else blocks += mutableListOf(line)
        }
        return blocks
    }

    private fun TextBox.continues(block: List<TextBox>): Boolean {
        val last = block.last()
        return top - last.bottom < height * 1.4 && !isOnRowOf(last) && height / last.height in 0.7..1.4 && sharedWidth(last) > 0 && left - block.minOf { it.left } < height * 8
    }

    private fun TextBox.sharedWidth(other: TextBox) = minOf(right, other.right) - maxOf(left, other.left)

    private class IngredientList(val lines: List<String>, block: List<TextBox>) {
        val left = block.minOf { it.left }
        val top = block.first().top
        val bottom = block.last().bottom
        val lineHeight = block.first().height
        val amounts = lines.count(::hasAmount)
    }

    private fun ingredientsIn(block: List<TextBox>): IngredientList {
        val isUnderHeading = block.any { it.text.startsWith("ingredients", ignoreCase = true) }
        val list = block.dropWhile { if (isUnderHeading) !it.text.startsWith("ingredients", ignoreCase = true) else !hasAmount(it.text) && !isStep(it.text) }
            .takeWhile { !RecipeTextParser.method.matches(it.text) && !isStep(it.text) && !besideTheList.containsMatchIn(it.text) }.filter { !RecipeTextParser.heading.matches(it.text) && !servings.containsMatchIn(it.text) }
        val ingredients = withoutLineBreaks(list)
        val isList = ingredients.count(::hasAmount) * 2 >= ingredients.size
        return IngredientList(if (isList) ingredients else emptyList(), block)
    }

    private fun withoutStrayNumbers(lists: List<IngredientList>): List<IngredientList> {
        val longest = lists.maxByOrNull { it.amounts } ?: return emptyList()
        return lists.filter { it.amounts > 1 || abs(it.left - longest.left) < longest.lineHeight * 2 && maxOf(it.top - longest.bottom, longest.top - it.bottom) < longest.lineHeight * 6 }
    }

    private fun readingOrder(lists: List<IngredientList>): List<IngredientList> =
        lists.sortedBy { it.top }.sortedBy { list -> lists.filter { abs(it.left - list.left) < list.lineHeight * 5 }.minOf { it.left } }

    private fun withoutLineBreaks(list: List<TextBox>): List<String> {
        val items = mutableListOf<String>()
        list.forEachIndexed { index, line ->
            if (index > 0 && (leftOpen.containsMatchIn(items.last()) || line.runsOnFrom(list[index - 1], list))) items[items.lastIndex] += " " + line.text else items += line.text
        }
        return items
    }

    private fun TextBox.runsOnFrom(previous: TextBox, list: List<TextBox>): Boolean {
        if (startsWithNumber.containsMatchIn(text) || hasAmount(text) || top - previous.bottom > height * 0.6) return false
        val isIndented = left - list.minOf { it.left } > height * 0.5
        val firstWord = (right - left) * text.substringBefore(' ').length / text.length
        val hadNoRoomAbove = previous.right + firstWord > list.maxOf { it.right }
        return isIndented || previous.text.endsWith(',') || hadNoRoomAbove && (text[0].isLowerCase() || list.any { it.text[0].isLowerCase() && !hasAmount(it.text) })
    }

    /** Recipe cards list the food first, then its amount for two, three and four people. The first of them counts. */
    private fun ingredientsInTable(lines: List<TextBox>): List<String> {
        val cells = lines.map { it.copy(text = it.text.replace(footnoteMarks, "").replace(spaces, " ").trim()) }.sortedBy { it.top }
        val (amounts, others) = cells.partition { amountsOnly.matches(it.text) }
        val longNamesJoined = others.groupBy { amountRightOf(it, amounts, others) }.flatMap { (amount, names) ->
            if (amount == null) names.map { it.text } else listOf(names.joinToString(" ") { it.text } + " " + amount.text)
        }
        return longNamesJoined.mapNotNull { row ->
            val (name, amount) = nameThenAmounts.matchEntire(row)?.destructured ?: return@mapNotNull null
            "$amount $name".takeIf { !noFood.containsMatchIn(name) }
        }
    }

    private fun amountRightOf(name: TextBox, amounts: List<TextBox>, others: List<TextBox>): TextBox? =
        (amounts + others).filter { it.left >= name.right && it.isOnRowOf(name) }.minByOrNull { it.left }?.takeIf { it in amounts }

    private fun TextBox.isOnRowOf(other: TextBox) = abs(centerY - other.centerY) < minOf(height, other.height) * 0.6

    private fun isStep(text: String) = numberedStep.containsMatchIn(text) || instruction.containsMatchIn(text)

    private fun hasAmount(text: String) = !isStep(text) && !besideTheList.containsMatchIn(text) && !twoSentences.containsMatchIn(text) && !servings.containsMatchIn(text) && RecipeTextParser.hasAmount(text)

    /** The largest print, or else the line above the list. */
    private fun name(lines: List<TextBox>, ingredients: List<String>): String {
        val candidates = lines.filter { it.text.count(Char::isLetter) > 2 && !isNoName(it.text) }.sortedBy { it.top }
        val largest = candidates.maxByOrNull { it.height } ?: return ""
        val usual = lines.map { it.height }.sorted()[lines.size / 2]
        if (largest.height < usual * 1.25) return candidates.firstOrNull { line -> ingredients.none { line.text in it } }?.text?.takeIf { it.split(' ').size < 8 && !isStep(it) }.orEmpty().inSentenceCase()
        val large = candidates.filter { it.height > largest.height * 0.7 }
        fun TextBox.goesOnBelow(line: TextBox) = top > line.top && top - line.bottom < line.height
        val above = generateSequence(largest) { line -> large.lastOrNull { line.goesOnBelow(it) } }.drop(1).toList().reversed()
        val below = generateSequence(largest) { line -> large.firstOrNull { it.goesOnBelow(line) } }
        return (above + below).joinToString(" ") { it.text }.inSentenceCase()
    }

    private fun isNoName(text: String) = RecipeTextParser.heading.matches(text) || RecipeTextParser.method.matches(text) || servings.containsMatchIn(text) || noFood.containsMatchIn(text)

    private fun String.inSentenceCase() = if (any(Char::isLowerCase)) this else lowercase().replaceFirstChar(Char::uppercase)

    private fun servings(lines: List<TextBox>): Double? =
        lines.firstNotNullOfOrNull { line -> servings.find(line.text)?.let { match -> match.groupValues.drop(1).first { it.isNotEmpty() }.toDouble() } }?.takeIf { it >= 1 }

    private fun statedKcal(line: String): Double? {
        if ("100" in line) return null
        return kcal.find(line)?.let { match -> match.groupValues.drop(1).first { it.isNotEmpty() }.toDouble() }
    }
}

/** @property corners clockwise from the start of the line's top edge. */
data class SlantedLine(val text: String, val corners: List<Corner>) {
    data class Corner(val x: Float, val y: Float)

    val angle: Float get() = atan2(corners[1].y - corners[0].y, corners[1].x - corners[0].x)
}

/** Turns the print of a tilted photo level, because rows and columns can't be told apart otherwise. */
fun levelled(lines: List<SlantedLine>): List<TextBox> {
    if (lines.isEmpty()) return emptyList()
    val tilt = lines.sortedBy { it.text.length }.takeLast((lines.size + 1) / 2).map { it.angle }.sorted().let { it[it.size / 2] }
    return lines.map { line ->
        val level = line.corners.map { SlantedLine.Corner(it.x * cos(tilt) + it.y * sin(tilt), it.y * cos(tilt) - it.x * sin(tilt)) }
        TextBox(line.text, level.minOf { it.x }, level.minOf { it.y }, level.maxOf { it.x }, level.maxOf { it.y })
    }
}
