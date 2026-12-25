package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EatingOutTest {
    private fun check(vararg expected: Pair<String, String?>) = assertEquals(expected.toMap(), expected.associate { (text, _) -> text to EatingOut.orderIn(text)?.run { chain?.let { "$food @ $it" } ?: food } })

    @Test
    fun `a chain is left out of the name of the food`() = check(
        "five guys cheeseburger" to "cheeseburger @ Five Guys",
        "Five Guy’s cheeseburger" to "cheeseburger @ Five Guys",
        "cheeseburger from five guys" to "cheeseburger @ Five Guys",
        "cheeseburger and fries from five guys" to "cheeseburger and fries @ Five Guys",
        "wetherspoons curry" to "curry @ Wetherspoon",
        "curry at spoons" to "curry @ Wetherspoon",
        "burrito from tortilla" to "burrito @ Tortilla",
        "costco hot dog" to "hot dog @ Costco",
        "taco bell" to " @ Taco Bell",
    )

    @Test
    fun `food that is called like a chain stays`() = check(
        "tortilla" to null, "tortilla chips" to null, "2 spoons of sugar" to null, "chipotle mayo" to null, "beefeater gin" to null, "beefeater and tonic" to null, "greene king ipa" to null, "costco muffin" to null, "ask for more" to null,
    )

    @Test
    fun `any place where people eat is left out`() = check(
        "burger from the pub" to "burger", "pub burger" to "burger", "curry at the local indian" to "curry", "toast at my mum's house" to "toast", "hospital food" to null,
        "popcorn at the cinema" to "cinema popcorn", "cinema popcorn" to null, "large popcorn from the odeon" to "large cinema popcorn @ Odeon", "kebab from the kebab van" to "kebab", "chicken wrap from work canteen" to "chicken wrap",
        "pub style chips" to null, "hotel chocolat hot chocolate" to null, "bread and butter" to null,
    )

    @Test
    fun `chips eaten out are fried`() = check(
        "chippy chips" to "chip shop chips", "fish and chips from the chippy" to "chip shop fish and chip shop chips", "chippy tea" to null, "fishcake from the chip shop" to "fishcake",
        "steak and chips at the pub" to "steak and chip shop chips", "wetherspoons fish and chips" to "fish and chips @ Wetherspoon", "chips at home" to "chips", "chips at my mum's" to "chips",
    )

    @Test
    fun `breakfast and roast are whole meals there`() = check(
        "breakfast at the cafe" to "full english breakfast", "tesco cafe breakfast" to "full english breakfast", "wetherspoons large breakfast" to "full english breakfast @ Wetherspoon",
        "pub roast" to "roast dinner", "breakfast at home" to "breakfast", "breakfast bar at the airport" to "breakfast bar",
    )

    @Test
    fun `the place at the end of a name`() {
        assertEquals("burger" to "joes grill", EatingOut.foodAndPlace("burger from joes grill"))
        assertEquals("burger" to "", EatingOut.foodAndPlace("burger from"))
        assertNull(EatingOut.foodAndPlace("burger"))
    }

    @Test
    fun `a course isn't a dish`() {
        assertTrue(listOf("dinner", "our lunch", "dessert", "dinner out", "main course", "big breakfast").all(EatingOut::isJustACourse))
        assertFalse(listOf("dinner roll", "breakfast bar", "rice pudding", "snack pot").any(EatingOut::isJustACourse))
    }
}
