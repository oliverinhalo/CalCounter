package app.calcounter

import app.calcounter.data.QuickCalories
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.domain.Nutrients
import app.calcounter.ui.diary.DayNutrient
import app.calcounter.ui.diary.NutrientSources
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class DayNutrientsTest {
    private fun food(name: String, protein: Double, salt: Double? = null) = quick(name, protein, salt).copy(foodKey = "cofid:$name")
    private fun quick(name: String, protein: Double = 0.0, salt: Double? = null): DiaryEntryEntity =
        QuickCalories.entry(name, Nutrients(100.0, protein, 0.0, 0.0, salt = salt), LocalDate.of(2026, 12, 24), mealId = 1)

    @Test
    fun `foods come in the order of what they gave, each only once`() {
        val sources = NutrientSources(listOf(food("Egg", 7.0), food("Chicken", 40.0), food("Apple", 0.0), food("Egg", 7.0)), DayNutrient.Protein)
        assertEquals(listOf("Chicken" to 40.0, "Egg" to 14.0), sources.foods)
        assertEquals(54.0, sources.grams)
        assertEquals(emptyList(), sources.notStated)
    }

    @Test
    fun `foods that don't say how much they have are named`() {
        val day = listOf(food("Bread", 8.0, salt = 1.2), food("Curry", 20.0), quick("Work canteen"))
        val salt = NutrientSources(day, DayNutrient.Salt)
        assertEquals(1.2, salt.grams)
        assertEquals(listOf("Curry", "Work canteen"), salt.notStated)
        assertEquals(listOf("Work canteen"), NutrientSources(day, DayNutrient.Protein).notStated)
        assertEquals(null, NutrientSources(day.drop(1), DayNutrient.Salt).grams, "nothing known isn't zero")
        assertEquals(0.0, NutrientSources(emptyList(), DayNutrient.Salt).grams)
    }

    @Test
    fun `quick calories with the protein stated count as stated`() {
        val sources = NutrientSources(listOf(quick("Work canteen", protein = 28.0)), DayNutrient.Protein)
        assertEquals(listOf("Work canteen" to 28.0), sources.foods)
        assertEquals(emptyList(), sources.notStated)
    }
}
