package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoTest {
    private val brands = Brands(listOf("Walkers", "Cadbury", "Cadbury Dairy Milk", "Greggs", "M&S", "Kellogg’s", "Cook", "KP"))

    private fun line(text: String, x: Int, y: Int, height: Int = 20) = TextBox(text, x - 50f, y - height / 2f, x + 50f, y + height / 2f)

    private fun product(name: String, brand: String, kcal: Double = 520.0, serving: Double? = null, pack: Double? = null, category: String = "SNA") =
        Food("off:$name", name, brand, category = category, states = listOf(FoodState(null, StateKind.AsEaten, Nutrients(kcal, 6.0, 52.0, 30.0))), servingGrams = serving, packGrams = pack)

    @Test
    fun `a name is known by its brand and what comes after it`() {
        assertEquals(listOf("buttons", "cashew nuts", null, null), listOf("Cadbury Dairy Milk buttons", "KP cashew nuts", "cashew nuts", "KP").map(brands::withoutBrandInFront))
        assertEquals(listOf(true, true, false), listOf("kelloggs", "Marks & Spencer", "cashew").map { it in brands })
    }

    @Test
    fun `a detailed reply is read and its weights are put in order`() {
        val foods = DetailedPhotoReply.parse(
            """Here you go: {"items":[{"name":"white rice","number":0,"on_pack":"","cooked":true,"grams_low":220,"grams":180,"grams_high":140,
            "kcal_per_100g":130,"protein_per_100g":2.7,"carbs_per_100g":28,"fat_per_100g":0.3},
            {"name":"crisps","number":2,"on_pack":"Walkers Ready Salted","cooked":false,"grams_low":25,"grams":25,"grams_high":25,"kcal_per_100g":5300,"protein_per_100g":1,"carbs_per_100g":1,"fat_per_100g":1},
            {"name":"mystery","grams_low":0,"grams":0,"grams_high":0,"kcal_per_100g":1,"protein_per_100g":1,"carbs_per_100g":1,"fat_per_100g":1}]}""",
        )
        val (rice, crisps) = foods
        assertEquals(2, foods.size)
        assertEquals(SeenFood("white rice", null, null, true, 180.0, 140.0..220.0, Nutrients(130.0, 2.7, 28.0, 0.3)), rice)
        assertEquals(2, crisps.number)
        assertEquals("Walkers Ready Salted", crisps.onPack)
        assertNull(crisps.per100)
        assertFailsWith<IllegalArgumentException> { DetailedPhotoReply.parse("Sorry, no.") }
    }

    @Test
    fun `short answers are read line by line, even when the last one broke off`() {
        val named = ShortPhotoReply.parse("Here are the foods:\n1 | Walkers Cheese & Onion | - | 25 g\n**2** | - | cooked | 120\n9 | Mars | - | 50\n3 | Greggs", namedCount = 3)
        assertEquals(listOf(1, 2, 3), named.map { it.number })
        assertEquals(listOf("Walkers Cheese & Onion", null, "Greggs"), named.map { it.onPack })
        assertEquals(listOf(25.0, 120.0, null), named.map { it.grams })
        assertEquals(listOf(null, true, null), named.map { it.isCooked })

        val unnamed = ShortPhotoReply.parse("name | brand and flavour | raw or cooked | grams\n|---|---|---|---|\n| white rice | - | cooked | 180 |\n- cola | Coca-Cola | - | 330ml\nThat's all.", namedCount = 0)
        assertEquals(listOf("white rice", "cola"), unnamed.map { it.name })
        assertEquals(listOf(180.0, 330.0), unnamed.map { it.grams })
        assertTrue(ShortPhotoReply.parse("I can't see any food.", namedCount = 2).isEmpty())
    }

    @Test
    fun `a question names the foods and what was read on their packs`() {
        val question = PhotoQuestion(listOf("crisps", "sausage roll"), 27, listOf("WALKERS", "Greggs"))
        for (text in listOf(question.inShort(), question.inDetail())) {
            assertTrue("1. crisps\n2. sausage roll\n" in text)
            assertTrue("WALKERS, Greggs" in text)
            assertTrue("27 cm" in text)
        }
        val open = PhotoQuestion(emptyList(), 27)
        assertFalse("Text" in open.inShort())
        assertTrue(open.inShort().length < 600, "A small model does worse with a long question")
    }

    @Test
    fun `brands are found in any spelling, and ordinary words are none`() {
        assertEquals(listOf("Walkers"), brands.findIn("WALKER'S"))
        assertEquals(listOf("Cadbury Dairy Milk"), brands.findIn("Cadbury DAIRY MILK 45g"))
        assertEquals(listOf("M&S", "KP"), brands.findIn("M&S and KP nuts"))
        assertEquals(listOf("Kellogg’s"), brands.findIn("Kelloggs"))
        assertTrue(brands.findIn("cook from frozen").isEmpty())
    }

    @Test
    fun `net weights are told from the nutrition on a pack`() {
        assertEquals(25.0, PackText.weightIn("6 x 25g"))
        assertEquals(32.5, PackText.weightIn("32,5 g"))
        assertEquals(330.0, PackText.weightIn("330 ml e"))
        assertEquals(1500.0, PackText.weightIn("1.5L"))
        assertEquals(330.0, PackText.weightIn("33cl"))
        assertNull(PackText.weightIn("0.8g"))
        assertNull(PackText.weightIn("5G network, 100 grapes"))
        val pack = PackText(listOf(line("Walkers", 100, 100, 60), line("Energy per 100g", 100, 200), line("of which sugars 12g", 100, 230), line("32.5g e", 100, 300)))
        val brand = pack.brands(brands).single()
        assertEquals(32.5, pack.weightBeside(brand, listOf(brand)))
    }

    @Test
    fun `with several packs a weight belongs to the nearest brand`() {
        val pack = PackText(listOf(line("Walkers", 100, 100), line("25g", 110, 300), line("Cadbury", 600, 100), line("45g", 600, 320), line("Greggs", 1100, 100)))
        val printed = pack.brands(brands)
        assertEquals(mapOf("Walkers" to 25.0, "Cadbury" to 45.0, "Greggs" to null), printed.associate { it.name to pack.weightBeside(it, printed) })
    }

    @Test
    fun `the flavour that was read decides between the products of a brand`() {
        val match = ProductMatch("crisps", null, "Walkers", setOf("walkers", "cheese", "onion")) { 25.0 }
        val salted = assertNotNull(match.score(product("Ready Salted Crisps", "Walkers", pack = 25.0)))
        val cheese = assertNotNull(match.score(product("Cheese & Onion Flavour Crisps", "Walkers", pack = 25.0)))
        val sharing = assertNotNull(match.score(product("Cheese & Onion Flavour Crisps", "Walkers", pack = 150.0)))
        assertTrue(cheese > sharing && sharing > salted)
        assertNull(match.score(product("Cheese & Onion Crisps", "Tesco")))
    }

    @Test
    fun `a brand's other kinds of food are never what was named`() {
        assertNull(ProductMatch("sausage roll", null, "Walkers", emptySet()) { null }.score(product("Sausage Roll Flavour Crisps", "Walkers")))
        assertNull(ProductMatch("chocolate", null, "Galaxy", emptySet()) { null }.score(product("Galaxy Hot Chocolate", "Galaxy", 390.0, category = "P")))
        assertNotNull(ProductMatch("chocolate", null, "Galaxy", emptySet()) { null }.score(product("Smooth Milk", "Galaxy", 546.0, category = "SEA")))
    }

    @Test
    fun `an estimate means the size that is closest to it`() {
        val roll = Food("cofid:sausage-roll", "Sausage roll", states = listOf(FoodState(null, StateKind.AsEaten, Nutrients(340.0, 8.0, 25.0, 23.0))), pieces = listOf(Piece("Mini roll", 15.0), Piece("Medium roll", 60.0), Piece("Large roll", 105.0)))
        fun sizeOf(food: Food, grams: Double) = PhotoSize.nearest(MeasureCatalog.forFood(food, food.defaultState), grams, grams * 0.6..grams * 1.6).let { it.measure.label to it.quantity }
        assertEquals("Large roll" to 1.0, sizeOf(roll, 95.0))
        assertEquals("Mini roll" to 3.0, sizeOf(roll, 45.0))
        val rice = Food("cofid:rice", "White rice", category = "AC", states = listOf(FoodState("Cooked", StateKind.Cooked, Nutrients(130.0, 2.7, 28.0, 0.3))), pieces = listOf(Piece("Microwave pouch", 250.0)))
        assertEquals("g" to 180.0, sizeOf(rice, 178.0))
        assertEquals("Whole pack" to 1.0, sizeOf(product("Crisps", "Walkers", pack = 25.0), 40.0))
    }

    @Test
    fun `a small pack is what was had, and a sharing pack isn't`() {
        val small = product("Crisps", "Walkers", serving = 25.0)
        assertEquals("Serving", PhotoSize.ofPack(small, MeasureCatalog.forFood(small, small.defaultState), 25.0)?.measure?.label)
        assertEquals(32.5, PhotoSize.ofPack(small, MeasureCatalog.forFood(small, small.defaultState), 32.5)?.grams)
        assertNull(PhotoSize.ofPack(small, MeasureCatalog.forFood(small, small.defaultState), 175.0))
    }
}
