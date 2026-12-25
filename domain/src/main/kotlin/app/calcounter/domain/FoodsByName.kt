package app.calcounter.domain

/** Finds foods by what people call them. Plurals, spellings and words such as "of" and "with" make no difference. */
internal class FoodsByName(addNames: Names.() -> Unit) {
    private val keysByName = mutableMapOf<String, List<String>>()
    private val namesWithAnd = mutableSetOf<String>()

    init {
        Names().addNames()
    }

    val keys: Set<String> get() = keysByName.values.flatten().toSet()

    /** @return the keys of the foods that are meant, the likeliest first. */
    fun called(words: List<String>): List<String> = keysByName[asName(words)].orEmpty()

    fun isNameWithAnd(words: List<String>): Boolean = asName(words) in namesWithAnd

    inner class Names internal constructor() {
        /** @param names several, with commas between them. @param slugs one food or more, the likeliest first. */
        fun name(names: String, slugs: String) {
            val keys = slugs.split(' ').map { if (':' in it) it else "cofid:$it" }
            names.split(", ").forEach {
                val name = asName(SearchText.queryWords(it))
                keysByName[name] = keys
                if (joiner.containsMatchIn(it)) namesWithAnd += name
            }
        }
    }

    private companion object {
        val joiner = Regex(" (?:and|with) ")

        fun asName(words: List<String>): String = words.joinToString(" ", transform = Synonyms::canonical)
    }
}
