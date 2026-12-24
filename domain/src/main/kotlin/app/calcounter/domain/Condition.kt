package app.calcounter.domain

/** Words that say how a food was when it was weighed or eaten: "raw", "cooked", "grilled", "toast", or with which milk. */
object Condition {
    private class Word(val kind: StateKind?, val stateLabel: Regex?, val foodItself: String? = null)

    private val words: Map<String, Word> = buildMap {
        fun word(names: String, kind: StateKind? = null, label: String? = null, foodItself: String? = null) =
            names.split(' ').forEach { put(it, Word(kind, label?.let { text -> Regex(text, RegexOption.IGNORE_CASE) }, foodItself)) }
        word("raw uncooked dry dried", StateKind.Uncooked)
        word("cooked", StateKind.Cooked)
        word("grilled griddled bbqd barbecued", label = "grill|barbecue")
        word("fried", label = "\\bfried in|dry-fried")
        word("roast roasted", label = "roast")
        word("baked", label = "bake")
        word("boiled", label = "boil")
        word("steamed", label = "steam")
        word("poached", label = "poach")
        word("stewed braised casseroled", label = "stew|braise|casserole")
        word("scrambled", label = "scrambl")
        word("toasted", label = "toast")
        word("toast", label = "toast", foodItself = "bread")
        word("tinned canned", label = "canned")
        word("pickled", label = "pickle")
    }

    private val inDryHeat = listOf("grilled", "roasted", "baked")
    private val inWater = listOf("steamed", "poached", "boiled", "stewed")

    private val alike: Map<String, List<String>> = buildMap {
        "grilled griddled bbqd barbecued".split(' ').forEach { put(it, inDryHeat) }
        "roast roasted baked".split(' ').forEach { put(it, listOf("roasted", "baked", "grilled")) }
        "boiled steamed poached".split(' ').forEach { put(it, inWater) }
        "stewed braised casseroled".split(' ').forEach { put(it, inWater.asReversed()) }
    }

    /** @return the first such word, or the kind of milk, and what is left to search for. */
    fun split(query: List<String>): Pair<String, List<String>>? {
        CoffeeShop.splitMilk(query)?.let { return it }
        val word = query.firstOrNull { it in words } ?: return null
        val rest = query.flatMap { if (it == word) listOfNotNull(words.getValue(it).foodItself) else listOf(it) }
        return if (rest.isEmpty()) null else word to rest
    }

    /** "Roast" says how something was cooked, while "toast" is something to eat. */
    fun isNoFood(word: String): Boolean = words[word]?.let { it.foodItself == null } == true

    fun isOnly(words: List<String>): Boolean = words.isNotEmpty() && words.all { it in this.words }

    /** @return the state to use for a food that nobody has measured cooked like that. Roasted chicken thighs are close to grilled ones. */
    fun closestStateOf(food: Food, word: String): FoodState? =
        if (word == "toasted") food.defaultState else alike[word]?.firstNotNullOfOrNull { stateOf(food, it) }

    fun stateOf(food: Food, word: String): FoodState? {
        food.states.firstOrNull { it.kind == StateKind.WithMilk && it.label == word }?.let { return it }
        val meant = words[word] ?: return null
        return food.states.firstOrNull { state ->
            if (meant.kind != null) food.hasCookingChoice && state.kind == meant.kind else state.label != null && meant.stateLabel!!.containsMatchIn(state.label)
        }
    }
}
