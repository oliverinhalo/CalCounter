package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class UsualHelpingTest {
    private fun food(name: String, kcal: Double, key: String = "off:1", category: String = "X", isLiquid: Boolean = false, serving: Double? = null, pack: Double? = null, pieces: List<Piece> = emptyList()) =
        Food(
            key, name, category = category, isLiquid = isLiquid, states = listOf(FoodState(null, StateKind.AsEaten, Nutrients(kcal, 5.0, 10.0, 5.0))),
            pieces = pieces, servingGrams = serving, packGrams = pack,
        )

    private fun Food.helping(said: String = name) = UsualHelping.of(this, defaultState, MeasureCatalog.forFood(this, defaultState), said).let { "${Amounts.format(it.quantity)} ${it.measure.label}" }

    @Test
    fun `what the pack calls a serving counts, unless it can't be one`() {
        assertEquals("1 Serving", food("Salted crisps", 520.0, serving = 25.0).helping())
        assertEquals("30 g", food("Salted crisps", 520.0, serving = 200.0).helping())
        assertEquals("30 g", food("Salted crisps", 520.0, serving = 100.0).helping(), "100 g is what nutrition is printed for")
        assertEquals("1 Whole pack", food("Salted crisps", 520.0, pack = 40.0).helping())
        assertEquals("30 g", food("Salted crisps", 520.0, pack = 150.0).helping())
        assertEquals("200 g", food("Rhubarb crumble", 240.0, serving = 500.0).helping(), "nobody has 1200 kcal of it at once")
        assertEquals("1 Serving", food("Pepperoni pizza", 260.0, serving = 220.0).helping(), "a pizza, not pepperoni")
        assertEquals("1 Serving", food("Cola zero sugar", 0.0, serving = 500.0).helping(), "a drink, not sugar")
        assertEquals("1 Serving", food("Curiously Cinnamon", 423.0, serving = 30.0).helping(), "a cereal, not a spice")
        assertEquals("5 g", food("Ground cinnamon", 247.0, serving = 200.0).helping())
        assertEquals("125 g", food("Baked fish", 197.0, serving = 1.0).helping(), "nobody has a gram of it")
    }

    @Test
    fun `dried and concentrated kinds are eaten in smaller amounts`() {
        assertEquals("100 g", food("Mango", 60.0).helping())
        assertEquals("30 g", food("Mango", 330.0).helping())
        assertEquals("300 g", food("Tomato soup", 45.0).helping())
        assertEquals("25 g", food("Tomato soup", 340.0).helping())
        assertEquals("350 g", food("Chicken korma", 150.0).helping())
        assertEquals("30 g", food("Chicken korma", 480.0).helping(), "it only tastes like one")
        assertEquals("15 g", food("Goose fat", 898.0).helping())
    }

    @Test
    fun `drinks are had by the glass whatever they taste of`() {
        assertEquals("330 g", food("Sparkling cherry", 5.0).helping())
        assertEquals("80 ml", food("Vanilla ice cream", 200.0, isLiquid = true).helping(), "sold by volume, but not drunk")
        assertEquals("250 ml", food("Cloudy mango", 20.0, isLiquid = true).helping())
        assertEquals("330 ml", food("Diet cola", 1.0, isLiquid = true).helping())
        assertEquals("250 ml", food("Gin and tonic", 60.0, isLiquid = true).helping(), "mixed, not neat")
        assertEquals("65 ml", food("Yakult", 66.0, isLiquid = true).helping(), "a very small bottle")
    }

    @Test
    fun `one egg is one, and eggs are two`() {
        val egg = food("Egg", 140.0, key = "cofid:egg", pieces = listOf(Piece("Medium egg", 50.0), Piece("Large egg", 57.0)))
        assertEquals("1 Medium egg", egg.helping("egg"))
        assertEquals("2 Medium egg", egg.helping("eggs"))
        assertEquals("1 Medium egg", egg.helping("an egg"))
    }

    @Test
    fun `small things in the plural are two at least, unless somebody may just be looking for them`() {
        fun of(name: String, vararg pieces: Pair<String, Double>) = food(name, 200.0, pieces = pieces.map { (label, grams) -> Piece(label, grams) })
        val mincePie = of("Mince pie", "Mince pie" to 55.0)
        assertEquals("2 Mince pie", mincePie.helping("mince pies"))
        assertEquals("1 Mince pie", mincePie.helping("a mince pie"))
        assertEquals("1 Mince pies", of("Mince pies", "Mince pies" to 55.0).helping("mince pies"), "the piece is a pack of them")
        assertEquals("5 Canape", of("Canape", "Canape" to 10.0).helping("canapes"))
        assertEquals("1 Medium banana", of("Banana", "Medium banana" to 100.0).helping("bananas"))
        val scanned = of("Mini Rolls", "Roll" to 26.0)
        assertEquals("1 Roll", UsualHelping.of(scanned, scanned.defaultState, MeasureCatalog.forFood(scanned, scanned.defaultState)).let { "${Amounts.format(it.quantity)} ${it.measure.label}" })
    }

    @Test
    fun `the piece that was named is meant`() {
        val chicken = food("Breaded chicken", 250.0, key = "cofid:breaded-chicken", pieces = listOf(Piece("Nugget", 18.0), Piece("Goujon", 30.0)))
        assertEquals("6 Nugget", chicken.helping("chicken"))
        assertEquals("4 Goujon", chicken.helping("chicken goujons"))
        assertEquals("1 Goujon", chicken.helping("chicken goujon"))
    }

    @Test
    fun `about a usual helping is counted in the pieces a product is called after`() {
        assertEquals("1 Almond slice", food("Almond slices", 420.0).helping("almond slice"))
        assertEquals("2 Almond slice", food("Almond slices", 420.0).helping("almond slices"))
        assertEquals("3 Hash brown", food("Hash browns", 190.0).helping("hash browns"))
    }
}
