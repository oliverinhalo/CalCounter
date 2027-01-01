package app.calcounter.domain

internal const val EXTRA_LARGE = "extra large"

/** Bags for several people, which cost little more than those for one. */
internal const val SHARING = "sharing"

/**
 * Such as "200 g", "2 large", "half a tin" or "a handful". The [unit] is singular, and [grams] are only known for weights and volumes.
 *
 * @property isFew whether the [number] of three was only said as "a few".
 * @property isPoured whether the [grams] were said as millilitres, litres or pints.
 */
data class SaidAmount(
    val number: Double? = null, val unit: String? = null, val size: String? = null, val grams: Double? = null, val isFew: Boolean = false, val isPoured: Boolean = false,
) {
    val isEmpty: Boolean get() = number == null && unit == null && size == null && grams == null
}

/**
 * @property timesSaidBefore tells two coffees on one list apart.
 * @property nameWithCooking is kept because some foods are sold by such a name.
 */
data class SaidFood(
    val name: String, val amount: SaidAmount = SaidAmount(), val kcal: Double? = null, val timesSaidBefore: Int = 0,
    val cooking: SaidCooking? = null, val nameWithCooking: String? = null,
)

/**
 * "Macaroni and cheese" is one food and "chicken and rice" are two. Only the food database can tell, so this keeps every place to split.
 *
 * @property isRunOn whether nothing but its amount sets it apart from what was said before, as in "weetabix 2 eggs".
 */
class Mention internal constructor(private val parts: List<String>, private val joins: List<String>, val isRunOn: Boolean) {
    val partCount: Int get() = parts.size

    fun food(fromPart: Int = 0, untilPart: Int = partCount): SaidFood? =
        MealText.food((fromPart until untilPart).joinToString("") { parts[it] + if (it < untilPart - 1) joins[it] else "" })

    /** "6 nuggets" from McDonald's as "6 mcdonalds nuggets". */
    fun madeBy(brand: String): Mention? =
        MealText.withNameAfterAmount(brand, parts.first())?.let { Mention(listOf(it) + parts.drop(1), joins, isRunOn) }
}

/** Reads "2 eggs, 2 slices of toast with 10g butter and a flat white" into foods and amounts. */
object MealText {
    private const val NUMBER = "\\d+(?:[.,]\\d+)?"
    private const val PINT = 568.0
    private const val FEWEST_BARE_GRAMS = 20
    private const val MOST_BARE_PIECES = 12
    private const val HEINZ_57 = 57.0
    private const val ANY_FOOD = "food"

    private val numberWords = mapOf(
        "a" to 1.0, "an" to 1.0, "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0, "six" to 6.0, "seven" to 7.0,
        "eight" to 8.0, "nine" to 9.0, "ten" to 10.0, "eleven" to 11.0, "twelve" to 12.0, "dozen" to 12.0, "couple" to 2.0, "few" to 3.0, "another" to 1.0,
        "half" to 0.5, "quarter" to 0.25, "third" to 1.0 / 3,
    )

    private val gramsOrMillilitres = mapOf(
        "g" to 1.0, "gr" to 1.0, "gm" to 1.0, "gms" to 1.0, "gram" to 1.0, "grams" to 1.0, "gramme" to 1.0, "grammes" to 1.0,
        "kg" to 1000.0, "kilo" to 1000.0, "kilos" to 1000.0, "kilogram" to 1000.0, "kilograms" to 1000.0,
        "oz" to 28.35, "ounce" to 28.35, "ounces" to 28.35, "lb" to 453.6, "lbs" to 453.6, "pound" to 453.6, "pounds" to 453.6,
        "ml" to 1.0, "mls" to 1.0, "millilitre" to 1.0, "millilitres" to 1.0, "cl" to 10.0,
        "l" to 1000.0, "litre" to 1000.0, "litres" to 1000.0, "liter" to 1000.0, "liters" to 1000.0,
        "pint" to PINT, "pints" to PINT,
    )
    private val poured = setOf("ml", "mls", "millilitre", "millilitres", "cl", "l", "litre", "litres", "liter", "liters", "pint", "pints")

    private fun weighing(number: Double, unit: String) = SaidAmount(grams = rounded(number * gramsOrMillilitres.getValue(unit)), isPoured = unit in poured)

    private val tasted = mapOf("bite" to 15.0, "mouthful" to 20.0, "forkful" to 15.0, "sip" to 20.0, "gulp" to 30.0, "nibble" to 5.0, "taste" to 10.0)

