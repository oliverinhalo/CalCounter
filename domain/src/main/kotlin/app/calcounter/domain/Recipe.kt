package app.calcounter.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * A recipe as a web page or a pasted text describes it.
 *
 * @property kcalPerServing what the page itself says, to compare with.
 */
@Serializable
data class Recipe(val name: String, val servings: Double, val ingredients: List<String>, val kcalPerServing: Double?)

/** Reads the description of a recipe that nearly every cooking site gives to search engines. */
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

/** Reads a recipe that was copied as text: a name, "Serves 4", the ingredients, and perhaps the method, which doesn't matter here. */
object RecipeTextParser {
    private val serves = Regex("^(?:serves|makes|servings|yield|portions)\\b:?\\D{0,12}(\\d+)|^(\\d+) (?:servings|portions)\\b", RegexOption.IGNORE_CASE)
    private val method = Regex("^(?:method|directions|instructions|preparation|steps|how to make)\\b.{0,20}$", RegexOption.IGNORE_CASE)
    private val heading = Regex("^ingredients\\b.{0,20}$|^for the [^\\d]*$|.*:$", RegexOption.IGNORE_CASE)
    private const val LINK = "://"
    private val commas = Regex("\\s*[;,]\\s*(?=(?:about |half |a |an )?[\\d½¼¾⅓⅔]|half |an? )")

    /** Whether [text] is laid out as a recipe, rather than being a list of what someone ate. */
    fun isRecipe(text: String): Boolean = text.lines().map(HtmlText::plain).any { serves.containsMatchIn(it) || method.matches(it) || it.startsWith("ingredients", ignoreCase = true) }

    fun parse(text: String): Recipe? {
        val lines = text.lines().map(HtmlText::plain).filter { it.isNotEmpty() && LINK !in it }
        if (lines.size == 1) return lines[0].split(commas).takeIf { it.size > 1 }?.let { Recipe("", 1.0, it, null) }
        val list = lines.takeWhile { !method.matches(it) }.filter { !serves.containsMatchIn(it) && !heading.matches(it) && it.any(Char::isLetter) }
        // "Mum's chilli" on top is a name; "Olive oil" is an ingredient, but nobody starts with one that has no amount.
        val name = list.firstOrNull()?.takeIf { IngredientText.read(it)?.said?.amount?.isEmpty != false && list.size > 2 }
        val ingredients = if (name == null) list else list.drop(1)
        val servings = lines.firstNotNullOfOrNull { line -> serves.find(line)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() } }?.toDoubleOrNull()
        // Next to a link, lines without amounts are more likely about the page: a title, or who wrote it.
        val certain = if (LINK in text) ingredients.count { IngredientText.read(it)?.said?.amount?.isEmpty == false } else ingredients.size
        return Recipe(name.orEmpty(), servings?.coerceIn(1.0, 100.0) ?: 1.0, ingredients, null).takeIf { certain > 1 }
    }
}

/** Text from structured data, where some sites leave tags and escaped characters in. */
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

/**
 * One line from a list of ingredients.
 *
 * @property said the food with its amount, which is empty for "salt, to taste".
 * @property names ways to look the food up, the most exact first: "finely chopped red onion", then "red onion".
 * @property isTinned beans from a tin are cooked already, and weigh far more than dry ones.
 */
data class Ingredient(val said: SaidFood, val names: List<String>, val isTinned: Boolean = false) {
    /** Whether there is something to count: an amount, more than a pinch, of more than a flavouring. */
    val counts: Boolean get() = !said.amount.isEmpty && said.amount.unit !in IngredientText.traces && !IngredientText.isFlavouring(said.name)
}

