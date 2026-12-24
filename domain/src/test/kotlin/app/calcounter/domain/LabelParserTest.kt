package app.calcounter.domain

import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LabelParserTest {
    /** Lays out a table the way a camera sees it: cells with positions, in arbitrary order. */
    private fun table(vararg rows: List<String>): List<TextBox> = rows.flatMapIndexed { y, row ->
        row.mapIndexedNotNull { x, text ->
            text.takeIf { it.isNotEmpty() }?.let { TextBox(it, x * 200f, y * 40f + x, x * 200f + 120, y * 40f + 30 + x) }
        }
    }.shuffled(kotlin.random.Random(7))

    private val expected = LabelReading(
        kcal = 250.0, protein = 8.0, carbs = 30.0, fat = 10.0, sugar = 5.0, saturates = 3.5, fibre = 4.0, salt = 1.1,
        servingGrams = 40.0,
    )

    @Test
    fun `reads the per 100 g column`() {
        val reading = LabelParser.parseBoxes(
            table(
                listOf("Typical values", "Per 100g", "Per 40g serving"),
                listOf("Energy", "1046kJ/250kcal", "418kJ/100kcal"),
                listOf("Fat", "10.0g", "4.0g"),
                listOf("of which saturates", "3.5g", "1.4g"),
                listOf("Carbohydrate", "30.0g", "12.0g"),
                listOf("of which sugars", "5.0g", "2.0g"),
                listOf("Fibre", "4.0g", "1.6g"),
                listOf("Protein", "8.0g", "3.2g"),
                listOf("Salt", "1.10g", "0.44g"),
            ),
        )
        assertEquals(expected, reading)
        assertTrue(reading.isTrustworthy)
    }

    @Test
    fun `a tilted table is read once it's level`() {
        val table = table(
            listOf("Typical values", "Per 100g", "Per 40g serving"), listOf("Energy", "1046kJ/250kcal", "418kJ/100kcal"), listOf("Fat", "10.0g", "4.0g"), listOf("of which saturates", "3.5g", "1.4g"),
            listOf("Carbohydrate", "30.0g", "12.0g"), listOf("of which sugars", "5.0g", "2.0g"), listOf("Fibre", "4.0g", "1.6g"), listOf("Protein", "8.0g", "3.2g"), listOf("Salt", "1.10g", "0.44g"),
        )
        for (degrees in listOf(-15, -6, 6, 15, 90)) {
            val angle = Math.toRadians(degrees.toDouble()).toFloat()
            val tilted = table.map { box ->
                SlantedLine(box.text, listOf(box.left to box.top, box.right to box.top, box.right to box.bottom, box.left to box.bottom).map { (x, y) -> SlantedLine.Corner(x * cos(angle) - y * sin(angle), x * sin(angle) + y * cos(angle)) })
            }
            assertEquals(expected, LabelParser.parseBoxes(levelled(tilted)), "$degrees degrees")
        }
    }

    @Test
    fun `finds the per 100 g column when the serving column comes first`() {
        val reading = LabelParser.parseBoxes(
            table(
                listOf("Typical values", "Per 40g serving", "Per 100g"),
                listOf("Energy", "418kJ/100kcal", "1046kJ/250kcal"),
                listOf("Fat", "4.0g", "10.0g"),
                listOf("Carbohydrate", "12.0g", "30.0g"),
                listOf("Protein", "3.2g", "8.0g"),
            ),
        )
        assertEquals(250.0, reading.kcal)
        assertEquals(10.0, reading.fat)
        assertEquals(30.0, reading.carbs)
    }

    @Test
    fun `repairs a g misread as 9 using the stated energy`() {
        val reading = LabelParser.parseBoxes(
            table(
                listOf("Typical values", "Per 100g"),
                listOf("Energy", "1046kJ/250kcal"),
                listOf("Fat", "109"),
                listOf("Carbohydrate", "30.09"),
                listOf("Protein", "8.09"),
                listOf("Fibre", "4.0g"),
            ),
        )
        assertEquals(10.0, reading.fat)
        assertEquals(30.0, reading.carbs)
        assertEquals(8.0, reading.protein)
        assertTrue(reading.isTrustworthy)
    }

    @Test
    fun `keeps a genuine final 9 when the energy supports it`() {
        val reading = LabelParser.parseBoxes(
            table(
                listOf("Per 100g"),
                listOf("Energy", "375kcal"),
                listOf("Fat", "3"),
                listOf("Carbohydrate", "69"),
                listOf("Protein", "18"),
            ),
        )
        assertEquals(69.0, reading.carbs)
    }

    @Test
    fun `reads energy split over two rows and less-than values`() {
        val reading = LabelParser.parseBoxes(
            table(
                listOf("Nutrition", "100g"),
                listOf("Energy kJ", "1,562 kJ"),
                listOf("Energy kcal", "368 kcal"),
                listOf("Fat", "0,5 g"),
                listOf("of which saturates", "<0.1g"),
                listOf("Carbohydrate", "80 g"),
                listOf("Protein", "9 g"),
                listOf("Salt", "Trace"),
            ),
        )
        assertEquals(368.0, reading.kcal)
        assertEquals(0.5, reading.fat)
        assertEquals(0.1, reading.saturates)
        assertEquals(0.0, reading.salt)
        assertEquals(9.0, reading.protein)
    }

    @Test
    fun `reads a web page table`() {
        val reading = LabelParser.parseText(
            """
            Typical Values	per 100g	per 1/2 can
            Energy	336kJ/79kcal	697kJ/164kcal
            Fat	0.2g	0.4g
            - of which saturates	<0.1g	0.1g
            Carbohydrate	12.5g	25.9g
            - of which sugars	4.7g	9.8g
            Fibre	3.7g	7.7g
            Protein	4.7g	9.7g
            Salt	0.6g	1.2g
            """.trimIndent(),
        )
        assertEquals(79.0, reading.kcal)
        assertEquals(12.5, reading.carbs)
        assertEquals(0.1, reading.saturates)
        assertTrue(reading.isTrustworthy)
    }

    @Test
    fun `reads a web page that puts every cell on its own line`() {
        val reading = LabelParser.parseText(
            "Typical Values\nPer 100g\nEnergy\n336kJ\n79kcal\nFat\n0.2g\nCarbohydrate\n12.5g\nFibre\n3.7g\nProtein\n4.7g",
        )
        assertEquals(79.0, reading.kcal)
        assertEquals(4.7, reading.protein)
        assertTrue(reading.isTrustworthy)
    }

    @Test
    fun `converts sodium and flags drinks`() {
        val reading = LabelParser.parseText("Per 100ml\nEnergy  180kJ / 42kcal\nFat  0g\nCarbohydrate  10.6g\nProtein  0g\nSodium  40mg")
        assertEquals(0.1, reading.salt!!, 1e-9)
        assertTrue(reading.isLiquid)
    }

    @Test
    fun `an incomplete table gives no usable nutrients`() {
        val reading = LabelParser.parseText("Energy 250kcal\nFat 10g")
        assertNull(reading.per100)
    }
}