    private val unitsBySpelling: Map<String, String> = buildMap {
        fun unit(name: String, vararg others: String) {
            put(name, name)
            others.forEach { put(it, name) }
        }
        unit("teaspoon", "teaspoons", "tsp", "tsps", "teaspoonful", "smear", "scraping", "scrape", "lick")
        unit("dessertspoon", "dessertspoons", "dsp")
        unit("tablespoon", "tablespoons", "tbsp", "tbsps", "tbs", "tablespoonful")
        unit("spoon", "spoons", "spoonful", "spoonfuls")
        unit("handful", "handfuls", "fistful")
        unit("splash", "splashes", "dash")
        unit("tin", "tins", "can", "cans")
        unit("pack", "packs", "packet", "packets", "pkt", "bag", "bags", "sachet", "sachets", "pouch", "pouches", "box", "boxes", "tube", "tubes", "envelope", "envelopes")
        unit("pot", "pots", "tub", "tubs", "punnet", "punnets")
        unit("portion", "portions", "serving", "servings", "helping", "helpings", "plate", "plates", "plateful", "bunch", "bunches", "pile", "heap")
        listOf(
            "slice", "rasher", "piece", "chunk", "ladle", "cup", "mug", "glass", "drizzle", "bowl", "jar", "bottle", "carton", "bar", "scoop", "knob", "pinch",
            "jug", "clove", "stick", "square", "ball", "wedge", "nest", "spear", "floret", "head", "cob", "measure", "shot", "cube", "segment", "finger",
            "fillet", "leaf", "flute", "sheet", "bulb", "block",
        ).forEach { unit(it, if (it.endsWith("s") || it.endsWith("ch")) "${it}es" else "${it}s") }
        unit("stick", "stalk", "stalks")
        unit("bowl", "bowlful")
        unit("slice", "round", "rounds")
        unit("tablespoon", "dollop", "dollops", "blob", "blobs", "squirt", "squirts", "squeeze", "squeezes", "glug", "glugs")
        unit("sprinkle", "sprinkling")
        unit("leaf", "leaves")
        unit("knob", "pat", "pats")
    }

    private val sizes = mapOf(
        "small" to "small", "little" to "small", "mini" to "mini", "medium" to "medium", "large" to "large", "big" to "large", "thin" to "thin", "thick" to "thick",
        "xl" to EXTRA_LARGE, "tall" to "large",
        "heaped" to "heaped", "heaping" to "heaped", "rounded" to "heaped", "generous" to "large", "level" to "level", "scant" to "level",
        "huge" to EXTRA_LARGE, "massive" to EXTRA_LARGE, "enormous" to EXTRA_LARGE, "tiny" to "small", "wee" to "small",
    )
    private val sizesSaidLast = setOf("small", "medium", "large", "big", "xl", "huge", "massive", "enormous", "tiny")

    fun isSize(word: String): Boolean = word in sizes

    /** "Bottle of wine", "sharing bag of crisps" and "pizza" say how much there was, though without a number. */
    internal fun isAllOfIt(word: String): Boolean = word == "whole" || word == "pizza" || word == SHARING || unitsBySpelling[word] in soldIn

    private val halfChicken = Regex("^(?:an? )?(?:half|quarter)(?: an?)?(?: nando'?s)? chicken(?:(?: from| at)? nando'?s)?$")
    private val namesStartingWithNumber = Regex("^(half (fat|and half)|quarter pounder|7 ?ups?|five (guys|alive|spice)|three bean|\\d+ bean|a la)\\b.*")

    private val namesStartingWithMeasure = Regex(
        "^(pot (noodle|roast|pie|sticker)|cup ?a ?soup|cup cake|square (crisps|sausage)|glass noodle|big mac|mini (egg|roll|cheddar|babybel|milk)|thin crust|thick cut|bar snack|" +
            "finger (roll|sandwich|food)|fillet steak|cob salad|wedge salad|ball park|stick of rock).*",
    )

