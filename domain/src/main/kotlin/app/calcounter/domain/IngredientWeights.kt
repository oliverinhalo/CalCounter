package app.calcounter.domain

/** What a tin, a packet, a bunch or a cup of something weighs where a recipe doesn't say. */
internal object IngredientWeights {
    private const val USUAL_TIN = 400.0
    private const val USUAL_BUNCH = 25.0
    private const val SMALL = 0.6
    private const val LARGE = 1.6

    private fun gramsByName(vararg grams: Pair<String, Int>): List<Pair<Regex, Double>> = grams.map { (names, each) -> Regex("\\b(?:$names)s?\\b") to each.toDouble() }

    private fun List<Pair<Regex, Double>>.of(name: String): Double? = firstOrNull { (names, _) -> names.containsMatchIn(name) }?.second

    /** Without the liquid that is poured away. */
    private val tins = gramsByName(
        "tomato (?:puree|paste)|water chestnut|bamboo shoot" to 140, "tuna" to 102, "anchov(?:y|ie)" to 30, "sardine|mackerel|pilchard|herring" to 90, "salmon" to 170, "crab(?:meat)?" to 120,
        "olive" to 150, "corned beef|spam" to 340, "sweetcorn|corn" to 285, "pineapple" to 260, "peache?|pear|apricot|fruit cocktail" to 240, "cherr(?:y|ie)" to 210, "mandarin" to 175,
        "condensed milk|caramel" to 397, "evaporated milk" to 410, "pumpkin" to 425, "golden syrup|treacle" to 454, "cola|coke|lemonade|ginger ale|ginger beer|soda" to 330,
        "beer|lager|ale|stout|guinness|cider" to 440,
    )
    private val pulses = Regex("\\b(?:(?:kidney|black|butter|cannellini|haricot|borlotti|pinto|flageolet|mixed|white|black[- ]eyed) beans?|chickpeas?|garbanzos?|lentils)$")
    private const val PULSES_IN_A_TIN = 0.6
    private const val TUNA_IN_A_TIN = 0.7

    /** More than this is what all the tins hold together. */
    private const val HEAVIEST_FOR_ONE_TIN = 1.5

    private val bunches = gramsByName(
        "asparagus|spinach|chard|tenderstem|broccoli" to 250, "carrot|beetroot|beet" to 400, "kale|cavolo nero|radishe?|spring greens" to 200, "spring onion|scallion|salad onion" to 100,
        "watercress|rocket" to 85, "grape" to 400,
    )

    private val cups = gramsByName(
        "(?:powdered|icing|confectioner'?s?'?) sugar" to 120, "bread ?crumb|panko" to 60, "(?:desiccated|shredded|flaked) coconut" to 85, "marshmallow" to 50,
        "pur[eé]e|mashed|crushed|passata|apple ?sauce|canned|tinned" to 240,
    )

    private val packets = gramsByName("yeast" to 7, "vanilla sugar" to 8, "gelatine?" to 12, "(?:gravy|sauce) mix" to 25, "seasoning|spice mix" to 30, "soup mix|onion soup" to 45, "cooked|microwave" to 250)

    /** @param printed the weight that stands on each tin, or on all of them together. */
    fun ofTins(name: String, count: Double, printed: Double?, isOfEach: Boolean): Double {
        val each = tins.of(name) ?: USUAL_TIN
        val whole = printed?.let { if (isOfEach || it <= each * HEAVIEST_FOR_ONE_TIN) it * count else it }
        return when {
            pulses.containsMatchIn(name) -> (whole ?: (count * each)) * PULSES_IN_A_TIN
            whole != null && "tuna" in name -> whole * TUNA_IN_A_TIN
            else -> whole ?: (count * each)
        }
    }

    fun isWeightOfWholeTins(grams: Double): Boolean = grams % USUAL_TIN == 0.0

    fun ofBunch(name: String, size: String): Double = (bunches.of(name) ?: USUAL_BUNCH) * when (size) { "small" -> SMALL; "" -> 1.0; else -> LARGE }

    fun ofCup(name: String): Double? = cups.of(name)

    fun ofPacket(name: String): Double? = packets.of(name)
}
