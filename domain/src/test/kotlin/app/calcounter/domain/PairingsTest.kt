package app.calcounter.domain

import kotlin.system.measureNanoTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PairingsTest {
    private val today = 20_000L
    private val dinner = 3L
    private val breakfast = 1L

    private val chicken = PlateItem("cofid:breaded-chicken", "Breaded chicken")
    private val chips = PlateItem("cofid:oven-chips", "Oven chips")
    private val ownChips = PlateItem("off:5000", "McCain Home Chips")
    private val wrap = PlateItem("cofid:tortilla-wrap", "Tortilla wrap")
    private val slaw = PlateItem("own:slaw", "Mum's slaw")
    private val sweetPotato = PlateItem("cofid:sweet-potato", "Sweet potato")

    private fun meals(count: Int, vararg items: PlateItem, slot: Long = dinner, lastDaysAgo: Long = 1) =
        List(count) { PastMeal(today - lastDaysAgo - it * 3, slot, items.toList()) }

    private fun predict(plate: List<PlateItem>, history: List<PastMeal> = emptyList(), feedback: Map<String, SuggestionRecord> = emptyMap(), slot: Long = dinner) =
        Pairings.predict(plate, slot, today, history, feedback).map { it.key }

    @Test
    fun `a new user gets the usual sides`() {
        val result = predict(listOf(chicken))
        assertEquals(listOf("cofid:oven-chips", "cofid:tortilla-wrap"), result.take(2))
        assertEquals(4, result.size)
    }

    @Test
    fun `what is really eaten together soon wins`() {
        assertEquals("cofid:sweet-potato", predict(listOf(chicken), meals(6, chicken, sweetPotato)).first())
        assertEquals("own:slaw", predict(listOf(chicken), meals(5, chicken, slaw)).first())
    }

    @Test
    fun `one odd meal does not outweigh the usual sides`() {
        assertEquals("cofid:oven-chips", predict(listOf(chicken), meals(1, chicken, slaw)).first())
    }

    @Test
    fun `the user's own brand replaces the plain version`() {
        val result = predict(listOf(chicken), meals(3, chicken, ownChips))
        assertEquals("off:5000", result.first())
        assertFalse("cofid:oven-chips" in result)
    }

    @Test
    fun `a brand of a side counts as that side`() {
        val fishFingers = PlateItem("off:1", "Birds Eye Fish Fingers")
        val gardenPeas = PlateItem("off:2", "Birds Eye Garden Peas")
        assertTrue("cofid:peas-frozen" in predict(listOf(fishFingers, chips)))
        assertFalse("cofid:peas-frozen" in predict(listOf(fishFingers, gardenPeas)))
        val afterThreeMeals = predict(listOf(fishFingers), meals(3, fishFingers, gardenPeas))
        assertEquals("off:2", afterThreeMeals.first())
        assertFalse("cofid:peas-frozen" in afterThreeMeals)
    }

    @Test
    fun `a similar food passes on what was learned`() {
        val nuggets = PlateItem("off:77", "Birds Eye Chicken Nuggets")
        assertEquals("own:slaw", predict(listOf(chicken), meals(8, nuggets, slaw)).first())
    }

    @Test
    fun `new habits replace old ones`() {
        val old = meals(10, chicken, slaw, lastDaysAgo = 140)
        val new = meals(5, chicken, sweetPotato)
        assertEquals("cofid:sweet-potato", predict(listOf(chicken), old + new).first())
    }

    @Test
    fun `nothing on the plate is suggested, nor a second one of its kind`() {
        val result = predict(listOf(chicken, chips), meals(4, chicken, chips, wrap))
        assertEquals("cofid:tortilla-wrap", result.first())
        assertFalse("cofid:oven-chips" in result || "cofid:breaded-chicken" in result)
        assertFalse("off:5000" in predict(listOf(chicken, chips), meals(4, chicken, ownChips)))
    }

    private fun likeliest(typed: String, plate: PlateItem, history: List<PastMeal> = emptyList()): String? {
        val names = MostEaten.beginningWith(listOf(typed)).map { PlateItem(it.key, it.words.joinToString(" ")) }
        return Pairings.likeliest(listOf(slaw, ownChips) + names, listOf(plate), today, history)?.name
    }

    @Test
    fun `half a name becomes what goes with the plate`() {
        val steak = PlateItem("cofid:sirloin-steak-lean", "Sirloin steak, lean")
        val pasta = PlateItem("cofid:white-pasta", "White pasta")
        assertEquals("chips", likeliest("c", steak))
        assertEquals("pasta sauce", likeliest("p", pasta))
        assertEquals("parmesan", likeliest("par", pasta))
        assertEquals("Mum's slaw", likeliest("c", steak, meals(6, steak, slaw)))
        assertEquals(null, Pairings.likeliest(listOf(PlateItem("cofid:lager", "Lager")), listOf(steak), today, emptyList()))
    }

    @Test
    fun `the whole plate counts`() {
        val result = Pairings.predict(listOf(chicken, wrap), dinner, today, emptyList())
        val alone = Pairings.predict(listOf(chicken), dinner, today, emptyList())
        assertEquals("cofid:lettuce", result.first().key)
        assertTrue(result.first { it.key == "cofid:lettuce" }.chance > alone.firstOrNull { it.key == "cofid:lettuce" }!!.chance)
    }

    @Test
    fun `suggestions that keep being passed over sink`() {
        val ignored = mapOf("cofid:oven-chips" to SuggestionRecord(timesShown = 9, timesTaken = 0))
        assertEquals("cofid:tortilla-wrap", predict(listOf(chicken), feedback = ignored).first())
        val liked = mapOf("cofid:oven-chips" to SuggestionRecord(timesShown = 9, timesTaken = 8))
        assertEquals("cofid:oven-chips", predict(listOf(chicken), feedback = liked).first())
    }

    @Test
    fun `a pair that is really eaten stays, even when it is always added later`() {
        val history = meals(8, chicken, chips, wrap)
        val addedLater = mapOf("cofid:tortilla-wrap" to SuggestionRecord(timesShown = 8, timesTaken = 0))
        assertEquals(setOf("cofid:oven-chips", "cofid:tortilla-wrap"), predict(listOf(chicken), history, addedLater).take(2).toSet())
    }

    @Test
    fun `habits of the same meal help with a food nothing is known about`() {
        val coffee = PlateItem("cofid:coffee", "Coffee")
        val history = meals(12, PlateItem("own:1", "Overnight mix"), coffee, slot = breakfast)
        val mystery = PlateItem("own:2", "Mystery bake")
        assertTrue("cofid:coffee" in predict(listOf(mystery), history, slot = breakfast))
        assertFalse("cofid:coffee" in predict(listOf(mystery), history, slot = dinner))
    }

    @Test
    fun `counts the meals behind a suggestion`() {
        assertEquals(6, Pairings.predict(listOf(chicken), dinner, today, meals(6, chicken, sweetPotato)).first().timesTogether)
    }

    @Test
    fun `an empty plate has no company`() = assertEquals(emptyList(), predict(emptyList(), meals(5, chicken, chips)))

    @Test
    fun `names fall into the right group`() {
        val expected = mapOf(
            "Breaded chicken" to FoodGroup.BreadedChicken, "Tesco Southern Fried Chicken Fillets" to FoodGroup.BreadedChicken, "Chicken breast, skinless" to FoodGroup.Chicken,
            "Roast chicken, meat only" to FoodGroup.Roast, "Tortilla chips" to FoodGroup.Crisps, "Oven chips" to FoodGroup.Chips, "Egg noodles" to FoodGroup.Noodles, "Egg" to FoodGroup.Egg,
            "Egg fried rice, takeaway" to FoodGroup.Rice, "White bread, sliced" to FoodGroup.Bread, "Garlic bread" to FoodGroup.GarlicBread, "Peanut butter" to FoodGroup.NutButter, "Butter" to FoodGroup.Butter,
            "Milk chocolate" to null, "Tea with semi-skimmed milk" to FoodGroup.HotDrink, "Smoked salmon" to FoodGroup.SmokedFish, "Tuna in brine, drained" to FoodGroup.Tuna, "Tuna steak" to FoodGroup.Fish,
            "Sweet potato" to FoodGroup.SweetPotato, "Potato crisps" to FoodGroup.Crisps, "Beef burger" to FoodGroup.Burger, "Beef mince, lean 5% fat" to FoodGroup.Mince, "Rump steak, lean" to FoodGroup.RedMeat,
        )
        expected.forEach { (name, group) -> assertEquals(group, FoodGroup.of(name), name) }
    }

    @Test
    fun `a dish is not taken for what is in it`() {
        val expected = mapOf(
            "Spaghetti bolognese" to FoodGroup.PastaDish, "Bolognese sauce" to FoodGroup.Bolognese, "Spaghetti" to FoodGroup.Pasta, "Pasta with tomato sauce" to FoodGroup.PastaDish, "Tomato pasta sauce" to FoodGroup.PastaSauce,
            "Chicken curry" to FoodGroup.Curry, "Curry sauce" to FoodGroup.CurrySauce, "Thai green curry, chicken" to FoodGroup.AsianCurry, "Chicken biryani" to FoodGroup.RiceDish, "Chicken stir fry" to FoodGroup.StirFry,
            "Ham sandwich, buttered white bread" to FoodGroup.Sandwich, "Chicken Caesar wrap" to FoodGroup.Sandwich, "Tortilla wrap" to FoodGroup.Wrap, "Bacon bagel" to FoodGroup.Sandwich, "Bagel" to FoodGroup.Bagel,
            "Fajita, chicken, in a wrap" to FoodGroup.Mexican, "Chicken fajita filling" to FoodGroup.Chicken, "Chilli con carne" to FoodGroup.Chilli, "Shepherd's pie" to FoodGroup.PotatoToppedPie, "Steak pie" to FoodGroup.Pie,
            "Apple pie" to FoodGroup.Dessert, "Burger in a bun" to FoodGroup.BurgerInBun, "Sausage casserole" to FoodGroup.Stew, "Sausage roll" to FoodGroup.ColdPastry, "Avocado on toast" to FoodGroup.OnToast,
            "Chicken Caesar salad" to FoodGroup.MealSalad, "Lettuce" to FoodGroup.Salad, "Doner kebab in pitta with salad" to FoodGroup.Kebab, "Blueberry muffin" to FoodGroup.Cake, "English muffin" to FoodGroup.Spreadable,
        )
        expected.forEach { (name, group) -> assertEquals(group, FoodGroup.of(name), name) }
    }

    private fun together(vararg names: String) =
        Pairings.predict(names.map { PlateItem("cofid:$it", it) }, dinner, today, emptyList(), isOneMeal = true).map { it.key.removePrefix("cofid:") }

    @Test
    fun `a whole dish needs none of its ingredients`() {
        assertEquals(listOf("parmesan", "mixed-side-salad-no-dressing"), together("Spaghetti bolognese", "Garlic bread"))
        assertEquals(listOf("naan", "pakora-bhajia-onion-homemade", "chutney-mango-sweet", "raita-homemade"), together("Chicken curry", "White rice, basmati"))
        assertEquals(listOf("apple", "cola", "banana"), together("Ham sandwich", "Potato crisps"))
        assertEquals(listOf("carrots", "broccoli", "green-beans", "baked-beans"), together("Shepherd's pie", "Peas, frozen"))
    }

    @Test
    fun `a meal with a main gets no second one, unless that is what is eaten`() {
        assertFalse("pork-sausages" in together("Sirloin steak, lean", "Mashed potato"))
        assertTrue("pork-sausages" in together("Mashed potato"))
        val steak = PlateItem("cofid:steak", "Sirloin steak, lean")
        val mash = PlateItem("cofid:mash", "Mashed potato")
        val sausages = PlateItem("cofid:pork-sausages", "Pork sausages")
        assertEquals("cofid:pork-sausages", predict(listOf(steak, mash), meals(6, steak, mash, sausages)).first())
    }

    @Test
    fun `half a year of meals is ranked at once`() {
        val foods = List(300) { PlateItem("own:$it", "Food number $it") }
        val history = (0 until 180L).flatMap { day -> (1..4L).map { slot -> PastMeal(today - day, slot, List(4) { foods[((day * 7 + slot * 31 + it * 13) % 300).toInt()] }) } }
        // The quickest of several runs: a busy build machine can stall any one of them.
        val quickest = (1..30).minOf { measureNanoTime { Pairings.predict(listOf(chicken, chips, wrap), dinner, today, history) } } / 1e6
        assertTrue(quickest < 30, "took $quickest ms")
    }
}