    private val namesStartingWithWhole = Regex("^whole (milk|grain|wheat|nut|earth|foods).*")
    private const val DRUNK_BY_THE_SHOT = "vodka|gin|rum|whisky|whiskey|tequila|brandy|cognac|bourbon|spirit|espresso|liqueur|cointreau|amaretto|sambuca|baileys|irish cream|jagermeister|limoncello|drambuie|schnapps"
    private val shots = Regex("^(double|single) ($DRUNK_BY_THE_SHOT).*")
    private val drinkBeforeShot = Regex("\\b($DRUNK_BY_THE_SHOT) (shots?)\\b")
    private val eggOmelette = Regex("^(?:an? )?($NUMBER|two|three|four)[- ]eggs? ${CommonNames.OMELETTE}\\b(.*)$")
    private val thousands = Regex("(?<=\\b[1-9]\\d{0,2}),(?=\\d{3}(?!\\d))")
    private val decimalComma = Regex("(?<=\\d),(?=\\d)")
    private val spaces = Regex("\\s+")
    private val listMarks = Regex("^\\s*(?:[-•*–]|\\d+[.)])\\s+")
    private val hardBreaks = Regex("[,;\\n]|\\s\\+\\s|\\s(?:then|plus|as well as|followed by)\\s")
    private val softBreaks = Regex("\\s(?:and|with|&|on)\\s")
    private val andAHalf = Regex("^a (half|quarter)\\b")
    private val joinsNextFood = setOf("and", "with", "on", "&")
    private val joiningWords = setOf("and", "with", "on", "in", "of", "then", "plus", "a", "an", "the", "some")
    private val introductions = Regex("^(?:(?:i|we)(?:'ve| have)? ?(?:(?:just|only|also|then|already) )?(?:had|ate|eaten|eat|drank|drunk|drink|shared)|(?:i'm|i am|we're|we are) (?:just )?(?:having|eating|drinking)|(?:just )?(?:had|having|ate|eaten|drank|drunk)|for (?:breakfast|lunch|dinner|tea|a snack)(?: i had)?|and|with|also|some|then|plus)\\s+")

    private val unitAndAHalfOf = Regex("\\b(?:an?|one|1) ([a-z]+) and a half of\\b")

    private val percentOf = Regex("\\b(\\d{1,2}) ?% of (?:an? |the |my |that )(?=\\w)")
    private val nothingEaten = Regex(
        "^(?:(?:i|we)(?:'ve| have)? )?(?:just )?(?:skipped|missed|(?:had |ate |eaten )?nothing(?! but)|(?:had )?no (?:breakfast|lunch|dinner|tea|food)$|(?:didn't|did not) (?:have|eat|drink)|(?:haven't|have not) (?:had|eaten)|(?:never|not) (?:had|ate|eaten))\\b.*",
    )

    /** "I skipped lunch" is no lunch. */
    fun saysNothingWasEaten(text: String): Boolean = nothingEaten.matches(tidy(text).trim())

    internal fun tidy(text: String): String =
        text.lowercase().replace('’', '\'').replace('×', 'x').replace("⁄", "/").replace(thousands, "").replace(decimalComma, ".")
            .replace(percentOf) { "${it.groupValues[1].toInt() / 100.0} " }.replace(unitAndAHalfOf) { match -> match.groupValues[1].let { if (it in gramsOrMillilitres || it in unitsBySpelling) "one and a half $it of" else match.value } }
            .replace(drinkBeforeShot, "$2 of $1")

    internal fun workedOut(text: String) = SaidSums.workedOut(tidy(text))

    fun read(text: String): List<Mention> =
        CookingWords.joined(SmallTalk.removedFrom(workedOut(text))).split(hardBreaks).map { it.replace(listMarks, "").replace(spaces, " ").trim(' ', '.', '!', '?', '-', '–', ':') }
            .let(::withWeightsBehindTheirFoods)
            .flatMap(::splitAtAmounts)
            .flatMap { phrase -> splitRun(withoutIntroduction(phrase)).mapIndexedNotNull { index, said -> mention(said, isRunOn = index > 0) } }

    /** "Chicken breast, 200 g" is one food. */
    private fun withWeightsBehindTheirFoods(phrases: List<String>): List<String> = phrases.fold(emptyList()) { before, phrase ->
        val hasNoWeightYet = before.lastOrNull()?.split(softBreaks)?.last()?.let(::food)?.amount?.isEmpty == true
        if (hasNoWeightYet && amountAlone(phrase)?.grams != null) before.dropLast(1) + "${before.last()} $phrase" else before + phrase
    }

