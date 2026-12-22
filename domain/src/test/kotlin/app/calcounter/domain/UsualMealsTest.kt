package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UsualMealsTest {
    private val porridge = setOf("oats", "milk", "banana")

    @Test
    fun `the meal had most often is found among others`() {
        val meals = listOf(setOf("toast", "egg"), porridge + "honey", porridge, setOf("croissant"), porridge, setOf("toast", "jam"))
        assertEquals(1, UsualMeals.mostTypical(meals))
    }

    @Test
    fun `twice isn't a habit`() = assertNull(UsualMeals.mostTypical(listOf(porridge, porridge, setOf("toast"))))

    @Test
    fun `nothing logged gives nothing`() = assertNull(UsualMeals.mostTypical(emptyList()))
}
