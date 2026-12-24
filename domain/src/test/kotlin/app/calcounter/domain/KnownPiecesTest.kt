package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class KnownPiecesTest {
    private fun food(name: String, kcal: Double = 250.0, label: String? = null, serving: Double? = null, pack: Double? = null) = Food(
        key = "off:1", name = name, barcode = "1", category = "X", states = listOf(FoodState(null, StateKind.AsEaten, Nutrients(kcal, 8.0, 20.0, 10.0))),
        servingGrams = serving, servingLabel = label, packGrams = pack,
    )

    private fun printed(label: String, serving: Double) = KnownPieces.printedOn(food("Something", label = label, serving = serving))?.let { "${it.name} ${Amounts.format(it.grams)}" }

    private fun Food.having(said: String): String {
        val amount = MealText.read(said).single().food()!!.amount
        return SaidMeasure.find(this, defaultState, amount, name, MeasureCatalog.forFood(this, defaultState))?.let { "${Amounts.format(it.quantity)} ${it.measure.label}, ${Amounts.format(it.grams)} g" } ?: "nothing"
    }

    @Test
    fun `a pack that counts its pieces says what one weighs`() {
        assertEquals("Meatball 17.5", printed("4 Meatballs (70 G)", 70.0))
        assertEquals("Gyoza 20", printed("5 Gyoza (100 G)", 100.0))
        assertEquals("Biscuit 12.5", printed("25 g (2 biscuits)", 25.0))
        assertEquals("Pizza 390", printed("1/2 Pizza (195 G)", 195.0))
        assertEquals("Tin 400", printed("half a tin (200g)", 200.0))
        assertEquals("Chicken breast fillet 135", printed("1 Typical Chicken Breast Fillet (135 G)", 135.0))
        assertEquals("Slice 44", printed("1 slice of bread 44g", 44.0))
    }

    @Test
    fun `a pack that's named after its number of pieces is shared out between them`() {
        fun oneOf(name: String, pack: Double?) = KnownPieces.oneOfPack(food(name, pack = pack))?.let { "${it.name} ${Amounts.format(it.grams)}" }
        assertEquals("Slice 35", oneOf("6 Almond Slices", 210.0))
        assertEquals("Sausage 56.8", oneOf("8 Pork Sausages with herbs", 454.0))
        assertEquals("Egg 113", oneOf("2 Scotch Eggs", 226.0))
        assertEquals(null, oneOf("6 Almond Slices", null))
        assertEquals(null, oneOf("6 Seed Rolls", 300.0), "six kinds of seed")
        assertEquals(null, oneOf("4 Cheese Pizza", 340.0), "one pizza")
        assertEquals(null, oneOf("99 Flakes", 100.0), "too small to be true")
        val slice = MeasureCatalog.forFood(food("6 Almond Slices", pack = 210.0), food("x").defaultState).single { it.label == "Slice" }
        assertEquals(MeasurePrecision.Typical, slice.precision, "worked out, not printed")
    }

    @Test
    fun `a label without pieces says nothing`() {
        listOf("1 Portion (30 G)", "30g", "100 Ml", "1 Half Pack (180 G)", "2 g twist", "1/0 pizza", "0 bars", "1 Burger (100g)", "", "about 3").forEach { assertEquals(null, printed(it, 100.0), it) }
    }

    @Test
    fun `a serving that is one piece is called by its name`() {
        val measures = MeasureCatalog.forFood(food("Protein flapjack", label = "1 Bar (42 G)", serving = 42.0, pack = 210.0), food("x").defaultState)
        assertEquals(listOf("Bar", "Whole pack"), measures.filter { it.precision == MeasurePrecision.Exact && !it.isWeight }.map { it.label })
        assertEquals("serving", measures.first { it.label == "Bar" }.id, "past entries still find it")
    }

    @Test
    fun `several are counted in pieces and not in servings of 100 g`() {
        assertEquals("8 Dough ball, 96 g", food("Dough Balls", 280.0, "1 Portion (100 G)", 100.0).having("8 dough balls"))
        assertEquals("3 Fish finger, 90 g", food("Fish Fingers", 200.0, "4 Fish Fingers (120 G)", 120.0).having("3 fish fingers"))
        assertEquals("2 Bag, 50 g", food("Salted crisps", 520.0, "1 Bag (25 G)", 25.0).having("2 salted crisps"))
        assertEquals("2 Serving, 220 g", food("Tomato sauce for pasta", 50.0, "0.25 Jar (110 G)", 110.0).having("2 tomato sauce for pasta"), "not two jars")
        assertEquals("1 Jar, 440 g", food("Tomato sauce for pasta", 50.0, "0.25 Jar (110 G)", 110.0).having("a jar of tomato sauce for pasta"))
        assertEquals("2 Slice, 88 g", food("Medium white bread", 240.0).having("2 slices of medium white bread"))
        assertEquals("2 Mini muffin, 52 g", food("Mini choc chip muffins", 400.0).having("2 mini choc chip muffins"))
    }

    @Test
    fun `a whole cake is eaten by the slice, and half a pizza is not half a slice`() {
        assertEquals("1 Slice, 60 g", food("Chocolate yule log", 465.0, "1 Log (472 G)", 472.0).having("a slice of chocolate yule log"))
        assertEquals("80 g, 80 g", food("Stonebaked pizza", 240.0, "1/2 Pizza (195 G)", 195.0).having("a slice of stonebaked pizza"))
        assertEquals("0.5 Pizza, 195 g", food("Stonebaked pizza", 240.0, "1/2 Pizza (195 G)", 195.0).having("half a stonebaked pizza"))
        assertEquals("0.5 Serving, 22 g", food("Medium white bread", 240.0, "1 Portion (44 G)", 44.0).having("half a medium white bread"))
    }

    @Test
    fun `only what is eaten by the piece has typical pieces`() {
        fun typical(name: String) = KnownPieces.typicalOf(food(name))?.name
        assertEquals("Cookie", typical("Triple chocolate cookies"))
        assertEquals(null, typical("Cookies & cream ice cream"))
        assertEquals(null, typical("Cookie dough"))
        assertEquals("Meatball", typical("Swedish style meatballs"))
        assertEquals(null, typical("Meatball marinara sub"))
        assertEquals("Slice", typical("Mature cheddar"))
        assertEquals("Oyster", typical("Rock oysters"))
        assertEquals(null, typical("Oyster sauce"))
        assertEquals("Lychee", typical("Lychees"))
        assertEquals(null, typical("Grated mature cheddar"))
    }
}
