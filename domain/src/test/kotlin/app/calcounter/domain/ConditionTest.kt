package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConditionTest {
    private fun food(vararg labels: String) = Food(
        key = "cofid:food", name = "Food",
        states = labels.map { FoodState(it, if (it == "Raw") StateKind.Uncooked else StateKind.Cooked, Nutrients(100.0, 10.0, 10.0, 2.0)) },
    )

    private fun closest(food: Food, word: String) = Condition.closestStateOf(food, word)?.label

    @Test
    fun `the closest way of cooking uses the same kind of heat`() {
        val thighs = food("Raw", "Casseroled", "Roasted")
        assertEquals("Roasted", closest(thighs, "grilled"))
        assertEquals("Roasted", closest(thighs, "baked"))
        assertEquals("Casseroled", closest(thighs, "boiled"))
        assertEquals("Steamed", closest(food("Raw", "Boiled", "Steamed"), "poached"))
    }

    @Test
    fun `boiled carrots say nothing about roasted or fried ones`() {
        val carrots = food("Raw", "Boiled")
        assertNull(closest(carrots, "roasted"))
        assertNull(closest(carrots, "fried"))
        assertNull(closest(food("Raw", "Roasted"), "fried"))
    }

    @Test
    fun `toasting only takes water out`() = assertEquals("Fresh", closest(food("Fresh", "Fried"), "toasted"))

    @Test
    fun `a way of cooking is no food, but toast is`() {
        assertTrue(listOf("grilled", "raw", "roast", "toasted").all(Condition::isNoFood))
        assertTrue(listOf("toast", "chicken", "").none(Condition::isNoFood))
    }

    @Test
    fun `a food nobody has measured like that is cooked at home`() {
        val liver = MealText.read("150g grilled liver").single().food()?.cookedAtHome()
        assertEquals("liver", liver?.name)
        assertEquals(CookingMethod.Grill, liver?.cooking?.method)
        assertEquals("grilled liver", liver?.nameWithCooking)
        assertEquals(true, SaidFood("fried salmon").cookedAtHome()?.cooking?.isAnyPan)
        assertNull(SaidFood("salmon").cookedAtHome())
        assertNull(SaidFood("smoked salmon").cookedAtHome())
    }

    @Test
    fun `a cut belongs to the animal before it`() {
        assertTrue(CutsOfMeat.isCutOf("lamb", "shanks"))
        assertTrue(CutsOfMeat.isCutOf("chicken", "leg"))
        assertTrue(listOf("chicken" to "chips", "steak" to "breast", "beef" to "gravy").none { (animal, cut) -> CutsOfMeat.isCutOf(animal, cut) })
    }
}
