package app.calcounter.domain

/** Words that say how a food was when it was weighed or eaten: "raw", "cooked", "grilled", "toast". */
object Condition {
    /** @property label matches the names of the states meant. */
    private class Word(val kind: StateKind?, val label: Regex?, val standsFor: String? = null)

    private val words: Map<String, Word> = buildMap {
        fun word(names: String, kind: StateKind? = null, label: String? = null, standsFor: String? = null) =
            names.split(' ').forEach { put(it, Word(kind, label?.let { text -> Regex(text, RegexOption.IGNORE_CASE) }, standsFor)) }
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
        // Toast is bread, so its name is also what to look for.
        word("toast", label = "toast", standsFor = "bread")
        word("tinned canned", label = "canned")
        word("pickled", label = "pickle")
    }

    /**
     * Takes the first such word out of a search.
     *
     * @return the word and what's left to search for, or null if there's no such word or nothing else.
     */
    fun split(query: List<String>): Pair<String, List<String>>? {
        val word = query.firstOrNull { it in words } ?: return null
        val rest = query.flatMap { if (it == word) listOfNotNull(words.getValue(it).standsFor) else listOf(it) }
        return if (rest.isEmpty()) null else word to rest
    }

    /** Whether every word is about the condition: "grilled" in "chicken breast 200g grilled". */
    fun isOnly(words: List<String>): Boolean = words.isNotEmpty() && words.all { it in this.words }

    /** The state of [food] that [word] describes, if it has one. */
    fun state(food: Food, word: String): FoodState? {
        val meant = words[word] ?: return null
        return food.states.firstOrNull { state ->
            if (meant.kind != null) food.hasCookingChoice && state.kind == meant.kind else state.label != null && meant.label!!.containsMatchIn(state.label)
        }
    }
}
