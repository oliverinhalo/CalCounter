package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LinksGoalsAmountsTest {
    @Test
    fun `a page keeps its identity without tracking but not without its product number`() {
        fun identity(url: String) = SharedLink.parse(url)!!.identity
        assertEquals(identity("https://www.ocado.com/products/beans-123"), identity("https://www.ocado.com/products/beans-123/?utm_source=app&srsltid=x#reviews"))
        assertNotEquals(identity("https://shop.example/item?id=1"), identity("https://shop.example/item?id=2"))
        assertEquals(identity("https://shop.example/item?a=1&id=2"), identity("https://shop.example/item?id=2&a=1"))
    }

    @Test
    fun `an Ocado link gives shop and name`() {
        val link = SharedLink.parse("Check out Heinz Baked Beans 415g https://www.ocado.com/products/heinz-baked-beans-12345011")!!
        assertEquals("Ocado", link.shop)
        assertEquals("Heinz Baked Beans", link.guessedName)
    }

    @Test
    fun `the name comes from the address when nothing else is shared`() {
        val link = SharedLink.parse("https://www.ocado.com/products/warburtons-toastie-thick-sliced-white/68518011?ref=x")!!
        assertEquals("warburtons toastie thick sliced white", link.guessedName)
        assertNull(SharedLink.parse("no link here"))
    }

    @Test
    fun `product pages combine structured data and the visible table`() {
        val product = ProductPageParser.parse(
            WebPage(
                title = "Heinz Beanz 415g | Ocado",
                text = "Reviews 4.5 out of 5\nNutritional information\nTypical Values\tper 100g\nEnergy\t336kJ/79kcal\nFat\t0.2g\nCarbohydrate\t12.5g\nFibre\t3.7g\nProtein\t4.7g",
                jsonLd = listOf("""{"@graph":[{"@type":"Product","name":"Heinz Beanz 415g","brand":{"@type":"Brand","name":"Heinz"},"gtin13":"5000157024671"}]}""", "not json"),
            ),
        )
        assertEquals("Heinz Beanz", product.name)
        assertEquals("Heinz", product.brand)
        assertEquals("5000157024671", product.barcode)
        assertEquals(415.0, product.packGrams)
        assertTrue(product.reading.isTrustworthy)
    }

    @Test
    fun `pack sizes handle multipacks and units`() {
        assertEquals(500.0, ProductPageParser.packGrams("Yogurt 4 x 125g"))
        assertEquals(1500.0, ProductPageParser.packGrams("Cola 1.5L"))
        assertNull(ProductPageParser.packGrams("Bananas"))
    }

    @Test
    fun `goal suggestion follows Mifflin St Jeor and never drops below resting energy`() {
        val profile = BodyProfile(Sex.Male, 30, 180.0, 80.0, Activity.Moderate, Pace.Maintain)
        assertEquals(1780.0, GoalCalculator.restingEnergy(profile), 0.01)
        val goals = GoalCalculator.suggest(profile)
        assertEquals(2760, goals.kcal)
        assertEquals(goals.kcal.toDouble(), goals.kcalFromMacros.toDouble(), 12.0)
        val low = GoalCalculator.suggest(BodyProfile(Sex.Female, 60, 150.0, 48.0, Activity.Sedentary, Pace.LoseFaster))
        assertEquals(1200, low.kcal)
    }

    @Test
    fun `amounts accept what people type`() {
        assertEquals(1.5, Amounts.parse("1 1/2"))
        assertEquals(1.5, Amounts.parse("1½"))
        assertEquals(0.5, Amounts.parse("½"))
        assertEquals(1.5, Amounts.parse("1,5"))
        listOf("", "abc", "0", "-3", "1/0", "NaN", "Infinity").forEach { assertNull(Amounts.parse(it), it) }
    }

    @Test
    fun `sums are worked out while they are typed`() {
        mapOf(
            "512−476" to 36.0, "1250 - 380" to 870.0, "3×35" to 105.0, "250/4" to 62.5, "36.5÷2" to 18.25, "100+2*30" to 160.0, "½*150" to 75.0,
            "512−" to 512.0, "512−476×" to 36.0, "150" to 150.0, "1 1/2" to 1.5, "1,5+1½" to 3.0,
        ).forEach { (text, expected) -> assertEquals(expected, Amounts.sum(text) ?: 0.0, 1e-9, text) }
        listOf("", "−", "476−512", "5−5", "5−−3", "1.2.3", "4/0", "−20", "×3", "x", "2**3", "5−x").forEach { assertNull(Amounts.sum(it), it) }
    }

    @Test
    fun `amounts are shown without false precision`() {
        assertEquals("2", Amounts.format(2.0))
        assertEquals("0.25", Amounts.format(0.25))
        assertEquals("1.5", Amounts.format(1.5))
        assertEquals("218", Amounts.grams(217.6))
        assertEquals("7.5", Amounts.grams(7.4))
        assertEquals("1,250", Amounts.wholeNumber(1249.7))
    }

    @Test
    fun `photo replies are read and put in order`() {
        val items = PhotoReplyParser.parse(
            """Here you go: {"items":[{"name":"white rice","search_term":"white rice","cooked":true,"grams_low":220,"grams":180,"grams_high":140,
            "kcal_per_100g":130,"protein_per_100g":2.7,"carbs_per_100g":28,"fat_per_100g":0.3},
            {"name":"mystery","grams_low":0,"grams":0,"grams_high":0,"kcal_per_100g":1,"protein_per_100g":1,"carbs_per_100g":1,"fat_per_100g":1}]}""",
        )
        assertEquals(1, items.size)
        assertEquals("White rice", items[0].name)
        assertEquals(140.0, items[0].gramsLow)
        assertEquals(180.0, items[0].grams)
        assertEquals(220.0, items[0].gramsHigh)
        assertFailsWith<IllegalArgumentException> { PhotoReplyParser.parse("Sorry, no.") }
    }
}
