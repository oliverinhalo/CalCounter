package app.calcounter.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class Recipe(val name: String, val servings: Double, val ingredients: List<String>, @SerialName("kcalPerServing") val statedKcalPerServing: Double?)

object RecipePageParser {
    private val number = Regex("\\d+(?:[.,]\\d+)?")
    private val servings = 1.0..100.0

    fun parse(page: WebPage): Recipe? {
        val node = page.structuredData().filter { it.isType("Recipe") }.maxByOrNull { it.strings("recipeIngredient").size } ?: return null
        val ingredients = node.strings("recipeIngredient").map(HtmlText::plain).filter { line -> line.any(Char::isLetter) }
        if (ingredients.size < 2) return null
        val name = HtmlText.plain(node.string("name") ?: page.title.orEmpty()).replace(Regex("(?i)\\s+recipe$"), "")
        val yields = node.strings("recipeYield").firstNotNullOfOrNull { text -> number.find(text)?.value?.let(Amounts::parse) }
        return Recipe(name, yields?.coerceIn(servings) ?: 1.0, ingredients, node.kcal())
    }

    private fun JsonObject.kcal(): Double? {
        val text = (this["nutrition"] as? JsonObject)?.string("calories")?.lowercase() ?: return null
        val value = number.find(text)?.value?.let(Amounts::parse)?.takeIf { it > 0 } ?: return null
        return if ("kj" in text && "cal" !in text) value / Nutrients.KJ_PER_KCAL else value
    }
}

object RecipeTextParser {
    private val serves = Regex("^(?:serves|makes|servings|yield|portions)\\b:?\\D{0,12}(\\d+)|^(\\d+) (?:servings|portions)\\b", RegexOption.IGNORE_CASE)
    internal val method = Regex("^(?:method|directions|instructions|preparation|steps|how to make)\\b.{0,20}$", RegexOption.IGNORE_CASE)
    internal val heading = Regex("^ingredients\\b.{0,20}$|^for the [^\\d]*$|^to (?:serve|garnish|finish|decorate)$|.*:$", RegexOption.IGNORE_CASE)
    private const val LINK = "://"
    private val commas = Regex("\\s*[;,]\\s*(?=(?:about |half |a |an )?[\\d½¼¾⅓⅔]|half |an? )")

    fun looksLikeRecipe(text: String): Boolean = text.lines().map(HtmlText::plain).any { serves.containsMatchIn(it) || method.matches(it) || it.startsWith("ingredients", ignoreCase = true) }

    fun parse(text: String): Recipe? {
        val lines = text.lines().map(HtmlText::plain).filter { it.isNotEmpty() && LINK !in it }
        if (lines.size == 1) return lines[0].split(commas).takeIf { it.size > 1 }?.let { Recipe("", 1.0, it, null) }
        val list = lines.takeWhile { !method.matches(it) }.filter { !serves.containsMatchIn(it) && !heading.matches(it) && it.any(Char::isLetter) }
        val name = list.firstOrNull()?.takeIf { list.size > 2 && !hasAmount(it) }
        val ingredients = if (name == null) list else list.drop(1)
        val servings = lines.firstNotNullOfOrNull { line -> serves.find(line)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() } }?.toDoubleOrNull()
        val mayDescribeThePage = LINK in text
        val certainIngredients = if (mayDescribeThePage) ingredients.count(::hasAmount) else ingredients.size
        return Recipe(name.orEmpty(), servings?.coerceIn(1.0, 100.0) ?: 1.0, ingredients, null).takeIf { certainIngredients > 1 }
    }

    internal fun hasAmount(line: String): Boolean = IngredientText.read(line)?.said?.amount?.isEmpty == false
}