    /** @return how much of something [text] says, if it doesn't say of what: "200 g" or "a glass of". Two wedges are potato wedges. */
    fun amountAlone(text: String): SaidAmount? {
        val said = workedOut(text).trim()
        val lastWord = said.substringAfterLast(' ')
        val isNameBegun = lastWord.length == 1 && !said.endsWith("half a") && !said.endsWith("of a")
        val saysHowMuch = said.any { it.isDigit() } || ' ' in said && !isNameBegun
        if (!saysHowMuch || CommonNames.likeliestKeys(listOf(lastWord)).isNotEmpty()) return null
        val (amount, rest) = leading("$said $ANY_FOOD")
        return amount.takeIf { rest == ANY_FOOD && !it.isEmpty }
    }

    /** @return what [text] says without how much of it, or null if that is all it says. */
    internal fun withoutAmount(text: String): String? = if (amountAlone(text) == null) leading(text).second else null

    /** @return the name of the food that [text] ends with. */
    internal fun lastFood(text: String): String? = lastFoodIn(text)?.name

    internal fun lastFoodIn(text: String): SaidFood? = read(text).lastOrNull()?.let { it.food(it.partCount - 1) }

    /** @return [text] with the unit at its end in full, as in "2 sl" or "200 m". */
    internal fun withUnitInFull(text: String): String? {
        val (number, begun) = tidy(text).replace(stuckTogether, "$1 $2").trim().let { it.substringBeforeLast(' ', "") to it.substringAfterLast(' ') }
        val before = if (number == "a" || number == "an") SaidAmount(1.0) else amountAlone(number)?.takeIf { it.unit == null && it.grams == null } ?: return null
        if (begun == "m") return "$number ml".takeIf { before.number != null && before.number >= FEWEST_BARE_GRAMS }
        return (gramsOrMillilitres.keys + unitsBySpelling.keys).firstOrNull { begun.length > 1 && it.startsWith(begun) }?.let { "$number $it" }
    }

    /** However many foods [text] could be. */
    fun readAsOneFood(text: String): SaidFood? = food(withoutIntroduction(SmallTalk.removedFrom(workedOut(text))))

    internal fun withNameAfterAmount(name: String, phrase: String): String? {
        val (amount, food) = leading(phrase)
        return if (amount.isEmpty || !phrase.endsWith(food)) null else "${phrase.removeSuffix(food)}$name $food"
    }

