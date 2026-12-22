package app.calcounter.domain

object UsualMeals {
    private const val LEAST_SHARED = 0.6
    private const val FEWEST_TIMES = 3

    /** @return the index of the newest meal among those with the most others like it, or null when nothing repeats. */
    fun mostTypical(newestFirst: List<Set<String>>): Int? {
        val counts = newestFirst.map { meal -> newestFirst.count { shareInCommon(meal, it) >= LEAST_SHARED } }
        val most = counts.maxOrNull()?.takeIf { it >= FEWEST_TIMES } ?: return null
        return counts.indexOf(most)
    }

    private fun shareInCommon(a: Set<String>, b: Set<String>): Double {
        val shared = a.count { it in b }
        return if (shared == 0) 0.0 else shared.toDouble() / (a.size + b.size - shared)
    }
}