/** Reads lines such as "2 x 400g tins chopped tomatoes" or "1 large onion (about 200g), finely chopped". */
object IngredientText {
    private const val NUMBER = "\\d+(?:\\.\\d+)?"
    private const val FIGURE = "(?:$NUMBER ?[½¼¾⅓⅔]?|[½¼¾⅓⅔])"
    private const val METRIC = "$NUMBER ?(?:kg|g|ml|cl|l|litres?|grams?)"
    private const val CONTAINER = "(?:tins?|cans?|packs?|packets?|jars?|cartons?|pots?|tubs?|bags?|bottles?|blocks?|pouch(?:es)?|tubes?|sachets?|box(?:es)?|punnets?)"

    private val spaces = Regex("\\s+")
    private val listMark = Regex("^[•*\\-–▢☐]\\s*")
    private val brackets = Regex("\\(([^)]*)\\)?")
    private val metricWeight = Regex("(?<![\\w.])($NUMBER) ?(kg|g|ml|cl|l)\\b(?! ?/)")
    private val eitherUnit = Regex("^([^/]*\\d[^/ ]* ?[a-z]*) ?/ ?($NUMBER ?[½¼¾]? ?[a-z]+(?: \\d+ ?oz)?)\\b")
    private val isMetric = Regex("^(?:about )?$METRIC$")
    private val range = Regex("($FIGURE) ?(?:-|–|—|to|or) ?($FIGURE)(?=[ a-z])")
    private val countedPacks = Regex("^($NUMBER) (?=$METRIC\\b)")
    private val pack = Regex("^($NUMBER x $METRIC|$METRIC|$NUMBER x) $CONTAINER (?:of )?")
    private val asides = Regex(
        "(?:\\s|^)(?:plus|for (?!example)|to (?:serve|taste|garnish|decorate|finish|cover|glaze|drizzle|sprinkle)|optional|such as|like|preferably|depending|if (?:you|using|needed|necessary)|cut (?:into|in)|" +
            "at room temperature|from (?:a|the)|with (?:skin|the|their)|as needed|we used|i used|e\\.?g\\.?)\\b.*$",
    )
    private val citrus = Regex("(?:finely grated )?(zest|juice|zest and juice|juice and zest|zest & juice|grated zest|grated zest and juice)(?: of)? ($FIGURE|half|an?|one|two)?(?: ?a)? ?(?:large |small |unwaxed )*(lemon|lime|orange)s?\\b.*")
    private val citrusAfter = Regex("($FIGURE|half|an?|one|two)(?: a)? ?(?:large |small |unwaxed )*(lemon|lime|orange)s?,? (?:finely grated )?(zest|juice|zest and juice|juice and zest|zest & juice|juiced?|zested)(?: only)?")
    private val wholeCitrus = Regex("($FIGURE|half|an?|one|two)(?: a)? ?(?:large |small |unwaxed )*(lemon|lime)s?(?:,.*)?")
    private val juices = mapOf("lemon" to 35.0, "lime" to 25.0, "orange" to 80.0)
    private val gingerThumb = Regex("(?:an? |$NUMBER )?(?:large |small )?thumb(?:nail)?[- ]?(?:sized?|length)? (?:piece |knob |chunk |lump )?(?:of )?(.+)")
    private val gingerLength = Regex("(?:an? )?($NUMBER) ?(?:cm|inch|in)[- ]?(?:long )?(?:piece|knob|chunk|lump)s? (?:of )?(.+)")
    private val bundle = Regex("^($FIGURE|an?|a few|few|half an?)? ?(small|large|good|big)? ?(bunch|bunches|sprigs?|stems?) (?:of )?(.+)$")

    /** Words that say nothing about which food it is. */
    private val fillers = setOf(
        "fresh", "freshly", "good", "quality", "good-quality", "ripe", "organic", "free-range", "free", "range", "finely", "roughly", "thinly", "coarsely", "thickly", "very", "well",
        "lightly", "cold", "warm", "hot", "boiling", "unwaxed", "heaped", "level", "scant", "generous", "your", "favourite", "of", "about", "approx", "approximately", "large", "small",
        "medium", "medium-sized", "bite-sized", "leftover", "homemade", "shop-bought", "ready-made", "best", "ice-cold", "whole", "firm", "each",
    )
    private val preparations = setOf(
        "chopped", "sliced", "diced", "grated", "crushed", "peeled", "minced", "shredded", "cubed", "trimmed", "halved", "quartered", "deseeded", "cored", "drained", "rinsed", "melted",
        "softened", "beaten", "torn", "crumbled", "squeezed", "washed", "zested", "cut", "pitted", "stoned", "picked", "bashed", "sifted", "flaked", "toasted", "defrosted", "thawed",
        "skinless", "boneless", "skin-on", "bone-in", "skinned", "boned", "separated", "unsalted", "salted", "mild", "strong", "extra", "mature", "leaves", "leaf", "florets", "stalks",
    )

