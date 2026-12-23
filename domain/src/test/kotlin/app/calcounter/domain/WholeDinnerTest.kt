package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class WholeDinnerTest {
    private val christmas = "roast turkey, roast potatoes, 2 pigs in blankets, stuffing, roast parsnips, brussels sprouts, carrots, gravy, cranberry sauce"
    private val meatless = "nut roast, roast potatoes, stuffing, roast parsnips, brussels sprouts, carrots, gravy, cranberry sauce"
    private fun roast(meat: String) = "roast $meat, roast potatoes, yorkshire pudding, carrots, broccoli, gravy"

    private fun check(vararg expected: Pair<String, String>) = assertEquals(expected.toMap(), expected.associate { (said, _) -> said to CommonNames.inFull(said).text })

    @Test
    fun `a dinner everybody knows is what is on the plate`() = check(
        "Christmas dinner" to christmas, "a christmas dinner with all the trimmings" to christmas, "my xmas lunch" to christmas, "turkey dinner" to christmas, "turkey with all the trimmings" to christmas,
        "christmas dinner leftovers" to christmas, "sunday roast" to roast("chicken"), "roast beef dinner" to roast("beef"), "gammon roast dinner" to roast("gammon"),
        "roast lamb and all the trimmings" to roast("lamb"), "nut roast dinner" to meatless, "vegetarian christmas dinner" to meatless, "nut roast with all the trimmings" to meatless,
    )

    @Test
    fun `the meat that was named is the one on the plate`() = check(
        "sunday roast with beef" to roast("beef"), "a roast dinner with roast pork and all the trimmings" to roast("pork"), "carvery with gammon" to roast("gammon"),
    )

    @Test
    fun `what was listed is not added to by a guess`() = check(
        "christmas dinner with turkey, 3 roast potatoes and sprouts" to "roast turkey, 3 roast potatoes and sprouts",
        "sunday roast: beef, mash and peas" to "roast beef, mash and peas",
        "roast dinner with chicken, potatoes and veg" to "roast chicken, potatoes and veg",
    )

    @Test
    fun `what comes after the dinner stays`() = check(
        "christmas dinner and christmas pudding" to "$christmas and christmas pudding",
        "sunday roast with extra gravy" to "${roast("chicken")} with extra gravy",
        "christmas dinner, 2 mince pies" to "$christmas, 2 mince pies",
    )

    @Test
    fun `a sandwich named after the dinner is a sandwich`() = check(
        "christmas dinner sandwich" to "christmas dinner sandwich", "roast turkey dinner sandwich" to "roast turkey dinner sandwich", "sunday roast crisps" to "sunday roast crisps",
        "chicken dinner" to "chicken dinner", "nut roast with gravy" to "nut roast with gravy",
    )

    @Test
    fun `lunches are what everybody means by them`() = check(
        "ham, egg and chips" to "ham, 2 fried eggs, chips", "dippy eggs and soldiers" to "boiled eggs and toast with butter", "pb&j" to "peanut butter and jam sandwich",
        "burger without the bun" to "burger patty", "jam on brown toast" to "2 slices of brown toast with jam", "2 tbsp of jam on toast" to "2 tbsp of jam, 2 slices of toast",
        "beans and cheese on toast" to "cheese, beans, 2 slices of toast", "noodles with an egg" to "noodles, an egg",
    )

    @Test
    fun `leftovers of a roast are cooked already`() = check(
        "leftover turkey" to "roast turkey", "leftover turkey sandwich" to "turkey sandwich", "leftover curry" to "curry",
    )

    @Test
    fun `chips with a kebab come from the same shop`() = check(
        "kebab and chips" to "kebab, chip shop chips", "large doner meat and chips" to "large doner meat, chip shop chips", "fish supper" to "chip shop fish, chip shop chips",
    )
}
