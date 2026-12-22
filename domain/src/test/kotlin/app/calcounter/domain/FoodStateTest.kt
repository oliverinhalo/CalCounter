package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FoodStateTest {
    private val rice = Food(
        key = "cofid:white-rice-basmati",
        name = "White rice, basmati",
        category = "AC",
        states = listOf(
            FoodState("Dry", StateKind.Uncooked, Nutrients(351.0, 8.1, 76.1, 0.5), 1.0),
            FoodState("Boiled", StateKind.Cooked, Nutrients(117.0, 2.8, 24.1, 0.7), 2.96),
        ),
    )

    private fun product(name: String, per100: Nutrients, category: String = "X") = Food(
        key = "off:1", name = name, category = category,
        states = listOf(FoodState(null, StateKind.AsEaten, per100, provenance = Provenance.Label)),
    )

    @Test
    fun `weights convert between dry and cooked in both directions`() {
        val (dry, boiled) = rice.states
        assertEquals(222.0, rice.convertGrams(75.0, dry, boiled)!!, 0.1)
        assertEquals(75.0, rice.convertGrams(222.0, boiled, dry)!!, 0.1)
        assertTrue(rice.hasCookingChoice)
    }

    @Test
    fun `the same portion has nearly the same energy whichever state is weighed`() {
        val (dry, boiled) = rice.states
        val fromDry = dry.per100.forGrams(75.0).kcal
        val fromBoiled = boiled.per100.forGrams(rice.convertGrams(75.0, dry, boiled)!!).kcal
        assertEquals(fromDry, fromBoiled, fromDry * 0.03)
    }

    @Test
    fun `packaged dry pasta gains a cooked state marked as converted`() {
        val pasta = CookingRules.withCookedState(product("Fusilli Pasta 500g", Nutrients(356.0, 12.0, 72.0, 1.5), "AD"))
        assertEquals(listOf("Dry", "Boiled"), pasta.states.map { it.label })
        assertEquals(Provenance.Converted, pasta.states[1].provenance)
        assertEquals(356.0 / 2.1, pasta.states[1].per100.kcal, 0.01)
    }

    @Test
    fun `raw chicken gains a cooked state but cooked chicken does not`() {
        val raw = CookingRules.withCookedState(product("British Chicken Breast Fillets", Nutrients(106.0, 24.0, 0.0, 1.1), "MA"))
        assertEquals(listOf("Raw", "Cooked"), raw.states.map { it.label })
        val slices = CookingRules.withCookedState(product("Roast Chicken Breast Slices", Nutrients(115.0, 24.0, 1.0, 1.6), "MA"))
        assertFalse(slices.hasCookingChoice)
    }

    @Test
    fun `foods that only mention an ingredient are left alone`() {
        listOf(
            product("Chicken & Rice Ready Meal", Nutrients(130.0, 9.0, 15.0, 3.0)),
            product("Pasta Sauce Tomato", Nutrients(50.0, 1.5, 8.0, 1.0)),
            product("Rice Cakes", Nutrients(380.0, 8.0, 80.0, 3.0)),
            product("Microwave Basmati Rice", Nutrients(150.0, 3.5, 30.0, 2.0)),
        ).forEach { assertFalse(CookingRules.withCookedState(it).hasCookingChoice, it.name) }
    }

    @Test
    fun `measures suit the food and its state`() {
        fun ids(food: Food, state: FoodState = food.defaultState) = MeasureCatalog.forFood(food, state).map { it.id }
        assertTrue("spoon-large" in ids(rice, rice.states[1]))
        assertFalse("chunk" in ids(rice, rice.states[1]))
        val beef = product("Rump steak", Nutrients(125.0, 22.0, 0.0, 4.1), "MAC")
        assertTrue("chunk" in ids(beef))
        assertFalse("spoon-large" in ids(beef))
        val milk = product("Semi skimmed milk", Nutrients(46.0, 3.5, 4.7, 1.7), "BA").copy(isLiquid = true)
        assertEquals("ml", ids(milk).first())
        assertTrue("splash" in ids(milk))
    }

    @Test
    fun `a large spoon of cooked rice is close to the published 40 g serving spoon`() {
        val spoon = MeasureCatalog.forFood(rice, rice.states[1]).first { it.id == "spoon-large" }
        assertEquals(40.0, spoon.grams, 5.0)
        assertEquals(MeasurePrecision.Rough, spoon.precision)
    }

    @Test
    fun `a calibration replaces the typical weight and becomes exact`() {
        val spoon = MeasureCatalog.forFood(rice, rice.states[1], mapOf("spoon-large" to 85.0, "g" to 9.0))
        assertEquals(85.0, spoon.first { it.id == "spoon-large" }.grams)
        assertEquals(MeasurePrecision.Exact, spoon.first { it.id == "spoon-large" }.precision)
        assertEquals(1.0, spoon.first { it.id == "g" }.grams)
    }

    @Test
    fun `cooked pieces are hidden for the raw state`() {
        val bacon = Food(
            key = "cofid:back-bacon", name = "Back bacon", category = "MAA",
            states = listOf(
                FoodState("Raw", StateKind.Uncooked, Nutrients(215.0, 16.5, 0.0, 16.5), 1.0),
                FoodState("Grilled", StateKind.Cooked, Nutrients(287.0, 23.2, 0.0, 21.6), 0.71),
            ),
            pieces = listOf(Piece("Rasher, raw", 38.0), Piece("Rasher, cooked", 25.0)),
        )
        assertEquals(listOf("Rasher, raw"), MeasureCatalog.forFood(bacon, bacon.states[0]).filter { it.id.startsWith("piece") }.map { it.label })
        assertEquals(listOf("Rasher, cooked"), MeasureCatalog.forFood(bacon, bacon.states[1]).filter { it.id.startsWith("piece") }.map { it.label })
    }

    @Test
    fun `a pouch of ready rice is never counted as dry rice`() {
        val pouched = rice.copy(pieces = listOf(Piece("Microwave pouch", 250.0)))
        assertEquals(listOf(false, true), pouched.states.map { state -> MeasureCatalog.forFood(pouched, state).any { it.id == "piece:Microwave pouch" } })
    }

    @Test
    fun `unknown nutrients stay unknown and known ones add up`() {
        val a = Nutrients(100.0, 1.0, 1.0, 1.0, salt = 0.5)
        val b = Nutrients(50.0, 1.0, 1.0, 1.0)
        assertEquals(0.5, listOf(a, b).total().salt)
        assertNull(listOf(a, b).total().fibre)
        assertNotNull((a * 2.0).salt)
    }
}
