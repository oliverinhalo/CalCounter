package app.calcounter

import app.calcounter.data.Backup
import app.calcounter.data.Portion
import app.calcounter.data.ReadItem
import app.calcounter.data.knownGrams
import app.calcounter.data.settings.Settings
import app.calcounter.domain.Food
import app.calcounter.domain.MeasureCatalog
import app.calcounter.ui.Target
import app.calcounter.ui.add.MealDraft
import app.calcounter.ui.amountText
import app.calcounter.ui.food.FoodDraft
import app.calcounter.ui.food.PortionScreenState
import app.calcounter.ui.food.PortionViewModel
import app.calcounter.voice.VoiceState
import app.calcounter.voice.spokenOrNull
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** Food from restaurant chains, much of which nobody publishes a weight for. */
class MenuFoodsTest : AppTest() {
    private fun read(words: String) = runBlocking { app.mealReader.read(words) }

    private fun said(words: String): String {
        val portion = assertIs<ReadItem.Found>(read(words).single(), words).portion
        return "${portion.food.brand}: ${portion.food.name}, ${portion.amountText()}, ${Math.round(portion.nutrients.kcal)} kcal"
    }

    private val today = LocalDate.of(2026, 12, 23)

    private fun menu(slug: String): Food = runBlocking { app.foods.get(Food.MENU + slug)!! }

    @Test
    fun `a chain's food is found the way people say it`() {
        val expected = mapOf(
            "big mac" to "McDonald's: Big Mac, Portion, 493 kcal",
            "a mcdonalds big mac" to "McDonald's: Big Mac, Portion, 493 kcal",
            "maccies cheeseburger" to "McDonald's: Cheeseburger, Portion, 298 kcal",
            "whopper" to "Burger King: Whopper, Portion (287 g), 602 kcal",
            "bk whopper" to "Burger King: Whopper, Portion (287 g), 602 kcal",
            "greggs sausage roll" to "Greggs: Sausage roll, Portion (103 g), 329 kcal",
            "greggs steak bake" to "Greggs: Steak bake, Portion (136 g), 408 kcal",
            "kfc zinger burger" to "KFC: Zinger burger, Portion, 420 kcal",
            "nandos spicy rice" to "Nando's: Spicy rice, Portion, 246 kcal",
            "pret a manger sausage roll" to "Pret: Sausage roll, Portion (110 g), 376 kcal",
            "wagamama chicken katsu curry" to "Wagamama: Chicken katsu curry, Portion (539 g), 889 kcal",
        )
        assertEquals(expected.map { "${it.key} -> ${it.value}" }.joinToString("\n"), expected.keys.joinToString("\n") { "$it -> ${said(it)}" })
    }

    @Test
    fun `sizes and numbers count`() {
        val expected = mapOf(
            "mcdonalds fries" to "McDonald's: Fries, Medium (114 g), 337 kcal",
            "large mcdonalds fries" to "McDonald's: Fries, Large (150 g), 443 kcal",
            "small mcdonalds fries" to "McDonald's: Fries, Small (80 g), 237 kcal",
            "6 chicken mcnuggets" to "McDonald's: Chicken McNuggets, 6 × McNugget, 261 kcal",
            "chicken mcnuggets" to "McDonald's: Chicken McNuggets, Portion of 9, 391 kcal",
            "2 big macs" to "McDonald's: Big Mac, 2 × portion, 986 kcal",
            "footlong subway meatball marinara" to "Subway: Meatball marinara (pork & beef) sub, Footlong (424 g), 798 kcal",
            "large kfc popcorn chicken" to "KFC: Popcorn chicken, Large, 465 kcal",
        )
        assertEquals(expected.map { "${it.key} -> ${it.value}" }.joinToString("\n"), expected.keys.joinToString("\n") { "$it -> ${said(it)}" })
    }

    @Test
    fun `nothing is weighed when the menu gives no weight`() {
        val bigMac = menu("mcdonalds-big-mac")
        val measures = MeasureCatalog.forFood(bigMac, bigMac.defaultState)
        assertEquals(listOf("Portion"), measures.map { it.label })
        val portion = Portion.initial(bigMac, bigMac.defaultState)
        assertNull(portion.knownGrams)
        assertEquals("McDonald's: Big Mac, Portion, 493 kcal", said("250 g big mac"), "nobody knows what 250 g of it have")

        val entry = portion.toEntry(today, 1)
        assertNull(entry.knownGrams)
        assertEquals("Portion", entry.amountText())
        assertEquals("\"2026-12-23\",\"\",\"Big Mac\",\"McDonald's\",\"\",,493.0", Backup.csv(listOf(entry), emptyMap()).lines()[1].split(",").take(7).joinToString(","))
        assertTrue(Backup.csv(listOf(entry), emptyMap()).trim().endsWith("\"1 × Portion\""))
    }

