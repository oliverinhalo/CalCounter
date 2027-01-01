package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HalfTypedTest {
    @Test
    fun `a word that could become with, and, on or in is told apart`() {
        for ((typed, begun) in listOf("porridge w" to "w", "porridge wit" to "wit", "porridge with " to "with", "steak a" to "a", "2 eggs o" to "o", "salmon (tinned) i" to "i"))
            assertEquals(typed.trim().removeSuffix(" $begun") to begun, HalfTyped.joinAtEnd(typed)?.let { it.before to it.begun }, typed)
        for (typed in listOf("porridge", "w", "porridge wo", "eggs, w", "steak and b")) assertNull(HalfTyped.joinAtEnd(typed), typed)
    }

    @Test
    fun `the pan and the fat say nothing until they are there in full`() {
        val inFull = listOf(
            "steak in the oven", "salmon in the air fryer", "steak in a frying pan", "2 eggs in butter", "steak in 10g butter", "chicken in extra virgin olive oil", "sausages in a cast iron pan",
            "sausages on the grill", "burger on the barbecue", "chips in the deep fat fryer", "steak in goose fat",
        )
        for (typed in inFull) {
            val food = typed.replace(Regex(" (in|on) .*"), "")
            val shortest = typed.indexOf(" in ").coerceAtLeast(typed.indexOf(" on the") + 3) + 5
            for (end in shortest until typed.length) if (typed[end - 1] != ' ') assertEquals(food, HalfTyped.withoutCookingBegun(typed.take(end)), typed.take(end))
            assertEquals(typed, HalfTyped.withoutCookingBegun(typed))
            assertNotNull(MealText.read(typed.replace("on the", "in the")).single().food()?.cooking, typed)
        }
    }

    @Test
    fun `what isn't on its way to a pan stays`() {
        for (typed in listOf("beans on t", "chicken in bl", "mackerel in tom", "steak in peppercorn", "porridge in a b", "biscuits in a t")) assertEquals(typed, HalfTyped.withoutCookingBegun(typed))
    }

    private fun amount(typed: String): String? = HalfTyped.amountAlone(typed)?.let { amount ->
        listOfNotNull(amount.number?.let(Amounts::format), amount.size, amount.unit, amount.grams?.let { "${Amounts.grams(it)} ${if (amount.isPoured) "ml" else "g"}" }).joinToString(" ")
    }

    @Test
    fun `an amount without a food is understood while it's being typed`() {
        val amounts = mapOf(
            "2" to "2", "12" to "12", "15" to "15 g", "150" to "150 g", "150g" to "150 g", "150 gram" to "150 g", "200 m" to "200 ml", "200ml" to "200 ml", "1.5 l" to "1500 ml", "2 sl" to "2 slice",
            "2 slices o" to "2 slice", "2 slices of" to "2 slice", "a gl" to "1 glass", "a glass of" to "1 glass", "a large glass of" to "1 large glass", "a han" to "1 handful", "half a" to "0.5", "half of a" to "0.5",
            "a pint" to "1 pint 568 ml", "a pint of" to "1 pint 568 ml", "2 pints" to "2 pint 1136 ml",
            "1250-" to "1250 g", "1250g −" to "1250 g", "1250 minus" to "1250 g", "1250-380" to "870 g", "1250-380-" to "870 g",
        )
        for ((typed, amount) in amounts) assertEquals(amount, amount(typed), typed)
        for (typed in listOf("", "a", "a g", "half", "glass", "an a", "quarter p", "2 e", "2 sc", "150g c", "7up", "2 mil", "2 wedges", "2 eggs", "coke zero", "2 m")) assertNull(amount(typed), typed)
    }

    @Test
    fun `an amount at the end that has only begun is left out`() {
        assertEquals("eggs", HalfTyped.withoutAmountBegun("eggs and 2 sl"))
        assertEquals("eggs, toast", HalfTyped.withoutAmountBegun("eggs, toast, a gl"))
        assertEquals("eggs and toast", HalfTyped.withoutAmountBegun("eggs and toast with 200g"))
        for (typed in listOf("eggs, 200g", "eggs and 2 slices of t", "eggs and to", "2 sl")) assertEquals(typed, HalfTyped.withoutAmountBegun(typed))
    }

    @Test
    fun `who shares it can be typed letter by letter`() {
        val begun = listOf("500g mince betw", "500g mince between", "500g mince between the", "500g mince shar", "500g mince shared betw", "500g mince split b", "500g mince split between the fo", "500g mince divided by")
        for (typed in begun) assertEquals("500g mince", HalfTyped.withoutSharersBegun(typed), typed)
        for (typed in listOf("500g mince between 4 pe", "500g mince between 4 o")) assertEquals("500g mince between 4", HalfTyped.withoutSharersBegun(typed), typed)
        for (typed in listOf("banana split", "crisps sharing bag", "betw", "ham sha", "500g mince between 4")) assertEquals(typed, HalfTyped.withoutSharersBegun(typed))
    }

    @Test
    fun `whom it was shared with can be typed letter by letter`() {
        for (typed in listOf("shared a pizza with", "shared a pizza with my", "shared a pizza with my wi", "shared a pizza with fr", "split a pizza between me and", "split a pizza between me and my hus"))
            assertEquals(typed.replace(Regex(" (with|between).*"), ""), HalfTyped.withoutSharersBegun(typed), typed)
        for (typed in listOf("shared a pizza with my wife", "toast with h", "shared a pizza with olives")) assertEquals(typed, HalfTyped.withoutSharersBegun(typed))
    }

    @Test
    fun `everything has its usual ways of being counted`() {
        fun first(typed: String) = MostEaten.saidWith(assertNotNull(HalfTyped.amountAlone(typed), typed)).first().words.joinToString(" ")
        val likeliest = mapOf(
            "2" to "egg", "150g" to "chicken breast", "250 ml" to "milk", "half a" to "avocado", "2 slices of" to "toast", "a bowl of" to "porridge", "a handful of" to "almonds", "a pint of" to "lager",
            "a tin of" to "tuna", "a rasher of" to "bacon",
        )
        for ((typed, name) in likeliest) assertEquals(name, first(typed), typed)
        assertTrue(MostEaten.saidWith(SaidAmount(1.0, "sheet")).isNotEmpty())
    }
}