internal object HtmlText {
    private val tags = Regex("<[^>]+>")
    private val entity = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z0-9]+);")
    private val spaces = Regex("\\s+")
    private val named = mapOf(
        "amp" to "&", "nbsp" to " ", "quot" to "\"", "apos" to "'", "lt" to "<", "gt" to ">", "frac12" to "½", "frac14" to "¼", "frac34" to "¾", "frac13" to "⅓", "frac23" to "⅔",
        "ndash" to "–", "mdash" to "—", "rsquo" to "’", "lsquo" to "‘", "times" to "×", "eacute" to "é", "egrave" to "è", "ecirc" to "ê", "agrave" to "à", "ccedil" to "ç", "ntilde" to "ñ",
        "deg" to "°", "hellip" to "…",
    )

    fun plain(html: String): String =
        html.replace(tags, " ").replace(entity) { match -> character(match.groupValues[1]) ?: match.value }.replace(spaces, " ").trim()

    private fun character(code: String): String? {
        if (!code.startsWith("#")) return named[code]
        val point = if (code[1] in "xX") code.drop(2).toIntOrNull(16) else code.drop(1).toIntOrNull()
        return point?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) }
    }
}

data class Ingredient(val said: SaidFood, val namesMostExactFirst: List<String>, val isReadyCooked: Boolean = false) {
    val hasEnergyWorthCounting: Boolean get() = !said.amount.isEmpty && said.amount.unit !in IngredientText.traces && !IngredientText.isFlavouring(said.name)
}

object IngredientText {
    private const val NUMBER = "\\d+(?:\\.\\d+)?"
    private const val FIGURE = "(?:$NUMBER ?[½¼¾⅓⅔]?|[½¼¾⅓⅔])"
    private const val METRIC = "$NUMBER ?(?:kg|g|ml|cl|l|litres?|grams?)"
    private const val WEIGHT = "$NUMBER ?(?:kg|g|ml|cl|l|litres?|grams?|oz|ounces?|lbs?|pounds?)"
    private const val CONTAINER = "(?:tins?|cans?|packs?|packets?|packages?|jars?|cartons?|pots?|tubs?|bags?|bottles?|blocks?|pouch(?:es)?|tubes?|sachets?|box(?:es)?|punnets?)"

