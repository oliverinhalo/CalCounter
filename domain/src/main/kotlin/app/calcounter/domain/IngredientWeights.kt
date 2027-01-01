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

    private val packets = gramsByName("yeast" to 7, "vanilla sugar" to 8, "gelatine?" to 12, "(?:gravy|sauce) mix" to 25, "seasoning|spice mix" to 30, "soup mix|onion soup" to 45, "cooked|microwave|puy lentil" to 250)

    /** Without the brine or the oil, where that is poured away. */
    private val jars = gramsByName(
        "pesto" to 190, "passata" to 680, "tahini" to 300, "caper" to 60, "gherkin|cornichon|pickle" to 190, "sauerkraut" to 650, "chickpea|(?:butter|cannellini|haricot|black|white|queen) bean" to 420,
        "mincemeat" to 410, "jam|marmalade|honey|curd|syrup|peanut butter|almond butter" to 340, "olive" to 160, "artichokes?(?: hearts?)?" to 170, "pepper" to 290, "sun ?-?dried tomato(?:es)?" to 150,
        "curry paste|harissa|paste" to 180, "mustard" to 185, "mayonnaise" to 400, "salsa" to 300, "chutney" to 320, "red cabbage|beetroot" to 250, "cherr(?:y|ie)" to 210, "sauce" to 500,
    )

    private val cartons = gramsByName("passata|custard|stock" to 500, "tomato(?:es)?" to 390, "coconut (?:milk|cream)" to 250, "chickpea|lentil|bean" to 230)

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

    private class Bird(val grams: Double, val shareWithoutBones: Double)

    private val birds = mapOf("chicken" to Bird(1500.0, 0.68), "turkey" to Bird(5000.0, 0.6), "duck" to Bird(2000.0, 0.64))
    private const val SMALLER_BIRD = 0.8
    private const val LARGER_BIRD = 1.25

    /** @param bought what the bird weighs with its bones, if it says. @return what can be eaten of "1 medium chicken", and null if it is no whole bird, as in "500 g chicken". */
    fun ofWholeBird(said: SaidFood, bought: Double?, isCalledWhole: Boolean): Double? {
        val bird = birds[said.name.removePrefix("whole ").removeSuffix("s")] ?: return null
        val (count, unit) = said.amount
        if (unit != null || !isCalledWhole && (count == null || said.amount.grams != null)) return null
        val each = bird.grams * when (said.amount.size) { "small" -> SMALLER_BIRD; "large" -> LARGER_BIRD; else -> 1.0 }
        return (bought ?: said.amount.grams ?: ((count ?: 1.0) * each)) * bird.shareWithoutBones
    }

    fun isWeightOfWholeTins(grams: Double): Boolean = grams % USUAL_TIN == 0.0

    fun ofBunch(name: String, size: String): Double = (bunches.of(name) ?: USUAL_BUNCH) * when (size) { "small" -> SMALL; "" -> 1.0; else -> LARGE }

    fun ofCup(name: String): Double? = cups.of(name)

    fun ofJar(name: String): Double? = jars.of(name)

    fun ofCarton(name: String): Double? = cartons.of(name)

    fun ofPacket(name: String): Double? = packets.of(name)
}