    /** Too little to count, whatever the amount. */
    private val flavourings = Regex(
        "^(?:(?:just|freshly|boiling|boiled|just-boiled|cold|ice-cold|iced|warm|lukewarm|tepid|hot|tap|pasta|cooking) )*water$|\\b(?:ice|ice cubes|zest|parsley|coriander|basil|thyme|rosemary|mint|dill|chives?|tarragon|chervil|sage|oregano|marjoram|bay (?:leaf|leaves)|lemongrass|(?:vanilla|almond) (?:extract|essence)|" +
            "vanilla pods?|curry leaves|cinnamon sticks?|star anise|food colouring)(?: leaves| leaf| sprigs?)?$",
    )
    val traces = setOf("pinch", "dash")

    fun isFlavouring(name: String): Boolean = flavourings.containsMatchIn(name)

    private val tinned = Regex("\\b(?:tins?|cans?|tinned|canned)\\b")
    private val pulses = Regex("\\b(?:(?:kidney|black|butter|cannellini|haricot|borlotti|pinto|flageolet|mixed|white|black[- ]eyed) beans?|chickpeas?|lentils)$")

    /** An ordinary tin, and how much of it is left of beans without their water. */
    private const val TIN = 400.0
    private const val DRAINED = 0.6

    /** Oils and fats without an amount are for frying, and a tablespoon is what that takes. */
    private val fryingFat = Regex("\\b(?:oil|ghee|lard|dripping)$")

    /** The food as somebody typed it, to be looked up as an ingredient. */
    fun of(said: SaidFood) = Ingredient(said, names(said.name))

    fun read(line: String): Ingredient? {
        var text = MealText.tidy(HtmlText.plain(line)).replace(listMark, "")
        val inBrackets = brackets.findAll(text).map { it.groupValues[1] }.toList()
        text = text.replace(brackets, " ").replace(spaces, " ").trim()
        special(text)?.let { return it }
        text = eitherUnit.replace(text) { match -> match.groupValues.drop(1).map { it.trim() }.let { (a, b) -> if (isMetric.matches(b)) b else a } }
        text = range.replace(text) { match -> average(match.groupValues[1], match.groupValues[2]) ?: match.value }
        text = food(text.replace(asides, ""))
        text = text.replace(countedPacks, "$1 x ").replace(pack) { match -> match.groupValues[1].removeSuffix(" x") + " " + (if (match.groupValues[1].endsWith(" x")) match.value.substringAfter("x ") else "") }
        val said = MealText.food(text.trim()) ?: return null
        val isTinned = tinned.containsMatchIn(line.lowercase())
        val weight = inBrackets.firstNotNullOfOrNull { weightIn(it, said.amount.number ?: 1.0) }.takeIf { said.amount.grams == null }
        val amount = when {
            isTinned && pulses.containsMatchIn(said.name) -> SaidAmount(grams = (weight ?: said.amount.grams ?: ((said.amount.number ?: 1.0) * TIN)) * DRAINED)
            weight != null -> SaidAmount(grams = weight)
            said.amount.unit == "tin" -> SaidAmount(grams = (said.amount.number ?: 1.0) * TIN)
            said.amount.isEmpty && fryingFat.containsMatchIn(said.name) -> SaidAmount(1.0, "tablespoon")
            else -> said.amount
        }
        // Nobody grills tomatoes from a tin.
        val names = when {
            isTinned && said.name.endsWith("tomatoes") -> listOf("chopped tomatoes") + names(said.name)
            "whole chicken" in text -> listOf("whole chicken") + names(said.name)
            else -> names(said.name)
        }
        return Ingredient(SaidFood(said.name, amount), names, isTinned)
    }

