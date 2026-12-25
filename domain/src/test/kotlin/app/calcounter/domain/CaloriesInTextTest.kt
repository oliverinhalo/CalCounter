package app.calcounter.domain

import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals

class CaloriesInTextTest {
    /** "1240 fish and chips (+ peas)": the calories, the last food, and what else they could include. */
    private fun read(text: String): String {
        val line = CaloriesInText.read(text)
        val dishes = line.counted.map { said -> "${said.kcal.roundToInt()} ${said.readings.first().dish}" + if (said.readings.size > 1) " (or ${said.readings.drop(1).joinToString(" / ") { it.dish }})" else "" }
        return (dishes + line.after.trim(' ', ',').takeIf { it.isNotEmpty() }?.let { "+ $it" }).filterNotNull().joinToString("; ")
    }

    private fun check(vararg expected: Pair<String, String>) = assertEquals(expected.toMap(), expected.associate { (text, _) -> text to read(text) })

    @Test
    fun `calories count for the whole dish`() = check(
        "fish and chips 1240 kcal" to "1240 fish and chips",
        "burger with bacon and cheese, 850 calories" to "850 burger with bacon and cheese",
        "lunch out 650 kcal" to "650 lunch out",
        "650 kcal" to "650 ",
        "snack (200 calories)" to "200 snack",
        "chicken 300 kcal and rice" to "300 chicken; + and rice",
    )

    @Test
    fun `however a menu writes them`() = check(
        "fish and chips 1,240 kcal" to "1240 fish and chips",
        "fish and chips (1240kcal)" to "1240 fish and chips",
        "fish and chips - 1240 kcal" to "1240 fish and chips",
        "fish and chips 5188kJ/1240kcal" to "1240 fish and chips",
        "fish and chips 1240 kcal / 5188 kJ" to "1240 fish and chips",
        "fish and chips 5188 kj" to "1240 fish and chips",
        "fish and chips about 1200 cals" to "1200 fish and chips",
        "1040 kcal cheeseburger" to "1040 cheeseburger",
        "300kcal of cake" to "300 cake",
    )

    @Test
    fun `calories are followed while they're typed`() = check(
        "fish and chips 1240 k" to "1240 fish and chips",
        "fish and chips 1240 kc" to "1240 fish and chips",
        "fish and chips 1240 kca" to "1240 fish and chips",
        "fish and chips 1240 calor" to "1240 fish and chips",
        "fish and chips 1240" to "+ fish and chips 1240",
        "7up 1 k" to "+ 7up 1 k",
    )

    @Test
    fun `several dishes keep their own calories`() = check(
        "burger 850 kcal, fries 400 kcal" to "850 burger; 400 fries",
        "burger 850 kcal and fries 400 kcal and a coke" to "850 burger; 400 fries; + and a coke",
        "850 kcal burger and 400 kcal fries" to "850 burger; 400 fries",
    )

    @Test
    fun `the food before may be part of the dish`() = check(
        "steak, chips and peas 950 kcal" to "950 chips and peas (or steak, chips and peas)",
        "a burger and a coke 139 kcal" to "139 coke (or burger and a coke)",
        "200g rice, cake 400 kcal" to "400 cake",
    )

    @Test
    fun `calories of one are multiplied`() = check(
        "2 cookies 210 kcal each" to "420 2 cookies",
        "3 tacos at 180 kcal each and a beer" to "540 3 tacos; + and a beer",
        "a cookie 210 kcal each" to "210 cookie",
    )

    @Test
    fun `calories in a name are those of one`() = check(
        "3 100 calorie bars" to "300 3 bars",
        "fibre one 90 calorie bar" to "90 fibre one bar",
        "coffee and a 90 calorie bar" to "90 bar",
        "a 500 calorie meal, an apple" to "500 meal; + an apple",
    )

    @Test
    fun `words about the calories aren't food`() = check(
        "pizza 900 kcal in total" to "900 pizza",
        "pizza 900 kcal from the menu, a coke" to "900 pizza; + a coke",
        "i had a pizza for 900 kcal" to "900 pizza",
    )

    @Test
    fun `without calories a line stays as it was typed`() = check("200g Chicken, 1,5 l water" to "+ 200g Chicken, 1,5 l water", "calorie free syrup" to "+ calorie free syrup")
}
