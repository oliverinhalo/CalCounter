package app.calcounter.domain

import app.calcounter.domain.WhatFits.Dish
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WhatFitsTest {
    @Test
    fun `the last meal gets all that is left`() = assertEquals(640.0, WhatFits.budget(640.0, usualKcalStillToEat = 700.0, usualKcalOfLaterMeals = emptyList()))

    @Test
    fun `meals to come get their usual share`() {
        assertEquals(500.0, WhatFits.budget(1500.0, usualKcalStillToEat = 400.0, usualKcalOfLaterMeals = listOf(600.0, 200.0)), 1e-9)
        assertTrue(WhatFits.budget(2000.0, usualKcalStillToEat = -50.0, usualKcalOfLaterMeals = listOf(500.0)) > 150, "a second helping isn't ruled out")
    }

    @Test
    fun `there is always room for a bite`() {
        assertEquals(100.0, WhatFits.budget(-120.0, usualKcalStillToEat = 400.0, usualKcalOfLaterMeals = listOf(300.0)))
        assertEquals(100.0, WhatFits.budget(150.0, usualKcalStillToEat = 50.0, usualKcalOfLaterMeals = listOf(500.0)))
        assertEquals(70.0, WhatFits.budget(70.0, usualKcalStillToEat = 50.0, usualKcalOfLaterMeals = listOf(500.0)))
    }

    @Test
    fun `butter and coffee aren't something to eat`() {
        assertEquals(listOf("Banana"), listOf("Banana", "Butter, salted", "Olive oil", "Tomato ketchup", "Mayonnaise").filter(WhatFits::isEatenByItself))
        assertEquals(emptyList(), WhatFits.best(listOf(Dish("coffee", 7.0, 0.5, 90)), budget = 500.0, missingProtein = 0.0, areMeals = false))
    }

    @Test
    fun `a meal's usual size comes from the diary once there is enough of it`() {
        assertEquals(700.0, WhatFits.usualKcal(listOf(100.0, 150.0), shareOfGoal = 0.35, goal = 2000.0), 1e-9)
        assertEquals(500.0, WhatFits.usualKcal(listOf(480.0, 1500.0, 500.0), shareOfGoal = 0.35, goal = 2000.0))
    }

    @Test
    fun `too much is left out, and missing protein counts`() {
        val dishes = listOf(Dish("pizza", 1100.0, 40.0, 9), Dish("salad", 250.0, 6.0, 2), Dish("chicken and rice", 610.0, 48.0, 2), Dish("pasta", 620.0, 18.0, 2))
        assertEquals(listOf("chicken and rice", "pasta", "salad"), WhatFits.best(dishes, budget = 640.0, missingProtein = 45.0, areMeals = true))
        assertEquals("pasta", WhatFits.best(dishes, budget = 640.0, missingProtein = 0.0, areMeals = true).first(), "it uses a little more of what is left")
    }

    @Test
    fun `a habit wins among foods`() {
        val dishes = listOf(Dish("crisps", 180.0, 2.0, 1), Dish("apple", 53.0, 0.5, 30))
        assertEquals(listOf("apple", "crisps"), WhatFits.best(dishes, budget = 200.0, missingProtein = 0.0, areMeals = false))
    }

    @Test
    fun `other days keep the protein`() {
        val usual = Goals(kcal = 2000, protein = 150, carbs = 200, fat = 67)
        val more = usual.withEnergy(2700)
        assertEquals(Goals(kcal = 2700, protein = 150, carbs = 300, fat = 101), more)
        assertEquals(more.kcal.toDouble(), more.kcalFromMacros.toDouble(), 25.0)
        assertEquals(usual, usual.withEnergy(2000))
        assertEquals(0, usual.withEnergy(500).carbs, "never less than nothing")
    }
}
