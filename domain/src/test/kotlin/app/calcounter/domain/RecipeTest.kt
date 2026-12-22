package app.calcounter.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class RecipeTest {
    private fun page(json: String) = WebPage("Chilli | A site", "", listOf(json))

    @Test
    fun `a recipe is read from the page's own description`() {
        val recipe = assertNotNull(
            RecipePageParser.parse(
                page(
                    """{"@context":"https://schema.org","@graph":[{"@type":"WebPage","name":"x"},{"@type":["Recipe"],"name":"Chilli con carne recipe","recipeYield":["4","4 servings"],
                    "recipeIngredient":["1 tbsp olive oil","<b>500g</b> beef mince","&frac12; tsp salt","2 &times; 400g tins"],"nutrition":{"@type":"NutritionInformation","calories":"387 calories"}}]}""",
                ),
            ),
        )
        assertEquals(Recipe("Chilli con carne", 4.0, listOf("1 tbsp olive oil", "500g beef mince", "½ tsp salt", "2 × 400g tins"), 387.0), recipe)
    }

    @Test
    fun `yield and energy come in many forms`() {
        fun recipe(extra: String) = RecipePageParser.parse(page("""{"@type":"Recipe","name":"Soup","recipeIngredient":["1 leek","1 potato"]$extra}"""))
        assertEquals(6.0, recipe(""","recipeYield":"Serves 6-8"""")?.servings)
        assertEquals(12.0, recipe(""","recipeYield":12""")?.servings)
        assertEquals(1.0, recipe("")?.servings)
        assertEquals(500.0, recipe(""","nutrition":{"calories":"2092 kJ"}""")?.statedKcalPerServing)
        assertNull(recipe("")?.statedKcalPerServing)
    }

    @Test
    fun `a product page is no recipe`() {
        assertNull(RecipePageParser.parse(page("""{"@type":"Product","name":"Beans"}""")))
        assertNull(RecipePageParser.parse(page("""{"@type":"Recipe","name":"Empty","recipeIngredient":[]}""")))
    }

    /** "400 g tomatoes", by the simplest name, or "- sea salt" when there's no amount. */
    private fun read(line: String): String = with(assertNotNull(IngredientText.read(line), line)) {
        val amount = said.amount
        if (amount.isEmpty) return "- ${said.name}"
        val much = when {
            amount.grams != null -> "${Amounts.format(amount.grams)} g"
            else -> listOfNotNull(amount.number?.let(Amounts::format), amount.size, amount.unit).joinToString(" ")
        }
        "$much ${namesMostExactFirst.last()}"
    }

    private fun check(vararg expected: Pair<String, String>) = assertEquals(emptyList(), expected.mapNotNull { (line, wanted) -> read(line).takeIf { it != wanted }?.let { "$line: $it" } })

    @Test
    fun `lines from recipes give an amount and a food`() = check(
        "500g beef mince" to "500 g beef mince",
        "1 large onion, finely chopped" to "1 large onion",
        "2 x 400g tins chopped tomatoes" to "800 g tomatoes",
        "400g tin chopped tomatoes" to "400 g tomatoes",
        "1 x 400g can kidney beans, drained and rinsed" to "240 g kidney beans",
        "1 400g tin chickpeas" to "240 g chickpeas",
        "2 tins of chopped tomatoes" to "800 g tomatoes",
        "200g dried chickpeas" to "200 g dried chickpeas",
        "1 (400g) tin black beans" to "240 g black beans",
        "2 garlic cloves, crushed" to "2 garlic cloves",
        "225g/8oz plain flour, plus extra for dusting" to "225 g plain flour",
        "8oz / 225g plain flour" to "225 g plain flour",
        "1-2 tbsp olive oil" to "1.5 tablespoon olive oil",
        "2 to 3 carrots, peeled" to "2.5 carrots",
        "½ tsp salt" to "0.5 teaspoon salt",
        "1½ tsp ground cumin" to "1.5 teaspoon ground cumin",
        "2 skinless chicken breasts (about 350g)" to "350 g chicken breasts",
        "4 salmon fillets (about 150g each)" to "600 g salmon fillets",
        "6 skinless, boneless chicken thighs" to "6 chicken thighs",
        "1 litre hot vegetable stock" to "1000 g vegetable stock",
        "knob of butter" to "1 knob butter",
        "250ml semi-skimmed milk" to "250 g semi-skimmed milk",
        "1 cup / 240ml milk" to "240 g milk",
        "1.5kg floury potatoes, cut into chunks" to "1500 g floury potatoes",
        "• 100 g Cheddar, grated" to "100 g cheddar",
    )

    @Test
    fun `juice, ginger and herbs are weighed by what goes in`() = check(
        "juice of 1 lemon" to "35 g lemon juice",
        "juice of half a lemon" to "17.5 g lemon juice",
        "½ lemon, juiced" to "17.5 g lemon juice",
        "2 limes, juice only" to "50 g lime juice",
        "1 lemon" to "35 g lemon juice",
        "1 lemon, cut into wedges" to "35 g lemon juice",
        "finely grated zest of 1 orange" to "- orange zest",
        "thumb-sized piece of ginger, grated" to "15 g ginger",
        "3cm piece fresh root ginger" to "15 g root ginger",
        "small bunch of coriander, chopped" to "15 g coriander",
        "2 sprigs of thyme" to "2 g thyme",
    )

    @Test
    fun `what has no amount is left open, except for oil to fry in`() = check(
        "salt and freshly ground black pepper" to "- salt and freshly ground black pepper",
        "sea salt, to taste" to "- sea salt",
        "olive oil, for frying" to "1 tablespoon olive oil",
        "lemon wedges, to serve" to "- lemon wedges",
    )

    @Test
    fun `flavourings and open amounts aren't counted`() {
        val lines = listOf("500ml boiling water", "2 tbsp cold water", "1 tsp vanilla extract", "2 bay leaves", "handful fresh parsley leaves", "salt, to taste", "pinch of sugar", "2 tbsp olive oil", "200ml coconut water", "160g tuna in spring water")
        assertEquals(listOf("2 tbsp olive oil", "200ml coconut water", "160g tuna in spring water"), lines.filter { IngredientText.read(it)!!.hasEnergyWorthCounting })
    }

    @Test
    fun `a food is looked up by its exact name first`() {
        assertEquals(listOf("finely chopped red onion", "chopped red onion", "red onion"), IngredientText.read("1 finely chopped red onion")?.namesMostExactFirst)
        assertEquals("vegetable oil", IngredientText.read("2 tbsp vegetable or sunflower oil")?.namesMostExactFirst?.first())
    }

    @Test
    fun `a copied recipe is read up to its method`() = assertEquals(
        Recipe("Mum's chilli", 6.0, listOf("500g beef mince", "1 onion, chopped", "salt", "2 tbsp soured cream"), null),
        RecipeTextParser.parse("Mum's chilli\nServes 6\n\nIngredients\n500g beef mince\n1 onion, chopped\nsalt\nFor the topping:\n2 tbsp soured cream\n\nMethod\nFry 1 onion for 5 minutes."),
    )

    @Test
    fun `where a copied recipe came from is no ingredient`() {
        assertEquals(listOf("2 eggs", "50g butter"), RecipeTextParser.parse("2 eggs\n50g butter\nhttps://example.com/omelette")?.ingredients)
        assertNull(RecipeTextParser.parse("Easy omelette https://example.com/omelette"))
        assertNull(RecipeTextParser.parse("Easy omelette\nBy the test kitchen\nServes 2\nhttps://example.com/omelette"))
        assertEquals(listOf(true, true, false), listOf("Eggs\nServes 2", "Ingredients:\n2 eggs", "2 eggs\n1 banana\nserved with toast").map(RecipeTextParser::looksLikeRecipe))
    }

    @Test
    fun `ingredients in one line are split where an amount starts`() {
        assertEquals(Recipe("", 1.0, listOf("200g rice", "1 onion, chopped", "half a lemon"), null), RecipeTextParser.parse("200g rice, 1 onion, chopped, half a lemon"))
        assertNull(RecipeTextParser.parse("just rice"))
    }
}