    /** Lines that name something other than what goes in the pan. */
    private fun special(text: String): Ingredient? {
        val (what, count, fruit) = citrus.matchEntire(text)?.destructured
            ?: citrusAfter.matchEntire(text)?.let { it.groupValues }?.let { (_, count, fruit, what) -> citrus.matchEntire("juice of $count $fruit")?.destructured?.takeIf { "juice" in what } ?: return left("$fruit zest") }
            ?: wholeCitrus.matchEntire(text)?.let { it.groupValues }?.let { (_, count, fruit) -> citrus.matchEntire("juice of $count $fruit")?.destructured }
            ?: return piece(text)
        if ("juice" !in what) return left("$fruit zest")
        return weighed("$fruit juice", (numeric(count) ?: 1.0) * juices.getValue(fruit))
    }

    private fun piece(text: String): Ingredient? {
        gingerThumb.matchEntire(text)?.let { return weighed(food(it.groupValues[1]), 15.0) }
        gingerLength.matchEntire(text)?.let { match -> return weighed(food(match.groupValues[2]), (match.groupValues[1].toDoubleOrNull() ?: 1.0) * 5) }
        val (count, size, unit, name) = bundle.matchEntire(text)?.destructured ?: return null
        val each = if (unit.startsWith("bunch")) when (size) { "small" -> 15.0; "large", "big", "good" -> 40.0; else -> 25.0 } else 1.0
        return weighed(food(name), (if (count.endsWith("few")) 3.0 else numeric(count) ?: 1.0) * each)
    }

    private fun weighed(name: String, grams: Double) =
        Ingredient(SaidFood(name, SaidAmount(grams = grams)), names(name))

    private fun left(name: String) = Ingredient(SaidFood(name), listOf(name))

    /** The part that names the food: "6 skinless, boneless chicken thighs", but only "1 onion" in "1 onion, finely chopped". */
    private fun food(text: String): String {
        val parts = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val naming = parts.indexOfFirst { part -> (MealText.food(part)?.name ?: "").split(' ').any { it.any(Char::isLetter) && it !in fillers && it !in preparations } }
        return if (naming < 0) text.trim() else parts.take(naming + 1).joinToString(" ")
    }

    /** "400g", "about 350g", or "150g each" for as many as there are. */
    private fun weightIn(text: String, count: Double): Double? {
        val (value, unit) = metricWeight.find(text)?.destructured ?: return null
        val grams = value.toDouble() * when (unit) { "kg", "l" -> 1000.0; "cl" -> 10.0; else -> 1.0 }
        return if ("each" in text) grams * count else grams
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

    private fun names(name: String): List<String> {
        val alternatives = name.split(" or ").map { it.trim() }.filter { it.isNotEmpty() }
        // "Vegetable or sunflower oil" is vegetable oil first.
        val first = if (alternatives.size > 1 && ' ' !in alternatives[0]) listOf("${alternatives[0]} ${alternatives[1].substringAfterLast(' ')}") + alternatives else alternatives
        return first.flatMap { whole ->
            val plain = whole.words(fillers)
            val bare = plain.joinToString(" ").words(preparations)
            // "Smoked sea salt" may only be known as sea salt.
            val shorter = (1..bare.size - 2).map { bare.drop(it) }
            (listOf(whole.split(' '), plain, bare) + shorter).map { it.joinToString(" ") }
        }.filter { it.isNotEmpty() }.distinct()
    }

    /** The words of a name without [unneeded] ones, or all of them if none would be left. */
    private fun String.words(unneeded: Set<String>): List<String> = split(' ').let { all -> all.filter { it !in unneeded }.ifEmpty { all } }
}
