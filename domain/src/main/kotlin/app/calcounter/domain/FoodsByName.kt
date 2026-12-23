package app.calcounter.domain

/** Finds foods by what people call them. Plurals, spellings and words such as "of" and "with" make no difference. */
internal class FoodsByName(addNames: Names.() -> Unit) {
    private val keysByName: Map<String, List<String>> = buildMap { Names(this).addNames() }

    val keys: Set<String> get() = keysByName.values.flatten().toSet()

    /** @return the keys of the foods that are meant, the likeliest first. */
    fun called(words: List<String>): List<String> = keysByName[asName(words)].orEmpty()

    class Names internal constructor(private val keysByName: MutableMap<String, List<String>>) {
        /** @param names several, with commas between them. @param slugs one food or more, the likeliest first. */
        fun name(names: String, slugs: String) {
            val keys = slugs.split(' ').map { if (':' in it) it else "cofid:$it" }
            names.split(", ").forEach { keysByName[asName(SearchText.queryWords(it))] = keys }
        }
    }

    private companion object {
        fun asName(words: List<String>): String = words.joinToString(" ", transform = Synonyms::canonical)
    }
}
