package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class SaidSumsTest {
    private fun assertWorkedOut(vararg expected: Pair<String, String>) =
        assertEquals(emptyMap(), expected.mapNotNull { (said, plain) -> SaidSums.workedOut(MealText.tidy(said)).takeIf { it != plain }?.let { said to it } }.toMap())

    @Test
    fun `sums are worked out`() = assertWorkedOut(
        "1250-380g rice" to "870 g rice", "1250 − 380 g cooked pasta" to "870 g cooked pasta", "rice 1250-380" to "rice 870 g", "cooked rice, 1250 - 380" to "cooked rice, 870 g",
        "250 minus 35 grams of strawberries" to "215 grams of strawberries", "1250 less 380 grams of rice" to "870 grams of rice", "1250-380-45g rice" to "825 g rice",
        "120+80g rice" to "200 g rice", "100g plus 20g cheddar" to "120 g cheddar", "2+1 eggs" to "3 eggs", "500/4 g mince" to "125 g mince", "500g/4 mince" to "125 g mince",
        "toast with 100 + 20 g cheddar" to "toast with 120 g cheddar",
    )

    @Test
    fun `the higher end of a range counts`() = assertWorkedOut(
        "150-200g chips" to "200g chips", "150g - 200g chips" to "200g chips", "2-3 biscuits" to "3 biscuits", "2 to 3 biscuits" to "3 biscuits", "two or three biscuits" to "three biscuits",
        "about 4-6 oz steak" to "about 6 oz steak",
    )

    @Test
    fun `what is shared is divided`() = assertWorkedOut(
        "500g mince between 4" to "125g mince", "500g mince divided by 4" to "125g mince", "500g mince split 4 ways" to "125g mince", "mince 500g shared between four people" to "mince 125g",
        "a 500g pack of mince between 4" to "a 125g pack of mince", "a pizza between 2" to "0.5 pizza", "2 pizzas between 4" to "0.5 pizzas", "a large pizza shared by two" to "0.5 large pizza",
        "a pizza and a garlic bread between 2, a beer" to "0.5 pizza and 0.5 garlic bread, a beer", "half a cake between 4" to "0.13 cake", "1 1/2 pizzas between 3" to "0.5 pizzas", "1/2 a cake between 2" to "0.25 cake", "we shared a pizza between 2" to "0.5 pizza", "a bottle of wine between us" to "0.5 bottle of wine", "a beer, a pizza between the two of us" to "a beer, 0.5 pizza",
        "lasagne between 4" to "lasagne", "dominos large pizza between 3" to "0.33 dominos large pizza",
    )

    @Test
    fun `a bottle or a pizza is divided too, though nobody counted it`() = assertWorkedOut(
        "bottle of wine between 2" to "0.5 bottle of wine", "pizza between 4" to "0.25 pizza", "sharing bag of crisps between 4" to "0.25 sharing bag of crisps", "whole chicken between 4" to "0.25 whole chicken",
        "a pizza between 2 at home" to "0.5 pizza at home",
    )

    @Test
    fun `whoever it was shared with is counted`() = assertWorkedOut(
        "shared a pizza with my wife" to "0.5 pizza", "a pizza shared with my wife and two kids" to "0.25 pizza", "we shared a pizza" to "0.5 pizza", "split a bottle of wine with a friend" to "0.5 bottle of wine",
        "a pizza between me and 2 friends" to "0.33 pizza", "shared a pizza with mum and dad" to "0.33 pizza",
        "shared a pizza with tom" to "0.5 pizza", "split a pizza with anna and my brother" to "0.33 pizza", "split a pizza with him" to "0.5 pizza", "shared nachos with ben and amy" to "nachos", "shared a pizza with her mum" to "0.5 pizza",
    )

    @Test
    fun `whoever was only there doesn't change how much it was`() = assertWorkedOut(
        "chips with friends" to "chips", "a pizza with my husband" to "a pizza", "curry with a nan" to "curry with a nan", "half a pizza with tom" to "half a pizza", "toast with tom's jam" to "toast with tom's jam", "split pea soup" to "split pea soup",
    )

    @Test
    fun `other numbers stay as they are`() {
        val texts = listOf(
            "7-up", "50-50 bread", "80-20 beef mince", "80/20 mince", "1/2 a pizza", "1 1/2 pints of milk", "3/4 pint milk", "semi-skimmed milk", "omega 3-6 capsules", "2 eggs + 1 toast", "vitamin b6-12",
            "rice 200g - 35g butter", "chicken 200g plus 50g rice", "chicken 200g + 50g rice", "5-10% fat mince", "ham between 2 slices of bread", "a sandwich cut in 2", "100-90 kcal", "3x35g biscuits", "someone else's soup",
        )
        assertEquals(texts, texts.map(SaidSums::workedOut))
    }
}