    private val spaces = Regex("\\s+")
    private val listMark = Regex("^[•*\\-–▢☐]\\s*")
    private val brackets = Regex("\\(([^)]*)\\)?")
    private val remarks = Regex("\\([^)\\d]*\\)?")
    private val metricWeight = Regex("(?<![\\w.])($NUMBER) ?(kg|g|ml|cl|l)\\b(?! ?/)")
    private val imperialWeight = Regex("(?<![\\w./])((?:\\d+ )?\\d/\\d|$FIGURE) ?(?:fl ?)?(oz|ounces?|lbs?|pounds?)\\b")
    private val eitherUnit = Regex("^((?:(?:\\d+ )?\\d/\\d|[^/]*\\d[^/ ]*) ?[a-z]+) ?/ ?((?:(?:\\d+ )?\\d/\\d|$FIGURE) ?(?:fl ?oz|[a-z]+)(?: \\d+ ?oz)?)\\b")
    private val isMetric = Regex("^(?:about )?$METRIC$")
    private val range = Regex("($FIGURE) ?(?:-|–|—|to|or) ?($FIGURE)(?=[ a-z])")
    private val hyphenBeforeUnit = Regex("(?<=\\d)-(?=(?:ounces?|oz|pounds?|lb|grams?|g|kg|ml|inch|cm)\\b)")
    private val countedPacks = Regex("^($NUMBER) (?=$WEIGHT\\b)")
    private val pack = Regex("^($NUMBER x $WEIGHT|$WEIGHT|$NUMBER x) $CONTAINER (?:of )?")
    private val loaf = Regex("^((?:$FIGURE|an?|half an?) (?:small |large )?loa(?:f|ves)) (?!of |tin|cake)")
    private val sizeBehindCount = Regex("^\\d+ \\(")
    private val weightAtEnd = Regex("(?:,|\\b(?:weighing|about|approx\\.?|approximately|around|roughly)) (?:(?:weighing|about|approx\\.?|approximately|around|roughly) )*($WEIGHT(?: each)?)(?: (?:in )?total)?(?: weight)?$")
    private val amountAfterName = Regex("^([a-z][^,\\d]*), (?!\\d+ ?(?:cm|mm|inch|%))((?:\\d|[½¼¾⅓⅔])[^,]*)(,.*)?$")
    private val asides = Regex(
        "(?:\\s|^)(?:plus|for (?!example)|to (?:serve|taste|garnish|decorate|finish|cover|glaze|drizzle|sprinkle)|optional|such as|like|preferably|depending|(?:mixed|dissolved|blended|whisked|slaked) (?:to a paste )?(?:with|in|into) (?=[^,]*\\bwater)|if (?:you|using|needed|necessary)|cut (?:into|in)|" +
            "at room temperature|from (?:a|the)|with (?:skin|the|their)|as needed|we used|i used|e\\.?g\\.?)\\b.*$",
    )
    private val citrus = Regex("(?:finely grated )?(zest|juice|zest and juice|juice and zest|zest & juice|grated zest|grated zest and juice)(?: of)? ($FIGURE|half|an?|one|two)?(?: ?a)? ?(?:large |small |unwaxed )*(lemon|lime|orange)s?\\b.*")
    private val citrusAfter = Regex("($FIGURE|half|an?|one|two)(?: a)? ?(?:large |small |unwaxed )*(lemon|lime|orange)s?,? (?:finely grated )?(zest|juice|zest and juice|juice and zest|zest & juice|juiced?|zested)(?: only)?")
    private val wholeCitrus = Regex("($FIGURE|half|an?|one|two)(?: a)? ?(?:large |small |unwaxed )*(lemon|lime)s?(?:,.*)?")
    private val juices = mapOf("lemon" to 35.0, "lime" to 25.0, "orange" to 80.0)
    private val gingerThumb = Regex("(?:an? |$NUMBER )?(?:large |small )?thumb(?:nail)?[- ]?(?:sized?|length)? (?:piece |knob |chunk |lump )?(?:of )?(.+)")
    private val gingerLength = Regex("(?:an? )?($NUMBER) ?(?:cm|inch|in)[- ]?(?:long )?(?:piece|knob|chunk|lump)s? (?:of )?(.+)")
    private val bundle = Regex("^($FIGURE|an?|a few|few|half an?)? ?(small|large|good|big)? ?(bunch|bunches|sprigs?|stems?) (?:of )?(.+)$")

    private val fillers = setOf(
        "fresh", "freshly", "good", "quality", "good-quality", "ripe", "organic", "free-range", "free", "range", "finely", "roughly", "thinly", "coarsely", "thickly", "very", "well",
        "lightly", "cold", "warm", "hot", "boiling", "unwaxed", "heaped", "level", "scant", "generous", "your", "favourite", "of", "about", "approx", "approximately", "large", "small",
        "medium", "medium-sized", "bite-sized", "leftover", "homemade", "shop-bought", "ready-made", "best", "ice-cold", "whole", "firm", "each",
    )
    private val preparations = setOf(
        "chopped", "sliced", "diced", "grated", "crushed", "peeled", "minced", "shredded", "cubed", "trimmed", "halved", "quartered", "deseeded", "cored", "drained", "rinsed", "melted",
        "softened", "beaten", "torn", "crumbled", "squeezed", "washed", "zested", "cut", "pitted", "stoned", "picked", "bashed", "sifted", "flaked", "toasted", "defrosted", "thawed",
        "skinless", "boneless", "skin-on", "bone-in", "skinned", "boned", "separated", "unsalted", "salted", "mild", "strong", "extra", "mature", "leaves", "leaf", "florets", "stalks", "mashed",
    )

