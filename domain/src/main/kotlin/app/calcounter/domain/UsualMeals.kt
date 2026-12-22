package app.calcounter.domain

/** Finds the meal somebody has again and again, so it can be offered whole. */
object UsualMeals {
    private const val ALIKE = 0.6
    private const val TIMES = 3

    /**
     * @param meals the foods of each past meal, newest first.
     * @return the index of the most typical one: the newest of those with the most others like it. Null when nothing repeats.
     */
    fun typical(meals: List<Set<String>>): Int? {
        val counts = meals.map { meal -> meals.count { alike(meal, it) >= ALIKE } }
        val most = counts.maxOrNull()?.takeIf { it >= TIMES } ?: return null
        return counts.indexOf(most)
    }

    /** The share of foods two meals have in common. */
    private fun alike(a: Set<String>, b: Set<String>): Double {
        val shared = a.count { it in b }
        return if (shared == 0) 0.0 else shared.toDouble() / (a.size + b.size - shared)
    }
}
