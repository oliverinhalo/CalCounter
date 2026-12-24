package app.calcounter.domain

import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The pages were laid out in a browser, which knows where each of their lines stands. */
class PrintedRecipeTest {
    private fun page(name: String): List<TextBox> = checkNotNull(javaClass.getResource("/pages/$name.tsv")).readText().trim().lines().map { line ->
        val (left, top, right, bottom, text) = line.split('\t')
        TextBox(text, left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
    }

    private val mixedPages = listOf("cookbook", "magazine", "twocolumns", "amounts", "card", "website", "pinch")

    private fun check(page: String, title: String, vararg ingredients: String) {
        val recipe = assertNotNull(PrintedRecipe.read(page(page)))
        assertEquals(title, "${recipe.name}, ${Amounts.format(recipe.servings)}, ${recipe.statedKcalPerServing?.let(Amounts::format)}")
        assertEquals(ingredients.toList(), recipe.ingredients)
    }

    @Test
    fun `a cookbook has the list beside the method`() = check(
        "cookbook", "Chilli con carne, 4, null", "2 tbsp olive oil", "1 large onion, finely chopped", "2 garlic cloves, crushed", "1 tsp ground cumin", "500g beef mince",
        "2 x 400g tins chopped tomatoes", "400g tin kidney beans, drained and rinsed", "sea salt and freshly ground black pepper",
    )

    @Test
    fun `a magazine has it on the right, in parts`() = check(
        "magazine", "Sticky toffee pudding, 6, null", "200g Medjool dates, stoned and roughly chopped", "1 tsp bicarbonate of soda", "75g unsalted butter, softened, plus extra for greasing",
        "150g dark brown soft sugar", "2 medium eggs", "175g self-raising flour", "100g butter", "150g light brown soft sugar", "200ml double cream",
    )

    @Test
    fun `a list in two columns is read one after the other`() = check(
        "twocolumns", "Thai green chicken curry, 4, 520", "1 tbsp sunflower oil", "3 tbsp Thai green curry paste", "600g boneless, skinless chicken thighs, cut into bite-sized pieces",
        "400ml tin coconut milk", "1 tbsp fish sauce", "2 tsp soft light brown sugar", "200g green beans, trimmed", "1 red pepper, sliced", "juice of 1 lime", "300g jasmine rice, to serve",
    )

    @Test
    fun `amounts can have a column of their own`() = check(
        "amounts", "Victoria sponge, 8, null", "225g butter, softened", "225g caster sugar", "4 large eggs", "225g self-raising flour", "2 tsp baking powder", "6 tbsp raspberry jam",
        "150ml double cream, whipped",
    )

    @Test
    fun `a recipe card counts for the fewest people`() {
        check(
            "card", "Honey Garlic Chicken, 2, null", "450g Potatoes", "2 Garlic Clove", "2 Chicken Breast", "15g Honey", "150g Green Beans", "25ml Soy Sauce", "1 tbsp Olive Oil for the Dressing",
        )
        check("cardnutrition", "Beef Ragu, 2, null", "240g Beef Mince", "1 Carrot", "1 carton Tomato Passata", "180g Linguine", "40g Grated Hard Italian Style Cheese")
    }

    @Test
    fun `screenshots of a website`() {
        check(
            "phone", "Creamy salmon pasta, 2, null", "200g penne pasta", "2 salmon fillets, skin removed", "100g frozen peas", "150ml single cream", "1 lemon, zested and juiced",
            "small bunch of dill, chopped",
        )
        check(
            "website", "Easy chicken tikka masala, 4, null", "150g/5½oz plain yoghurt", "2 garlic cloves, crushed", "1 tsp garam masala",
            "4 boneless chicken breasts, cut into 3cm/1¼in chunks", "1 tbsp vegetable oil", "1 onion, chopped", "400g/14oz tin chopped tomatoes", "4 tbsp double cream",
        )
        check(
            "us", "Banana Bread, 1, null", "3 ripe bananas, mashed", "1/3 cup melted butter", "3/4 cup sugar", "1 egg, beaten", "1 teaspoon vanilla extract", "1 1/2 cups all-purpose flour",
            "1 teaspoon baking soda", "Pinch of salt",
        )
    }

    @Test
    fun `calories and likes are no ingredients`() {
        check(
            "pinch", "Cheeseburger pasta, 4, 498", "500g 5%-fat minced beef", "1 onion, peeled and diced", "3 garlic cloves, peeled and crushed", "300g dried pasta (we used macaroni)",
            "600ml beef stock (2 beef stock cubes dissolved in 600ml boiling water)", "2 tbsp tomato puree", "1 tsp mustard powder", "80g reduced-fat mature Cheddar, finely grated",
            "salt and ground black pepper, to taste",
        )
        assertEquals(6, PrintedRecipe.read(page("caption"))?.ingredients?.size)
    }

    @Test
    fun `a centred list, and a note without a heading`() {
        check(
            "centred", "Roast squash soup, 6, null", "1 large butternut squash (about 1.2kg)", "2 red onions, cut into wedges", "4 tbsp extra virgin olive oil", "1 litre hot vegetable stock",
            "200ml coconut milk", "a pinch of chilli flakes",
        )
        check("handwritten", "Nan's flapjacks, 1, null", "250g oats", "125g butter", "125g brown sugar", "3 tbsp golden syrup")
    }

    @Test
    fun `other print isn't taken for a recipe`() {
        assertNull(PrintedRecipe.read(page("notarecipe")))
        assertNull(PrintedRecipe.read(page("pack")))
        assertNull(PrintedRecipe.read(emptyList()))
    }

    @Test
    fun `stray numbers around the page aren't added`() {
        val expected = PrintedRecipe.read(page("phone"))
        for (stray in listOf("9:41", "5G 85%", "30 mins", "4.5 stars", "180C/160C fan/gas 4", "£2.10 per portion", "12 reviews", "3 tips", "1 of 5", "2 onions, 20p each")) {
            for ((left, top) in listOf(500f to 5f, 420f to 700f, 50f to 5f)) {
                assertEquals(expected, PrintedRecipe.read(page("phone") + TextBox(stray, left, top, left + stray.length * 12, top + 26)), "$stray at $left, $top")
            }
        }
    }

    @Test
    fun `a page held at an angle, or read a little unevenly, says the same`() {
        for (name in mixedPages) {
            val expected = PrintedRecipe.read(page(name))
            for (degrees in listOf(-90, -7, 4, 12, 180)) assertEquals(expected, PrintedRecipe.read(levelled(page(name).map { it.turned(degrees) })), "$name at $degrees degrees")
            repeat(20) { assertEquals(expected, PrintedRecipe.read(page(name).map { line -> line.uneven(Random(it * 1000 + line.top.toInt() + line.left.toInt())) }), "$name, uneven reading $it") }
        }
    }

    private fun TextBox.turned(degrees: Int): SlantedLine {
        val angle = Math.toRadians(degrees.toDouble()).toFloat()
        val corners = listOf(left to top, right to top, right to bottom, left to bottom)
        return SlantedLine(text, corners.map { (x, y) -> SlantedLine.Corner(x * cos(angle) - y * sin(angle), x * sin(angle) + y * cos(angle)) })
    }

    private fun TextBox.uneven(random: Random): TextBox {
        fun most(share: Float) = (random.nextFloat() * 2 - 1) * share * height
        return copy(left = left + most(0.08f), top = top + most(0.08f), right = right + most(0.08f), bottom = bottom + most(0.08f))
    }

    @Test
    fun `boxes may end where the letters end`() {
        for (name in mixedPages + listOf("cardnutrition", "centred", "handwritten", "phone", "us", "caption")) {
            assertEquals(PrintedRecipe.read(page(name)), PrintedRecipe.read(page(name).map(::aroundItsLetters)), name)
        }
        for (name in mixedPages) {
            val expected = PrintedRecipe.read(page(name))
            repeat(20) { seed -> assertEquals(expected, PrintedRecipe.read(page(name).map { aroundItsLetters(it).uneven(Random(seed * 1000 + it.top.toInt() + it.left.toInt())) }), "$name, uneven reading $seed") }
        }
    }

    private fun aroundItsLetters(line: TextBox): TextBox {
        val size = line.height / 1.117f
        val baseline = line.bottom - size * 0.212f
        val rise = when {
            line.text.any { it.isUpperCase() || it.isDigit() || it in "bdfhkl()/½¼¾" } -> 0.73f
            line.text.any { it in "tij" } -> 0.64f
            else -> 0.53f
        }
        return line.copy(top = baseline - size * rise, bottom = baseline + size * if (line.text.any { it in "gjpqy,;()" }) 0.21f else 0.01f)
    }
}
