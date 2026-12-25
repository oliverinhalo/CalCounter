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
    fun `several of something are found by the name of one`() {
        val singular = mapOf(
            "radishes" to "radish", "sandwiches" to "sandwich", "peaches" to "peach", "quiches" to "quiche", "mousses" to "mousse", "potatoes" to "potato", "cherries" to "cherry",
            "loaves" to "loaf", "eggs" to "egg", "couscous" to "couscous", "watercress" to "watercress",
        )
        assertEquals(singular.values.toList(), singular.keys.map(FoodRanker::singular))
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
    fun `leftovers and homemade food are found by what they are`() {
        listOf("leftover chilli", "homemade chilli", "home-made chilli", "yesterday's chilli", "chilli leftovers").forEach { assertEquals(listOf("chilli"), SearchText.queryWords(it), it) }
        assertEquals(listOf("banana", "bread", "homemade"), SearchText.queryWords("Banana bread, homemade"))
        assertEquals(listOf("leftovers"), SearchText.queryWords("leftovers"))
        assertEquals(listOf("homemade"), SearchText.queryWords("homemade"))
    }

    @Test
    fun `a percent sign belongs to the number before it`() {
        assertEquals(listOf("5%", "fat", "mince"), SearchText.words("5%fat mince"))
        assertEquals(listOf("80%", "lean"), SearchText.words("80%lean"))
        assertEquals(listOf("100"), SearchText.words("100 %"))
        assertEquals(emptyList(), SearchText.words("%"))
    }

    @Test
    fun `a shop is the same however it's spelt`() {
        assertEquals(setOf(listOf("marks", "spencer", "pie")), listOf("M&S pie", "m & s pie", "m and s pie", "Marks & Spencer pie", "Marks And Spencer’s pie", "marks&spencer pie", "M&S Food pie").map(SearchText::queryWords).toSet())
        assertEquals(setOf(listOf("coop", "pie")), listOf("Coop pie", "Co-op pie", "co op pie", "Co-operative pie").map(SearchText::queryWords).toSet())
        assertEquals(setOf(listOf("sainsburys", "pie")), listOf("Sainsbury's pie", "by Sainsbury‘s pie", "pie by sainsburys").map { SearchText.queryWords(it).sortedDescending() }.toSet())
        assertEquals(listOf("mars", "scoop"), SearchText.queryWords("Mars scoop"))
    }

    @Test
    fun `plurals that begin differently are looked for too`() {
        assertEquals(listOf("cherries", "loaves", null, null), listOf("cherry", "loaf", "apple", "turkey").map(FoodRanker::pluralSpeltDifferently))
    }

    @Test
    fun `how many are in the pack doesn't make it another food`() {
        assertEquals("Tesco 2 Scotch Eggs", ranked("scotch egg", SearchCandidate("2 Scotch Eggs", "Tesco", 0.2), SearchCandidate("Scotch egg bites", "Tesco", 0.4)).first())
        assertEquals("Tesco Pork pies 6pk", ranked("tesco pork pie", SearchCandidate("Pork pies 6pk", "Tesco", 0.1), SearchCandidate("Pork pie pickle", "Tesco", 0.4)).first())
    }

    @Test
    fun `what is only named after a dish comes after the dish`() {
        val order = ranked("mr kipling mince pies", SearchCandidate("Mr Kipling mince pie whirls", "Mr Kipling", 0.2), SearchCandidate("All Butter Mince Pies", "Mr Kipling", 0.1))
        assertEquals("Mr Kipling All Butter Mince Pies", order.first())
        assertEquals("Tesco Beef Sausages", ranked("tesco sausages", SearchCandidate("Tesco Sausage Roll", "Tesco", 0.2), SearchCandidate("Beef Sausages", "Tesco", 0.1)).first())
        val passion = ranked("dominos pepperoni passion", SearchCandidate("Pepperoni passion pizza", "Domino's", 0.3), SearchCandidate("Loaded fries - pepperoni passion", "Domino's", 0.3))
        assertEquals("Domino's Pepperoni passion pizza", passion.first())
        assertEquals(listOf(true, false, false), listOf("4 Sausage Rolls (Wall's)", "Pork sausages 454g", "Lincolnshire").map { FoodRanker.isOtherDish(listOf("walls", "sausages"), it) })
    }

    @Test
    fun `plant drinks are called milk`() {
        assertEquals("alpro Soya", ranked("alpro soya milk", SearchCandidate("Chocolate Flavour Soya Milk", "alpro", 0.1), SearchCandidate("Soya", "alpro", 0.36)).first())
    }

    @Test
    fun `words that were typed as one are split where both parts are common`() {
        val corrector = SpellingCorrector(listOf("mini" to 900, "cheddars" to 40, "rice" to 900))
        assertEquals(listOf("mini", "cheddars"), corrector.splitInTwo("minicheddars").first())
        assertEquals(emptyList(), corrector.splitInTwo("egg"))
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

    @Test
    fun `brands and genuine words aren't taken for misspellings`() {
        val words = listOf("milk" to 4000, "milka" to 32, "cream" to 2500, "crepe" to 6, "steak" to 900, "steam" to 30, "protein" to 3000, "protien" to 60, "mint" to 700, "mints" to 20, "raspberry" to 900, "rasberry" to 30)
        val corrector = SpellingCorrector(words, trusted = setOf("milka", "protien"))
        assertEquals(listOf(null, null, null, null), listOf("milka", "crepe", "steam", "mints").map(corrector::correctRare))
        assertEquals(listOf("protein", "raspberry"), listOf("protien", "rasberry").map(corrector::correctRare))
    }

    @Test
    fun `a food isn't found by half a word or as the filling of something else`() {
        fun top(query: String, vararg names: Pair<String, Double>) = ranked(query, *names.map { (name, likelihood) -> SearchCandidate(name, null, likelihood) }.toTypedArray()).first()
        assertEquals("Lemons", top("lemon", "Lemonade" to 1.0, "Lemons" to 0.3))
        assertEquals("Chicken salad", top("chicken salad", "Chicken salad sandwich" to 1.0, "Chicken salad" to 0.2))
        assertEquals("Chicken salad sandwich", top("chicken salad sandwich", "Chicken salad sandwich" to 1.0, "Chicken salad" to 0.2))
        assertEquals("Kippers, flesh only", top("kippers", "Kippers, flesh only" to 1.0, "Kippers" to 0.1))
    }

    @Test
    fun `energies far from what most have are odd`() {
        val mangos = listOf(55.0, 57.0, 60.0, 60.0, 61.0, 63.0, 70.0, 330.0)
        val usual = FoodRanker.usualEnergy(mangos)
        assertEquals(listOf(330.0), mangos.filter { it !in usual })
        assertEquals(emptyList(), listOf(0.3, 0.4, 0.4, 0.5, 0.5, 1.0, 2.0, 3.0).let { drinks -> drinks.filter { it !in FoodRanker.usualEnergy(drinks) } })
        assertEquals(true, 330.0 in FoodRanker.usualEnergy(mangos.takeLast(3)), "too few to tell")
    }

    private fun likelyFrom(typed: String): List<String> = MostEaten.beginningWith(SearchText.queryWords(typed)).map { it.words.joinToString(" ") }

    @Test
    fun `the first letters say which everyday food is meant`() {
        assertEquals("chicken breast", likelyFrom("ch").first())
        assertEquals(listOf("roast potatoes", "roast chicken"), likelyFrom("roast").take(2))
        assertEquals(listOf("cream cheese", "cream"), likelyFrom("crea").take(2))
        assertEquals("cream", likelyFrom("cream").first())
        assertEquals(listOf("sweet potato", "sweet potato fries"), likelyFrom("sweet potatoes"))
        assertEquals(emptyList(), likelyFrom("chicken breast fillet"))
        assertEquals(emptyList(), likelyFrom(""))
    }

    @Test
    fun `an expected food comes after one of exactly that name, and before others that begin like it`() {
        val pie = SearchCandidate("Pork pie", null, 1.0, expected = Expectation(0, isBehindFoodsOfThatName = false))
        assertEquals(listOf("Pork", "Pork pie", "Pork scratchings"), ranked("pork", SearchCandidate("Pork scratchings", null, 1.0), pie, SearchCandidate("Pork", null, 1.0)))
        val sauce = SearchCandidate("Tartare sauce", null, 1.0, expected = Expectation(0, isBehindFoodsOfThatName = true))
        assertEquals("Custard tart", ranked("tart", sauce, SearchCandidate("Custard tart", null, 1.0)).first())
    }
}
