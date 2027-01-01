package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class MealTextTest {
    /** "200 g|chicken breast": the amount, then the food. */
    private fun SaidFood.short(): String {
        val number = amount.number?.let(Amounts::format)
        val weight = amount.grams?.let { "${Amounts.grams(it)} g" }?.takeIf { amount.unit == null }
        return listOfNotNull(listOfNotNull(number, amount.size, amount.unit, weight).joinToString(" ").ifEmpty { null }, name).joinToString("|")
    }

    private fun read(text: String) = MealText.read(text).mapNotNull { it.food()?.short() }

    private fun check(vararg expected: Pair<String, String>) =
        assertEquals(emptyList(), expected.mapNotNull { (text, wanted) -> read(text).joinToString("; ").takeIf { it != wanted }?.let { "$text: $it" } })

    @Test
    fun `amounts in front`() = check(
        "200g chicken breast" to "200 g|chicken breast", "200 g of cooked rice" to "200 g|cooked rice", "1.5kg potatoes" to "1500 g|potatoes", "6oz steak" to "170 g|steak",
        "330ml coke" to "330 g|coke", "2 eggs" to "2|eggs", "two eggs" to "2|eggs", "2x eggs" to "2|eggs", "2 x eggs" to "2|eggs", "a banana" to "1|banana", "1 large banana" to "1 large|banana",
        "half an avocado" to "0.5|avocado", "½ avocado" to "0.5|avocado", "half a tin of beans" to "0.5 tin|beans", "1 1/2 cups oats" to "1.5 cup|oats", "one and a half pints of milk" to "1.5 pint|milk",
        "a couple of biscuits" to "2|biscuits", "a few grapes" to "3|grapes", "half a dozen oysters" to "6|oysters", "a handful of nuts" to "1 handful|nuts", "handful of nuts" to "1 handful|nuts",
        "2 slices of wholemeal toast" to "2 slice|wholemeal toast", "a large spoon of rice" to "1 large spoon|rice", "1 tbsp olive oil" to "1 tablespoon|olive oil", "a heaped tablespoon of sugar" to "1 heaped tablespoon|sugar",
        "3 rashers bacon" to "3 rasher|bacon", "small bowl of porridge" to "1 small bowl|porridge", "2 fillets of salmon" to "2 fillet|salmon", "2 x 330ml cans of coke" to "660 g|coke", "1,5 l water" to "1500 g|water",
        "a whole avocado" to "1 whole|avocado", "a double vodka" to "1 double|vodka", "a double cointreau" to "1 double|cointreau", "2 vodka shots" to "2 shot|vodka", "a sambuca shot" to "1 shot|sambuca", "three quarters of a pizza" to "0.75|pizza", "pint of lager" to "1 pint|lager", "2 pints of milk" to "2 pint|milk", "a serving spoon of peas" to "1 large spoon|peas",
    )

    @Test
    fun `what one of them weighs counts for each`() = check(
        "a 330ml can of coke" to "330 g|coke", "2 330ml cans of coke" to "660 g|coke", "2x330ml coke" to "660 g|coke", "a couple of 125g burgers" to "250 g|burgers", "two 8oz steaks" to "454 g|steaks",
        "half a 400g tin of beans" to "200 g|beans", "three quarters of a 500g pack of mince" to "375 g|mince", "2 half pints of lager" to "568 g|lager", "2 1/2 lb of mince" to "1134 g|mince",
        "250g tub of houmous" to "250 g|houmous", "coke 330ml can" to "330 g|coke", "200g fillet steak" to "200 g|fillet steak", "90g pot noodle" to "90 g|pot noodle",
    )

    @Test
    fun `amounts behind`() = check(
        "chicken breast 200g" to "200 g|chicken breast", "chicken breast - 200 g" to "200 g|chicken breast", "chicken breast (200g)" to "200 g|chicken breast", "milk 200ml" to "200 g|milk", "eggs x2" to "2|eggs",
        "eggs x 2" to "2|eggs", "eggs 2" to "2|eggs", "toast 2 slices" to "2 slice|toast", "banana 1 large" to "1 large|banana", "rice 150" to "150 g|rice", "coke 1 can" to "1 tin|coke",
        "hummus half a tub" to "0.5 pot|hummus", "cake quarter of a pack" to "0.25 pack|cake",
    )

    @Test
    fun `an amount by itself belongs to the food before it, or to none`() = check(
        "chicken breast, 200g" to "200 g|chicken breast", "chicken breast, 200g, rice, 150 g" to "200 g|chicken breast; 150 g|rice", "2 eggs, 200g" to "2|eggs", "2 eggs, 200g chips" to "2|eggs; 200 g|chips",
        "200g" to "", "a glass of" to "", "200g c" to "200 g|c", "a slice of t" to "1 slice|t",
    )

    @Test
    fun `names that only look like amounts stay whole`() = check(
        "whole milk" to "whole milk", "double cream" to "double cream", "half fat creme fraiche" to "half fat creme fraiche", "7up" to "7up", "7 up" to "7 up", "2 7up" to "2|7up", "5% fat mince" to "5% fat mince",
        "fage total 0%" to "fage total 0%", "heinz 57" to "heinz 57", "pot noodle" to "pot noodle", "1 pot noodle" to "1|pot noodle", "big mac" to "big mac", "2 big macs" to "2|big macs", "50/50 bread" to "50/50 bread",
        "quarter pounder" to "quarter pounder", "a quarter pounder" to "1|quarter pounder", "2 quarter pounders" to "2|quarter pounders", "chicken breast" to "chicken breast", "200g 5% fat mince" to "200 g|5% fat mince", "a la carte" to "a la carte", "medium" to "medium", "2" to "",
    )

    @Test
    fun `the place can come last`() = check(
        "6 nuggets from mcdonalds" to "6|mcdonalds nuggets", "bread from tesco" to "tesco bread", "a large latte from costa" to "1 large|costa latte", "eggs from my chickens" to "eggs from my chickens",
    )

    @Test
    fun `coffee shops have their own sizes`() = check(
        "a grande latte" to "1 large|latte", "venti mocha" to "extra large|mocha", "costa massimo cappuccino" to "large|costa cappuccino", "an extra large tea" to "1 extra large|tea", "double espresso" to "double|espresso",
        "regular fries" to "regular fries", "half chicken" to "half chicken",
    )

    @Test
    fun `a list of foods becomes separate foods`() {
        assertEquals(listOf("2|eggs", "2 slice|toast", "10 g|butter", "1|flat white"), read("2 eggs, 2 slices of toast with 10g butter and a flat white"))
        assertEquals(listOf("150 g|chicken", "1 large spoon|rice", "peas"), read("I had 150g chicken + a large spoon of rice then peas"))
        assertEquals(listOf("40 g|oats", "200 g|milk", "1|banana"), read("- 40g oats\n- 200ml milk\n- 1 banana"))
        assertEquals(listOf("porridge", "1 tablespoon|honey"), read("for breakfast I had porridge with a tablespoon of honey."))
        assertEquals(emptyList(), read(" , and , "))
    }

    @Test
    fun `foods can follow each other with nothing between, as when speaking`() {
        assertEquals(listOf("2|eggs", "2 slice|toast", "1|banana"), read("two eggs two slices of toast a banana"))
        assertEquals(listOf("40 g|oats", "200 g|milk"), read("40g oats 200ml milk"))
        assertEquals(listOf("200 g|chicken", "150 g|rice", "80 g|broccoli"), read("chicken 200g rice 150g broccoli 80g"))
        assertEquals(listOf("200 g|chicken breast grilled"), read("chicken breast 200g grilled"))
        assertEquals(listOf("2 slice|50/50 bread"), read("2 slices of 50/50 bread"))
    }

    @Test
    fun `foods joined by a word are read both ways`() {
        fun ways(text: String) = MealText.read(text).single().let { mention -> listOf(mention.food()) + (0 until mention.partCount).map { mention.food(it, it + 1) } }.map { it?.short() }
        assertEquals(listOf("2 slice|toast and jam", "2 slice|toast", "jam"), ways("2 slices of toast and jam"))
        assertEquals(listOf("150 g|chicken and rice", "chicken", "150 g|rice"), ways("chicken and rice 150g"))
        assertEquals(listOf("chicken breast", "chicken breast"), ways("chicken breast"))
        assertEquals("milk and sugar", MealText.read("tea with milk and sugar").single().food(1, 3)?.short())
    }

    @Test
    fun `a brand said before the amount can go with the food`() {
        val (brand, nuggets) = MealText.read("mcdonalds 6 nuggets")
        assertEquals(listOf(false, true), listOf(brand.isRunOn, nuggets.isRunOn))
        assertEquals("6|mcdonalds nuggets", nuggets.madeBy("mcdonalds")?.food()?.short())
        assertEquals("2 slice|hovis wholemeal bread", MealText.read("hovis 2 slices of wholemeal bread").last().madeBy("hovis")?.food()?.short())
        assertEquals(null, MealText.read("coffee").single().madeBy("costa"), "nothing was counted")
        assertEquals(listOf(false, false), MealText.read("weetabix, 2 eggs").map { it.isRunOn })
    }

    @Test
    fun `what people say around a food is left out`() = check(
        "baileys on ice" to "baileys", "coke with ice" to "coke", "gin and tonic with ice and a slice of lime" to "gin and tonic", "a large vodka and coke with lots of ice" to "1 large|vodka and coke",
        "diet coke, no ice" to "diet coke", "whisky on the rocks" to "whisky", "lemonade with a slice" to "lemonade", "apple pie with ice cream" to "apple pie with ice cream", "ice lolly" to "ice lolly",
        "one more mince pie" to "1|mince pie", "two more slices of toast" to "2 slice|toast", "a few more chips" to "3|chips", "some more turkey" to "turkey", "a bit more cheese and more gravy" to "cheese and gravy",
        "second helping of roast potatoes" to "1 portion|roast potatoes", "seconds of turkey" to "turkey", "a second coffee" to "1|coffee", "a third glass of wine" to "1 glass|wine", "a third of a pizza" to "0.33|pizza",
        "the last mince pie" to "1|mince pie", "last slice of pizza" to "1 slice|pizza", "the rest of the turkey" to "turkey", "the rest of a bottle of wine" to "0.5 bottle|wine", "last night's curry" to "curry",
        "burger with extra cheese" to "burger with cheese", "an extra egg" to "1|egg", "extra mature cheddar" to "extra mature cheddar", "extra virgin olive oil" to "extra virgin olive oil",
        "lots of gravy" to "1 large portion|gravy", "a tiny bit of butter" to "1 small portion|butter", "a bit of rice" to "1 small portion|rice",
        "about 200g chicken" to "200 g|chicken", "roughly 2 slices of bread" to "2 slice|bread", "maybe half a pizza" to "0.5|pizza", "just under 200ml of milk" to "200 g|milk",
        "chicken breast, about 200g" to "200 g|chicken breast", "200 grams or so of rice" to "200 g|rice", "i think it was 100g of pasta" to "100 g|pasta", "a good 200g of rice i think" to "200 g|rice",
        "some kind of chicken curry" to "chicken curry", "a random biscuit" to "biscuit", "like 4 chips" to "4|chips", "something like butter" to "butter",
    )

    @Test
    fun `the size can come last`() = check(
        "fries large" to "large|fries", "latte grande" to "large|latte", "2 eggs large" to "2 large|eggs", "peas small portion" to "1 small portion|peas", "coke extra large" to "extra large|coke", "pizza large, a beer" to "large|pizza; 1|beer",
    )

    @Test
    fun `big and small are said in many ways`() = check(
        "huge portion of chips" to "1 extra large portion|chips", "massive bowl of pasta" to "1 extra large bowl|pasta", "tiny slice of cake" to "1 small slice|cake", "a good sized bowl of porridge" to "1 large bowl|porridge",
        "a sliver of cake" to "1 small slice|cake", "double portion of rice" to "2 portion|rice", "most of a pizza" to "0.75|pizza", "regular cup of tea" to "1 medium cup|tea",
    )

    @Test
    fun `a bite or a sip is only that`() = check(
        "a bite of cake" to "15 g|cake", "two bites of brownie" to "30 g|brownie", "a sip of wine" to "20 g|wine", "mouthful of crisps" to "20 g|crisps", "frosted wheats bite size" to "frosted wheats bite size",
    )

    @Test
    fun `chocolate by the row and bacon by the strip`() = check(
        "a row of dairy milk" to "4 square|dairy milk", "2 rows of chocolate" to "8 square|chocolate", "2 strips of bacon" to "2 rasher|bacon", "sleeve of crackers" to "0.5 pack|crackers",
    )

    @Test
    fun `a whole sentence is a meal too`() = check(
        "i've just had two eggs" to "2|eggs", "i'm having a banana" to "1|banana", "we've just eaten fish and chips" to "fish and chips", "um a bowl of cornflakes please" to "1 bowl|cornflakes",
        "for lunch today i had a banana" to "1|banana", "so for dinner i had steak" to "steak", "a banana for breakfast" to "1|banana", "toast with jam on" to "toast with jam", "apple pie with cream on top" to "apple pie with cream",
        // Typed food goes to the day that is open, so that this mustn't be left out without a word.
        "yesterday i had a banana" to "yesterday i had a banana",
    )

    @Test
    fun `glasses of wine are two at least`() = check(
        "glasses of wine" to "2 glass|wine", "a glass of wine" to "1 glass|wine", "glass of wine" to "1 glass|wine", "pints of lager" to "2 pint|lager", "thick slices of ham" to "2 thick slice|ham", "tbs of oil" to "1 tablespoon|oil",
    )

    @Test
    fun `an omelette is counted once, whatever is in it`() = check("a 3 egg omelette" to "1 3|omelette", "2 egg omelette with cheese" to "1 2|omelette with cheese")
}
