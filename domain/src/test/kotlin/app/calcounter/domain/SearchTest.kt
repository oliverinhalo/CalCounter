package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SearchTest {
    private fun ranked(query: String, vararg candidates: SearchCandidate): List<String> {
        val words = SearchText.queryWords(query)
        return candidates.sortedByDescending { FoodRanker.score(words, it) }.map { listOfNotNull(it.brand, it.name).joinToString(" ") }
    }

    @Test
    fun `an exact product name beats a popular partial match`() {
        val order = ranked(
            "quorn mince",
            SearchCandidate("Swedish style balls mince", "Quorn", 0.6),
            SearchCandidate("Quorn Mince", "Quorn", 0.02),
            SearchCandidate("Beef mince, standard", null, 1.0),
        )
        assertEquals("Quorn Quorn Mince", order.first())
    }

    @Test
    fun `brand and name in any order count as exact`() {
        val order = ranked(
            "baked beans heinz",
            SearchCandidate("Baked beans", null, 1.0),
            SearchCandidate("Baked Beans", "Heinz", 0.27),
        )
        assertEquals("Heinz Baked Beans", order.first())
    }

    @Test
    fun `a plain word finds the plain food`() {
        val order = ranked(
            "eggs",
            SearchCandidate("Egg fried rice, takeaway", null, 1.0),
            SearchCandidate("Egg noodles", null, 1.0),
            SearchCandidate("Creme Egg", "Cadbury", 0.6),
            SearchCandidate("Egg", null, 1.0),
        )
        assertEquals("Egg", order.first())
    }

    @Test
    fun `foods the user logs move up`() {
        val order = ranked(
            "yogurt",
            SearchCandidate("Greek yogurt", null, 1.0),
            SearchCandidate("Natural yogurt", null, 1.0, timesUsed = 12),
        )
        assertEquals("Natural yogurt", order.first())
    }

    @Test
    fun `accents apostrophes and filler words are ignored`() {
        assertEquals(listOf("creme", "fraiche"), SearchText.queryWords("Crème Fraîche"))
        assertEquals(listOf("sainsburys", "mac", "cheese"), SearchText.queryWords("Sainsbury's mac and cheese"))
        assertEquals(listOf("with"), SearchText.queryWords("with"))
    }

    @Test
    fun `misspellings are corrected`() {
        val corrector = SpellingCorrector(listOf("broccoli" to 900, "chicken" to 5000, "chickpea" to 300, "yoghurt" to 700, "rice" to 900))
        assertEquals("broccoli", corrector.correct("brocolli"))
        assertEquals("chicken", corrector.correct("chikcen"))
        assertEquals("yoghurt", corrector.correct("yogurht"))
        assertNull(corrector.correct("xylophone"))
        assertNull(corrector.correct("ric"))
    }
}