    private val flavourings = Regex(
        "^(?:(?:just|freshly|boiling|boiled|just-boiled|cold|ice-cold|iced|warm|lukewarm|tepid|hot|tap|pasta|cooking) )*water$|\\b(?:ice|ice cubes|zest|parsley|coriander|basil|thyme|rosemary|mint|dill|chives?|tarragon|chervil|sage|oregano|marjoram|(?:bay|lime) lea(?:f|ves)|lemongrass|(?:vanilla|almond) (?:extract|essence)|" +
            "vanilla pods?|curry leaves|cinnamon sticks?|star anise|food colouring|cilantro|saffron|(?:cardamom|cardamon) pods?|peppercorns?|allspice berries|" +
            "(?:chill?i|red pepper) flakes|crushed chill?ies|dried chill?ies)(?: leaves| leaf| sprigs?| stalks?)?$",
    )
    val traces = setOf("pinch", "dash")

    private const val GRAMS_IN_AN_OUNCE = 28.35
    private const val GRAMS_IN_A_POUND = 453.6

    fun isFlavouring(name: String): Boolean = flavourings.containsMatchIn(name)

    private val tinned = Regex("\\b(?:tins?|(?<!you |we |i )cans?|tinned|canned)\\b")
    private val tin = Regex("\\b(?:tins?|(?<!you |we |i )cans?)\\b")
    /** Rice and lentils in them are cooked. */
    private val pouch = Regex("\\bpouch(?:es)?\\b")
    private val soldByThePint = Regex("(?:tomato(?:es)?|berr(?:y|ies))$")
    private const val DRY_PINT = 300.0

    private val fryingFat = Regex("\\b(?:oil|ghee|lard|dripping)$")

    fun of(said: SaidFood) = Ingredient(said, names(said.name))

    fun read(line: String): Ingredient? {
        val tidy = MealText.tidy(HtmlText.plain(line)).replace(listMark, "").replace(hyphenBeforeUnit, " ")
        val inBrackets = brackets.findAll(tidy).map { it.groupValues[1] }.toList()
        var text = tidy.replace(brackets, " ").replace(spaces, " ").trim()
        fruitOrPiece(text)?.let { return it }
        text = withOneUnit(text)
        text = range.replace(text) { match -> average(match.groupValues[1], match.groupValues[2]) ?: match.value }
        val atEnd = weightAtEnd.find(text)
        text = (if (atEnd == null) text else text.removeRange(atEnd.range)).replace(amountAfterName, "$2 $1$3")
        text = withoutPreparation(text.replace(asides, "")).replace(loaf, "$1 of ")
        text = text.replace(countedPacks, "$1 x ").replace(pack) { match -> match.groupValues[1].removeSuffix(" x") + " " + (if (match.groupValues[1].endsWith(" x")) match.value.substringAfter("x ") else "") }
        val said = MealText.food(text.trim()) ?: return null
        val besides = inBrackets + listOfNotNull(atEnd?.groupValues?.get(1))
        val weight = if (said.amount.grams == null) weightAmong(besides, isBehindCount = sizeBehindCount.containsMatchIn(tidy)) else null
        val withoutRemarks = tidy.replace(remarks, " ")
        IngredientWeights.ofWholeBird(said, weight?.of(said.amount.number ?: 1.0), isCalledWhole = "whole" in tidy)?.let { grams -> return Ingredient(SaidFood(said.name, SaidAmount(grams = grams)), listOf("whole ${said.name}") + names(said.name)) }
        return Ingredient(SaidFood(said.name, amount(said, weight, withoutRemarks)), names(said.name, tidy), tinned.containsMatchIn(withoutRemarks) || pouch.containsMatchIn(withoutRemarks))
    }

    private data class PrintedWeight(val grams: Double, val isOfEach: Boolean, val isDrained: Boolean) {
        fun of(count: Double) = if (isOfEach) grams * count else grams
    }

