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

    @Test
    fun `a plain word finds the staple, a brand finds the product`() {
        val foods = listOf(
            SearchCandidate("Milk chocolate", null, 1.0), SearchCandidate("Milk", "Aldi", 0.3), SearchCandidate("Milk, whole", null, 1.0),
            SearchCandidate("Tea with semi-skimmed milk", null, 1.0),
        )
        fun top(query: String) = foods.maxBy { FoodRanker.score(SearchText.queryWords(query), it) }.name
        assertEquals("Milk, whole", top("milk"))
        assertEquals("Milk chocolate", top("milk chocolate"))
        assertEquals("Aldi", foods.filter { it.brand != null }.maxBy { FoodRanker.score(listOf("aldi", "milk"), it) }.brand)
    }

    @Test
    fun `misspellings that exist in product names are corrected, rare real words are left alone`() {
        val corrector = SpellingCorrector(listOf("broccoli" to 375, "brocolli" to 11, "cornflake" to 34, "mornflake" to 36))
        assertEquals("broccoli", corrector.correctRare("brocolli"))
        assertNull(corrector.correctRare("mornflake"))
        assertNull(corrector.correctRare("broccoli"))
    }
}
