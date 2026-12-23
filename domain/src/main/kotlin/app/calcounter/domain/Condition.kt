package app.calcounter.domain

/** Words that say how a food was when it was weighed or eaten: "raw", "cooked", "grilled", "toast", or with which milk. */
object Condition {
    private class Word(val kind: StateKind?, val stateLabel: Regex?, val foodItself: String? = null)

    private val words: Map<String, Word> = buildMap {
        fun word(names: String, kind: StateKind? = null, label: String? = null, foodItself: String? = null) =
            names.split(' ').forEach { put(it, Word(kind, label?.let { text -> Regex(text, RegexOption.IGNORE_CASE) }, foodItself)) }
        word("raw uncooked dry dried", StateKind.Uncooked)
        word("cooked", StateKind.Cooked)
        word("grilled griddled bbqd barbecued", label = "grill")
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

    /** @return the first such word, or the kind of milk, and what is left to search for. */
    fun split(query: List<String>): Pair<String, List<String>>? {
        CoffeeShop.splitMilk(query)?.let { return it }
        val word = query.firstOrNull { it in words } ?: return null
        val rest = query.flatMap { if (it == word) listOfNotNull(words.getValue(it).foodItself) else listOf(it) }
        return if (rest.isEmpty()) null else word to rest
    }

    fun isOnly(words: List<String>): Boolean = words.isNotEmpty() && words.all { it in this.words }

    fun stateOf(food: Food, word: String): FoodState? {
        food.states.firstOrNull { it.kind == StateKind.WithMilk && it.label == word }?.let { return it }
        val meant = words[word] ?: return null
        return food.states.firstOrNull { state ->
            if (meant.kind != null) food.hasCookingChoice && state.kind == meant.kind else state.label != null && meant.stateLabel!!.containsMatchIn(state.label)
        }
    }
}