    private fun amount(said: SaidFood, weight: PrintedWeight?, line: String): SaidAmount {
        val (name, amount) = said
        val count = amount.number ?: 1.0
        val isWeighed = weight != null || amount.grams != null
        val isInTins = tin.containsMatchIn(line) && (amount.unit == "tin" || isWeighed) || tinned.containsMatchIn(line) && amount.grams?.let(IngredientWeights::isWeightOfWholeTins) == true
        val grams = when {
            isInTins && weight?.isDrained != true && "dried" !in name -> IngredientWeights.ofTins(name, count, weight?.grams ?: amount.grams, weight?.isOfEach == true)
            weight != null -> weight.of(count)
            amount.unit == "cup" -> IngredientWeights.ofCup(name)?.times(count)
            amount.unit == "jar" -> IngredientWeights.ofJar(name)?.times(count)
            amount.unit == "carton" -> IngredientWeights.ofCarton(name)?.times(count)
            amount.unit == "pack" -> IngredientWeights.ofPacket(name)?.times(count)
            amount.unit == "pint" && soldByThePint.containsMatchIn(name) -> count * DRY_PINT
            else -> null
        }
        val isFatForFrying = amount.isEmpty && fryingFat.containsMatchIn(name)
        return if (grams != null) SaidAmount(grams = grams) else if (isFatForFrying) SaidAmount(1.0, "tablespoon") else amount
    }

    /** "100ml/3½fl oz milk" as "100ml milk". */
    private fun withOneUnit(text: String): String {
        val once = eitherUnit.replace(text) { match -> match.groupValues.drop(1).map { it.trim() }.let { (a, b) -> if (isMetric.matches(b) && !isMetric.matches(a)) b else a } }
        return if (once == text) text else withOneUnit(once)
    }

    private fun fruitOrPiece(text: String): Ingredient? {
        val (what, count, fruit) = citrus.matchEntire(text)?.destructured
            ?: citrusAfter.matchEntire(text)?.let { it.groupValues }?.let { (_, count, fruit, what) -> citrus.matchEntire("juice of $count $fruit")?.destructured?.takeIf { "juice" in what } ?: return left("$fruit zest") }
            ?: wholeCitrus.matchEntire(text)?.let { it.groupValues }?.let { (_, count, fruit) -> citrus.matchEntire("juice of $count $fruit")?.destructured }
            ?: return piece(text)
        if ("juice" !in what) return left("$fruit zest")
        return weighed("$fruit juice", (numeric(count) ?: 1.0) * juices.getValue(fruit))
    }

    private fun piece(text: String): Ingredient? {
        gingerThumb.matchEntire(text)?.let { return weighed(withoutPreparation(it.groupValues[1]), 15.0) }
        gingerLength.matchEntire(text)?.let { match -> return weighed(withoutPreparation(match.groupValues[2]), (match.groupValues[1].toDoubleOrNull() ?: 1.0) * 5) }
        val (count, size, unit, name) = bundle.matchEntire(text)?.destructured ?: return null
        val each = if (unit.startsWith("bunch")) IngredientWeights.ofBunch(name, size) else 1.0
        return weighed(withoutPreparation(name), (if (count.endsWith("few")) 3.0 else numeric(count) ?: 1.0) * each)
    }

    private fun weighed(name: String, grams: Double) =
        Ingredient(SaidFood(name, SaidAmount(grams = grams)), names(name))

    private fun left(name: String) = Ingredient(SaidFood(name), listOf(name))

    private fun withoutPreparation(text: String): String {
        val parts = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val naming = parts.indexOfFirst { part -> (MealText.food(part)?.name ?: "").split(' ').any { it.any(Char::isLetter) && it !in fillers && it !in preparations } }
        return if (naming < 0) text.trim() else parts.take(naming + 1).joinToString(" ")
    }

