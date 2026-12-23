package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MealOrderTest {
    private fun order(text: String): MealOrder? = MealOrder.of(MealText.food(text)!!)

    private fun food(name: String, key: String, brand: String? = null, category: String = "MR") =
        Food(key, name, brand, category = category, states = listOf(FoodState(null, StateKind.AsEaten, Nutrients(250.0, 12.0, 25.0, 12.0))))

    @Test
    fun `the size belongs to the fries and the drink, wherever it was said`() {
        for (text in listOf("large big mac meal", "a large big mac meal", "big mac large meal")) {
            val order = order(text)!!
            assertEquals("big mac", order.main.name, text)
            assertEquals("large", order.fries("mcdonalds fries").amount.size, text)
            assertEquals("large", order.drink(said = null).amount.size, text)
            assertNull(order.main.amount.size, text)
        }
        assertEquals("medium", order("big mac meal")!!.size)
        assertEquals("medium", order("regular whopper meal")!!.size)
    }

    @Test
    fun `two meals are two of everything`() {
        val order = order("2 big mac meals")!!
        assertEquals(listOf(2.0, 2.0, 2.0), listOf(order.main, order.fries("fries"), order.drink(null)).map { it.amount.number })
    }

    @Test
    fun `a drink that was named keeps its own size, or gets the meal's`() {
        val order = order("large big mac meal")!!
        assertEquals("large", order.drink(MealText.food("a sprite")).amount.size)
        assertEquals("small", order.drink(MealText.food("small sprite")).amount.size)
    }

    @Test
    fun `a happy meal is small and has four nuggets`() {
        val nuggets = order("chicken nugget happy meal")!!
        assertEquals(SaidFood("mcnuggets", SaidAmount(4.0)), nuggets.main)
        assertEquals(SaidAmount(size = "small"), nuggets.fries("fries").amount)
        assertEquals("mcdonalds cheeseburger", order("happy meal")!!.main.name)
        assertEquals("small", order("a mcdonald's happy meal")!!.size)
    }

    @Test
    fun `other meals aren't ordered with fries`() {
        for (text in listOf("ready meal", "a meal deal", "evening meal", "oatmeal", "200g big mac meal", "a tin of steak meal")) assertNull(order(text), text)
    }

    @Test
    fun `only what such chains sell comes with fries`() {
        assertEquals("mcdonald's fries", MealOrder.friesWith(food("Big Mac", "menu:mcdonalds-big-mac", "McDonald's")))
        assertEquals("fries", MealOrder.friesWith(food("Beef burger", "cofid:beef-burger")))
        assertNull(MealOrder.friesWith(food("Chicken wrap", "menu:pret-chicken-wrap", "Pret")))
        assertNull(MealOrder.friesWith(food("Rump steak", "cofid:rump-steak")))
    }
}