    /** Splits "two eggs two slices of toast" before the second amount, and "chicken 200g rice 150g" or "chicken 200g with rice" behind the first. */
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
            val countsWhatCameBefore = food.split(' ').all { it in unitsBySpelling || it in sizes }
            val isPartOfTheName = food.substringBefore(' ') in setOf("inch", "inches", "cm", "seed", "seeds", "grain", "pack")
            if (countsWhatCameBefore || isPartOfTheName) continue
            if (food.substringBefore(' ') in joinsNextFood && word !in setOf("a", "an")) {
                val whatCameBefore = words.take(index).joinToString(" ")
                val weighed = "${tail.removeSuffix(food)}$whatCameBefore".takeIf { first.isEmpty || amount.grams != null } ?: continue
                return listOf(weighed) + splitRun(food.substringAfter(' '))
            }
            if (amount.isEmpty || food.length < 2) continue
            val name = words.take(index).joinToString(" ")
            val amountText = tail.removeSuffix(food)
            if (first.isEmpty) {
                val startsWithCooking = CookingWords.isWay(name) || Condition.isOnly(words.take(index))
                val endsWithCooking = Condition.isOnly(food.split(' '))
                val amountsFollowFoods = amount.grams != null && !trailing(food).first.isEmpty
                if (startsWithCooking) return splitRun("$amountText$name $food")
                if (endsWithCooking) return listOf("$amountText$name $food")
                if (amountsFollowFoods) return listOf("$name $amountText".trim()) + splitRun(food)
            }
            return listOf(phrase.trim().removeSuffix(tail).trim()) + splitRun(tail)
        }
        return listOf(phrase)
    }

    internal fun startsWithAmount(phrase: String): Boolean = !leading(phrase).first.isEmpty && !andAHalf.containsMatchIn(phrase)

    internal fun countIn(phrase: String): Double = leading(phrase).first.number ?: 1.0

    private fun splitAtAmounts(phrase: String): List<String> {
        var from = 0
        val result = mutableListOf<String>()
        for (match in softBreaks.findAll(phrase)) {
            if (startsWithAmount(phrase.substring(match.range.last + 1).trim()) && phrase.substring(from, match.range.first).isNotBlank()) {
                result += phrase.substring(from, match.range.first)
                from = match.range.last + 1
            }
        }
        return result + phrase.substring(from)
    }

    private fun mention(phrase: String, isRunOn: Boolean): Mention? {
        val clean = withoutIntroduction(phrase)
        if (food(clean) == null) return null
        val joins = softBreaks.findAll(clean).map { it.value }.toList()
        return Mention(parts = if (joins.isEmpty()) listOf(clean) else clean.split(softBreaks), joins, isRunOn)
    }

    internal fun withoutIntroduction(phrase: String): String =
        generateSequence(phrase.trim()) { it.replace(introductions, "").trim() }.zipWithNext().first { (a, b) -> a == b }.first

    internal fun food(phrase: String): SaidFood? {
        val text = phrase.replace(spaces, " ").trim()
        val (cooking, rest) = CookingWords.split(text) ?: return plainFood(text)?.let { it.copy(name = CommonNames.withPlaceFirst(it.name)) }
        return plainFood(rest)?.copy(cooking = cooking.takeIf { it != SaidCooking() }, nameWithCooking = plainFood(text)?.name)
    }

    private fun plainFood(text: String): SaidFood? {
        if (text.none { it.isLetter() } || text in joiningWords) return null
        eggOmelette.matchEntire(text)?.let { match ->
            val (eggs, name, rest) = match.destructured
            return SaidFood("$name$rest".trim(), SaidAmount(1.0, size = Amounts.format(numberWords[eggs] ?: number(eggs) ?: 2.0)))
        }
        if (amountAlone(text) != null) return null
        val (first, rest) = leading(text)
        if (rest.isEmpty()) return SaidFood(text)
        if (!first.isEmpty) return sizeAtTheEnd(rest)?.takeIf { first.size == null && first.grams == null }?.let { (size, food) -> SaidFood(food, first.copy(size = size)) } ?: SaidFood(rest, first)
        val (last, before) = trailing(text)
        return if (!last.isEmpty && before.length >= 2) SaidFood(before, last) else SaidFood(text)
    }

    private val stuckTogether = Regex("^($NUMBER)([a-z]+)\\b")
    private val timesSign = Regex("^($NUMBER) ?x(?: |(?=\\d))")
    private val weightOfOne = Regex("^($NUMBER|half) ?([a-z]+) (.+)$")

    /** @return the amount that [text] starts with, and what follows it. */
    private fun leading(text: String): Pair<SaidAmount, String> {
        val nothing = SaidAmount() to text
        if (namesStartingWithNumber.matches(text) || halfChicken.matches(text)) return nothing
        text.removePrefix("a ").let { if (it != text && namesStartingWithNumber.matches(it)) return SaidAmount(1.0) to it }
        var words = text.replace(stuckTogether, "$1 $2").replace(timesSign, "$1 ").split(' ')
        val (number, used) = numberAt(words)
        val isFew = "few" in words.take(used)
        words = CoffeeShop.withSizeFirst(words.drop(used), sizes.keys)
        if (words.take(2) == listOf("extra", "large")) words = listOf("xl") + words.drop(2)
        if (words.isEmpty()) return nothing
        val hasNumber = used > 0
        if (number != null) weightOfOne.matchEntire(words.joinToString(" "))?.let { match ->
            val (each, unit, rest) = match.destructured
            if (unit !in gramsOrMillilitres) return@let
            return weighing(number * (number(each) ?: 0.5), unit) to withoutOf(withoutContainer(rest))
        }
        val next = words.first()
        if (next in gramsOrMillilitres && (hasNumber || words.getOrNull(1) == "of")) {
            val rest = withoutContainer(withoutOf(words.drop(1)))
            val count = number ?: fewestOf(next)
            val amount = weighing(count, next)
            return if (rest.isEmpty()) nothing else (if (next.startsWith("pint")) amount.copy(number = count, unit = "pint") else amount) to rest
        }
        tasted[FoodRanker.singular(next)]?.takeIf { words.getOrNull(1) == "of" }?.let { grams ->
            return withoutOf(words.drop(1)).let { food -> if (food.isEmpty()) nothing else SaidAmount(grams = (number ?: fewestOf(next)) * grams) to food }
        }
        if (next == "fl" && words.getOrNull(1) in setOf("oz", "ounce", "ounces")) return SaidAmount(grams = rounded((number ?: 1.0) * 28.4), isPoured = true) to withoutOf(words.drop(2))
        val isAmount = words.first().firstOrNull()?.isLetter() == true
        val name = words.joinToString(" ")
        if (!isAmount) return if (number != null && namesStartingWithNumber.matches(name)) SaidAmount(number) to name else nothing

        if (namesStartingWithMeasure.matches(name)) return (if (number == null) SaidAmount() else SaidAmount(number)) to name
        var size = when {
            words.size < 2 -> null
            shots.matches(name) || next == "whole" && !namesStartingWithWhole.matches(name) -> next
            else -> CoffeeShop.cupSize(next, words.drop(1)) ?: sizes[next]
        }
        if (size != null) words = words.drop(1)
        if (words.first() == "dessert" && words.getOrNull(1) == "spoon") words = listOf("dessertspoon") + words.drop(2)
        if (words.first() == "serving" && words.getOrNull(1) in setOf("spoon", "spoons", "spoonfuls")) {
            size = "large"
            words = words.drop(1)
        }
        if (words.first() == SHARING && unitsBySpelling[words.getOrNull(1)] == "pack") {
            size = SHARING
            words = words.drop(1)
        }
        val unit = unitsBySpelling[words.first()].takeUnless { namesStartingWithMeasure.matches(words.joinToString(" ")) }
        val of = words.getOrNull(1) == "of"
        if (unit != null && words.size > 1 && (hasNumber || size != null || of)) {
            val rest = withoutOf(words.drop(1))
            return if (rest.isEmpty()) nothing else SaidAmount(number ?: fewestOf(words.first()), unit, size) to rest
        }
        val isCountOfPieces = number != null && of && words.size > 2
        if (isCountOfPieces) return SaidAmount(number, FoodRanker.singular(words.first()), size) to withoutOf(words.drop(1))
        return if (number == null && size == null) nothing else SaidAmount(number, size = size, isFew = isFew) to words.joinToString(" ")
    }

    /** "Glasses of wine" are two at least. */
    private fun fewestOf(unit: String): Double = if (unit == FoodRanker.singular(unit)) 1.0 else 2.0

    private val brackets = Regex("[()]")
    private val dashBeforeAmount = Regex("\\s[-–:=]\\s?(?=\\S+$|\\S+ \\S+$)")
    private val amountAtEnd = Regex("^(.*?[a-z%].*?) (x ?)?($NUMBER(?:/\\d+)?[½¼¾⅓⅔]?|[½¼¾⅓⅔]|a|an|one|two|three|four|five|six|(?:half|quarter)(?: (?:of )?an?)?)( ?[a-z]+)?( [a-z]+)?$")

    /** @return the amount that [text] ends with, as in "chicken breast 200g", "toast (2 slices)" or "eggs x2", and what stands before it. */
    private fun trailing(text: String): Pair<SaidAmount, String> {
        val nothing = SaidAmount() to text
        val tidy = text.replace(brackets, " ").replace(dashBeforeAmount, " ").replace(spaces, " ").trim()
        val match = amountAtEnd.matchEntire(tidy) ?: return sizeAtTheEnd(tidy)?.let { (size, food) -> SaidAmount(size = size) to food } ?: sizedUnitAtTheEnd(tidy) ?: nothing
        val (food, times, digits, first, second) = match.destructured
        val number = numberWords[digits.substringBefore(' ')] ?: Amounts.parse(digits) ?: return nothing
        val words = listOf(first, second).map { it.trim() }.filter { it.isNotEmpty() }
        val size = words.firstNotNullOfOrNull { sizes[it] }
        val rest = words.filter { it !in sizes }
        val exact = rest.singleOrNull()?.takeIf { it in gramsOrMillilitres }
        val isWeight = number >= FEWEST_BARE_GRAMS && number != HEINZ_57
        val isCount = digits.first().isDigit() && number <= MOST_BARE_PIECES
        return when {
            exact != null && size == null -> weighing(number, exact) to food
            size == null && rest.size == 2 && rest[0] in gramsOrMillilitres && rest[1] in unitsBySpelling -> weighing(number, rest[0]) to food
            rest.size == 1 && rest.single() in unitsBySpelling -> SaidAmount(number, unitsBySpelling[rest.single()], size) to food
            rest.isEmpty() && (times.isNotEmpty() || size != null) -> SaidAmount(number, size = size) to food
            rest.isEmpty() && isWeight -> SaidAmount(grams = number) to food
            rest.isEmpty() && isCount -> SaidAmount(number) to food
            else -> nothing
        }
    }

    /** "Fries large" and "latte grande". */
    private fun sizeAtTheEnd(text: String): Pair<String, String>? {
        val (food, word) = text.substringBeforeLast(' ', "") to text.substringAfterLast(' ')
        if (food.length < 2) return null
        if (word == "large" && food.endsWith(" extra")) return EXTRA_LARGE to food.removeSuffix(" extra")
        val size = CoffeeShop.cupSize(word, food.split(' ')) ?: word.takeIf { it in sizesSaidLast }?.let(sizes::get) ?: return null
        return size to food
    }

    /** "Peas small portion". */
    private fun sizedUnitAtTheEnd(text: String): Pair<SaidAmount, String>? {
        val unit = unitsBySpelling[text.substringAfterLast(' ')] ?: return null
        val (size, food) = sizeAtTheEnd(text.substringBeforeLast(' ')) ?: return null
        return SaidAmount(1.0, unit, size) to food
    }

    /** "Black pudding slice" is one slice of black pudding, for whoever knows that it isn't called so. */
    fun withUnitInFront(said: SaidFood): SaidFood? {
        val (food, word) = said.name.substringBeforeLast(' ', "") to said.name.substringAfterLast(' ')
        val unit = unitsBySpelling[word]?.takeIf { it in saidBehind } ?: return null
        if (food.isEmpty() || said.amount.unit != null || said.amount.grams != null) return null
        return said.copy(name = food, amount = said.amount.copy(number = said.amount.number ?: fewestOf(word), unit = unit))
    }

    private val leftOut = Regex("^(.{3,}?),? (?:with(?: no|out)(?: any)?|no|minus|hold the) (?!added\\b)(.+)$")
    private val barelyCounts = Regex("^(?:(?:added |extra )?(?:salt|pepper|vinegar|ice|lemon|lettuce|onions?|gherkins?|pickles?|sugar|sweeteners?)(?: or | and |, )?)+$")

    /** @return the food in "burger without cheese", and whether that is as good as the one with it. */
    fun withWhatIsLeftOut(name: String): Pair<String, Boolean>? = leftOut.matchEntire(name)?.let { it.groupValues[1] to barelyCounts.matches(it.groupValues[2]) }

    private val fractions = Regex("[½¼¾⅓⅔]|[1-9]/[2-9]")

    /** @return the number that [words] start with, such as "1 1/2", "half a dozen" or "a couple of", and how many of them it took. */
    internal fun numberAt(words: List<String>): Pair<Double?, Int> {
        val first = words.first()
        val second = words.getOrNull(1)
        val articleBelongsToNumber = first == "a" && second in setOf("couple", "few", "half", "quarter", "third", "dozen") ||
            first == "another" && second != null && (second in numberWords || number(second) != null)
        val start = if (articleBelongsToNumber) 1 else 0
        val word = words[start]
        if (word == "half" && words.drop(start + 1).take(2) == listOf("a", "dozen")) return 6.0 to start + 3
        if (word in setOf("three", "3") && words.getOrNull(start + 1) in setOf("quarter", "quarters")) return 0.75 to skipOfAndArticle(words, start + 2)
        if (word in setOf("two", "2") && words.getOrNull(start + 1) == "thirds") return 2.0 / 3 to skipOfAndArticle(words, start + 2)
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
        return total to if (word in setOf("half", "quarter", "third", "couple", "few", "dozen") || total < 1) skipOfAndArticle(words, used) else used
    }

    private fun skipOfAndArticle(words: List<String>, from: Int): Int {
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

    private val soldIn = setOf("tin", "bottle", "pack", "pot", "jar", "carton")
    private val saidBehind = soldIn + setOf("slice", "rasher", "glass", "portion")

    /** Leaves "fillet steak" and "cup mushrooms" as they are. */
    private fun withoutContainer(rest: String): String {
        val unit = unitsBySpelling[rest.substringBefore(' ')] ?: return rest
        val food = rest.substringAfter(' ', missingDelimiterValue = "")
        return if (food.startsWith("of ") || unit in soldIn && food.isNotEmpty() && !namesStartingWithMeasure.matches(rest)) withoutOf(food) else rest
    }

    private fun withoutOf(text: String): String = withoutOf(text.split(' '))

    private fun withoutOf(words: List<String>): String = words.dropWhile { it == "of" || it == "the" }.joinToString(" ")
}