    private fun weightAmong(texts: List<String>, isBehindCount: Boolean): PrintedWeight? {
        fun by(grams: (String) -> Double?) = texts.firstNotNullOfOrNull { text -> grams(text)?.let { PrintedWeight(it, isBehindCount || "each" in text, "drained" in text) } }
        return by(::metricGrams) ?: by(::imperialGrams)
    }

    private fun metricGrams(text: String): Double? {
        val (value, unit) = metricWeight.find(text)?.destructured ?: return null
        return value.toDouble() * when (unit) { "kg", "l" -> 1000.0; "cl" -> 10.0; else -> 1.0 }
    }

    private fun imperialGrams(text: String): Double? {
        val (value, unit) = imperialWeight.find(text)?.destructured ?: return null
        return Amounts.parse(value)?.times(if (unit.startsWith("o")) GRAMS_IN_AN_OUNCE else GRAMS_IN_A_POUND)
    }

    private fun average(from: String, to: String): String? {
        val low = Amounts.parse(from) ?: return null
        val high = Amounts.parse(to) ?: return null
        return if (high > low) Amounts.format((low + high) / 2) else null
    }

    private fun numeric(word: String): Double? = when (word) {
        "" -> null
        "a", "an", "one" -> 1.0
        "two" -> 2.0
        "half", "half a", "half an" -> 0.5
        else -> Amounts.parse(word)
    }

    private val chickenThighs = Regex("\\bchicken thighs?\\b")
    private val withoutSkin = Regex("\\b(?:skinless|boneless|fillets?|skinned|skin (?:removed|off)|without skin)\\b")
    private val withSkin = Regex("\\b(?:skin[- ]on|bone[- ]in|with (?:the )?skin)\\b")

    private val beefMince = Regex("\\b(?:beef mince|minced beef|ground beef)\\b")
    private val percentage = Regex("(\\d{1,2}) ?%( lean)?")
    private const val FATTIEST_LEAN_MINCE = 8
    private const val LEANEST_STANDARD_MINCE = 15

    private fun mince(line: String): String? {
        val (percent, lean) = percentage.find(line)?.destructured ?: return null
        val fat = if (lean.isEmpty()) percent.toInt() else 100 - percent.toInt()
        return if (fat <= FATTIEST_LEAN_MINCE) "lean beef mince" else if (fat >= LEANEST_STANDARD_MINCE) "standard beef mince" else "beef mince"
    }

    private fun names(name: String, line: String): List<String> {
        val inTin = tinned.containsMatchIn(line) && name.endsWith("tomatoes")
        val haveSkin = chickenThighs.containsMatchIn(name) && (withSkin.containsMatchIn(line) || !withoutSkin.containsMatchIn(line))
        return listOfNotNull("chopped tomatoes".takeIf { inTin }, "chicken thighs with skin".takeIf { haveSkin }, if (beefMince.containsMatchIn(name)) mince(line) else null) + names(name)
    }

    private fun names(name: String): List<String> {
        val alternatives = name.split(" or ").map { it.trim() }.filter { it.isNotEmpty() }
        val sharesLastWord = alternatives.size > 1 && ' ' !in alternatives[0]
        val inFull = if (sharesLastWord) listOf("${alternatives[0]} ${alternatives[1].substringAfterLast(' ')}") + alternatives else alternatives
        return inFull.flatMap { whole ->
            val plain = whole.withoutWords(fillers)
            val bare = plain.joinToString(" ").withoutWords(preparations)
            val itself = bare.takeWhile { it !in beforeWhatItComesIn }.ifEmpty { bare }
            val endings = (1..itself.size - 2).map { itself.drop(it) }
            (listOf(whole.split(' '), plain, bare, itself) + endings).map { it.joinToString(" ") }
        }.filter { it.isNotEmpty() }.distinct()
    }

    /** Tuna in oil is no oil. */
    private val beforeWhatItComesIn = setOf("in", "with")

    private fun String.withoutWords(unneeded: Set<String>): List<String> = split(' ').let { all -> all.filter { it !in unneeded }.ifEmpty { all } }
}