    @Test
    fun `weights are offered where the menu gives them`() {
        val whopper = menu("burger-king-whopper")
        assertEquals(listOf("g", "Portion"), MeasureCatalog.forFood(whopper, whopper.defaultState).map { it.label })
        assertEquals("Burger King: Whopper, 150 g, 315 kcal", said("150 g whopper"))
    }

    @Test
    fun `what was logged is offered again and can be changed`() = runBlocking {
        val nuggets = menu("mcdonalds-chicken-mcnuggets")
        val six = MeasureCatalog.forFood(nuggets, nuggets.defaultState).first { it.label == "McNugget" }
        app.diary.add(Portion(nuggets, nuggets.defaultState, six, 6.0).toEntry(today, 1))
        assertEquals("McDonald's: Chicken McNuggets, 6 × McNugget, 261 kcal", said("chicken mcnuggets"))
    }

    private fun open(key: String, entryId: Long) = PortionViewModel(app, key, Target(today.toEpochDay(), 1), entryId).also { screen ->
        waitUntil("the food") { screen.state is PortionScreenState.Ready }
    }

    private val PortionViewModel.shown get() = assertIs<PortionScreenState.Ready>(state).value

    @Test
    fun `an entry without a weight is changed by the portion`() = runBlocking {
        val bigMac = menu("mcdonalds-big-mac")
        val id = app.diary.add(Portion.initial(bigMac, bigMac.defaultState).toEntry(today, 1))
        val screen = open(bigMac.key, id)
        assertEquals("1", screen.shown.amount)
        screen.setAmount("60")
        assertNull(screen.shown.probablyGrams, "60 g of it can't be worked out")
        screen.setAmount("2")
        screen.save {}
        waitUntil("the change") { runBlocking { app.diary.entry(id)!!.quantity } == 2.0 }
        assertEquals("2 × portion" to 986, app.diary.entry(id)!!.let { it.amountText() to Math.round(it.nutrients.kcal).toInt() })
    }

    @Test
    fun `a saved meal weighs nothing when part of it does`() = runBlocking {
        val lunch = listOf("big mac", "mcdonalds fries").map { assertIs<ReadItem.Found>(read(it).single()).portion.toEntry(today, 1) }
        val id = app.savedMeals.saveFromDiary("Maccies", lunch)
        val meal = app.savedMeals.get(id)!!
        val food = meal.toFood()!!
        assertEquals(listOf("Serving"), MeasureCatalog.forFood(food, food.defaultState).map { it.label })
        val portion = Portion.initial(food, food.defaultState)
        assertEquals("Serving" to 830, portion.amountText() to Math.round(portion.nutrients.kcal).toInt())

        val entry = app.diary.add(portion.copy(quantity = 2.0).toEntry(today, 1))
        app.savedMeals.delete(id)
        val screen = open(food.key, entry)
        assertEquals("2" to "Serving", screen.shown.amount to screen.shown.measure.label, "deleting the meal doesn't change what was had")
        assertEquals(1660, Math.round(screen.shown.portion!!.nutrients.kcal).toInt())

        val cooked = meal.copy(entity = meal.entity.copy(cookedGrams = 400.0)).toFood()!!
        assertEquals("Serving (400 g)", Portion.initial(cooked, cooked.defaultState).amountText())
    }

    @Test
    fun `an answer out loud counts what has no weight`() {
        val asked = VoiceState.Checking(MealDraft(app).apply { add(read("6 chicken mcnuggets")) }, runBlocking { app.diary.meals() }.first(), today, null, onlyAsksWhatIsInIt = true)
        assertEquals("Chicken McNuggets, 6 McNugget: 261 calories, 15 grams of protein.", asked.spokenOrNull(Settings()))
    }

    @Test
    fun `an own version starts from one portion`() {
        val draft = FoodDraft.of(menu("mcdonalds-big-mac"))
        assertEquals("493", draft.kcal)
    }
}
