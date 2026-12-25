package app.calcounter

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import app.calcounter.data.Portion
import app.calcounter.data.QuickCalories
import app.calcounter.data.SavedMealRepository.Companion.toIngredients
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.SavedMealEntity
import app.calcounter.data.db.SavedMealItemEntity
import app.calcounter.data.db.WeighInEntity
import app.calcounter.data.db.toColumns
import app.calcounter.domain.Activity
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Pace
import app.calcounter.domain.Sex
import app.calcounter.domain.StateKind
import app.calcounter.domain.WeightUnit
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class EverydayActionsTest : AppTest() {
    private val today = LocalDate.now()

    private fun named(day: LocalDate) = hasContentDescription("${day.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK))},", substring = true)

    private fun mealOf(food: String) = runBlocking { app.diary.meals() }.first { meal -> meal.id == diary().first { it.name == food }.mealId }.name

    private fun hold(food: String) {
        see(food)
        compose.onNode(hasText(food)).performTouchInput { longClick() }
    }

    @Test
    fun `a meal is saved from the diary, changed, logged and deleted`() {
        skipSetup()
        logged("cofid:banana", "cofid:almonds")
        val saved = { runBlocking { app.savedMeals.observe().first() } }
        val foods = { saved().single().items.map { it.name } }
        launch().use {
            tap(hasContentDescription("Breakfast options"))
            tap("Save as a meal")
            see("Banana and almonds")
            tap(hasText("Banana and almonds"))
            compose.onNode(hasSetTextAction()).performTextInput("Snack plate")
            tap(hasText("Save") and hasClickAction())
            await("the meal") { saved().isNotEmpty() }

            tap("Meals")
            tap("Snack plate")
            type("Big plate", "Name")
            await("the name") { saved().single().entity.name == "Big plate" }
            tap(hasContentDescription("Remove Almonds"))
            await("one food less") { foods() == listOf("Banana") }

            tap("Add ingredient")
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextReplacement("porridge oats")
            tap("Porridge oats")
            tap(addButton)
            await("one food more") { foods() == listOf("Banana", "Porridge oats") }
            tap(hasContentDescription("Back"))

            type("2", "Servings")
            type("400-150", "Cooked weight")
            await("the weight") { saved().single().entity.run { servings to cookedGrams } == 2.0 to 250.0 }
            tap("Log this meal")
            tap(addButton)
            await("diary change") { diary().size == 3 }
            assertEquals(saved().single().perServing.kcal, diary().first { it.name == "Big plate" }.nutrients.kcal, 0.5)

            val meal = saved().single().key
            tap(hasContentDescription("Delete this meal"))
            await("no meal") { saved().isEmpty() }
            see("Meals and foods")
            tap("Undo")
            await("the same meal") { saved().singleOrNull()?.key == meal }
            assertEquals(3, diary().size)
        }
    }

    @Test
    fun `a saved meal is logged as separate foods, or split up later`() {
        skipSetup()
        logged("cofid:banana", "cofid:almonds", day = today.minusDays(3))
        val eaten = runBlocking { app.diary.observeDay(today.minusDays(3)).first() }
        runBlocking { app.savedMeals.saveFromDiary("Snack plate", eaten) }
        val names = { diary().map { it.name } }
        val tapInside = { text: String ->
            see(text)
            compose.onNode(hasText(text)).performScrollTo()
            tap(text)
        }
        launch().use {
            tap("Meals")
            tap("Snack plate")
            tap("Log this meal")
            tapInside("What's in it")
            tapInside("Add as separate foods")
            await("both foods") { names() == listOf("Banana", "Almonds") }
            assertEquals(eaten.map { it.nutrients }, diary().map { it.nutrients })
            see("Add food")
            tap("Undo")
            await("an empty diary") { diary().isEmpty() }

            tap("Meals")
            tap("Snack plate")
            tap("Log this meal")
            tap(addButton)
            await("the meal") { names() == listOf("Snack plate") }
            tap(hasContentDescription("Back"))
            tap("Diary")
            tap("Snack plate")
            tapInside("What's in it")
            tapInside("Split into separate foods")
            await("both foods instead") { names() == listOf("Banana", "Almonds") }
            tap("Undo")
            await("the meal again") { names() == listOf("Snack plate") }
        }
    }

    @Test
    fun `what is left of yesterday's dish is added in one tap`() {
        skipSetup()
        logged("cofid:chilli-con-carne", day = today.minusDays(3))
        runBlocking {
            val ingredients = app.diary.observeDay(today.minusDays(3)).first().flatMap { it.toIngredients() }
            val dish = app.savedMeals.withKey("meal:" + app.savedMeals.save(SavedMealEntity(name = "Friday chilli", servings = 4.0, cookedGrams = null, updatedAt = 0), ingredients))!!.toFood()!!
            val dinner = app.diary.meals().first { it.kind == MealKind.Dinner }
            app.diary.add(Portion.initial(dish, StateKind.AsEaten).toEntry(today.minusDays(1), dinner.id))
        }
        launch().use {
            see("Friday chilli from yesterday")
            compose.onAllNodes(hasContentDescription("Add friday chilli from yesterday", substring = true)).onFirst().performScrollTo().performClick()
            await("the leftovers") { diary().map { it.name } == listOf("Friday chilli") }
        }
    }

    @Test
    fun `a new meal without a name is named after what is in it`() {
        skipSetup()
        val names = { runBlocking { app.savedMeals.observe().first() }.map { it.entity.name } }
        val add = { food: String ->
            tap("Add ingredient")
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextReplacement(food.lowercase())
            tap(food)
            tap(addButton)
            tap(hasContentDescription("Back"))
        }
        launch().use {
            tap("Meals")
            tap("New meal")
            add("Banana")
            add("Almonds")
            tap("Log this meal")
            tap(addButton)
            await("the logged meal") { diary().singleOrNull()?.name == "Banana and almonds" }
            see(hasText("Banana and almonds") and hasSetTextAction())

            type("", "Name")
            await("no name") { names() == listOf("") }
            tap(hasContentDescription("Remove Almonds"))
            see("Log this meal")
            tap(hasContentDescription("Back"))
            await("the new name") { names() == listOf("Banana") }

            tap(hasContentDescription("New meal or food"))
            tap("New meal")
            see("What goes in it?")
            await("the empty meal") { names().size == 2 }
            tap(hasContentDescription("Back"))
            await("only the one with food") { names() == listOf("Banana") }
        }
    }

    @Test
    fun `what is in a saved meal is changed by a tap on it`() {
        skipSetup()
        logged("cofid:porridge-oats", "cofid:almonds")
        runBlocking {
            val breakfast = app.diary.meals().first()
            app.diary.add(QuickCalories.entry("Smoothie", Nutrients(200.0, 0.0, 0.0, 0.0), today, breakfast.id))
            val id = app.savedMeals.saveFromDiary("Mornings", diary())
            val ofDeletedFood = SavedMealItemEntity(0, id, 0, "own:deleted", "Flapjack", null, null, 120.0, 2.0, "Slice", Nutrients(480.0, 6.0, 60.0, 24.0).toColumns())
            app.savedMeals.addItems(id, listOf(ofDeletedFood), before = 0)
        }
        val items = { runBlocking { app.savedMeals.observe().first() }.single().items }
        launch().use {
            tap("Meals")
            tap("Mornings")
            tap(hasText("Almonds"))
            see(hasText("Save,", substring = true))
            tap("Grams")
            compose.onNode(hasSetTextAction()).performTextReplacement("40")
            tap(hasText("Save,", substring = true))
            await("the amount") { items().map { it.name to it.grams }[2] == "Almonds" to 40.0 }
            assertEquals(listOf("Flapjack", "Porridge oats", "Almonds", "Smoothie"), items().map { it.name })

            tap(hasText("Smoothie"))
            type("250", "Energy")
            tap("Save calories")
            await("the calories") { items().last().nutrients.kcal == 250.0 }

            tap(hasText("Flapjack"))
            see(hasText("Save, 480 kcal"))
            compose.onNode(hasSetTextAction()).performTextReplacement("1")
            tap("Save, 240 kcal")
            await("one slice") { items().first().run { grams == 60.0 && nutrients.kcal == 240.0 && measureLabel == "Slice" } }
        }
    }

    @Test
    fun `the amount of a food in the diary is typed without a tap on it first`() {
        skipSetup()
        logged("cofid:porridge-oats")
        launch().use {
            tap("Porridge oats")
            see(hasSetTextAction() and isFocused())
            compose.onNode(hasSetTextAction()).performClick()
            compose.waitForIdle()
            compose.onNode(hasSetTextAction()).performTextInput("3")
            compose.onNode(hasSetTextAction()).performClick()
            compose.waitForIdle()
            compose.onNode(hasSetTextAction()).performTextInput("5")
            tap(hasText("Save,", substring = true))
            await("the amount") { diary().single().quantity == 35.0 }
        }
    }

    @Test
    fun `a day is found in its month and opened with one tap, and takes a copy the same way`() {
        skipSetup()
        val lastMonth = today.withDayOfMonth(1).minusDays(12)
        val another = lastMonth.minusDays(8)
        logged("cofid:banana", day = lastMonth)
        launch().use {
            tap("Today")
            see(named(today))
            tap(hasContentDescription("Previous month"))
            see("1 day logged, 91 kcal a day")
            tap(named(lastMonth))
            see("Banana")

            tap(hasContentDescription("More"))
            tap("Select foods")
            tap("All")
            tap("Move or copy")
            tap("Other day")
            tap(named(another))
            tap("Copy")
            await("the copy") { diary(another).map { it.name } == listOf("Banana") }
        }
    }

    @Test
    fun `a tap on protein shows the foods it came from`() {
        skipSetup()
        logged("cofid:banana", "cofid:almonds")
        launch().use {
            tap(hasContentDescription("Protein ", substring = true))
            see("Nutrients")
            see(hasText("Almonds") and hasText(" g", substring = true))
            tap(hasText("Fibre"))
            see("Adults are advised to have at least 30 g a day.")
        }
    }

    @Test
    fun `yesterday's food is copied, and one food is moved and logged again`() {
        skipSetup()
        logged("cofid:banana", "cofid:almonds", day = today.minusDays(1))
        launch().use {
            tap(hasContentDescription("More"))
            tap("Copy all of yesterday")
            await("the copy") { diary().size == 2 }
            tap("Undo")
            await("the undo") { diary().isEmpty() }
            tap(hasContentDescription("Breakfast options"))
            tap("Copy from yesterday")
            await("the copy") { diary().size == 2 }

            hold("Almonds")
            tap("Move to Lunch")
            await("the move") { mealOf("Almonds") == "Lunch" }
            assertEquals("Breakfast", mealOf("Banana"))
            hold("Almonds")
            tap("Delete")
            await("one food less") { diary().map { it.name } == listOf("Banana") }

            tap(named(today.minusDays(1)))
            see("Yesterday")
            hold("Banana")
            tap("Log again today")
            await("the same again") { diary().size == 2 }
            tap("Today")
            await("both") { compose.onAllNodes(hasText("Banana")).fetchSemanticsNodes().size == 2 }
        }
    }

    @Test
    fun `a meal of the day is added, renamed and deleted without losing its food`() {
        skipSetup()
        val names = { runBlocking { app.diary.meals() }.map { it.name } }
        val before = names()
        launch().use {
            tap("Settings")
            tap("Meals and reminders")
            tap("Add a meal")
            type("Second breakfast", "Name")
            tap("Save meal")
            await("the meal") { "Second breakfast" in names() }
            tap("Second breakfast")
            type("Elevenses", "Name")
            tap("Save meal")
            await("the name") { "Elevenses" in names() && "Second breakfast" !in names() }

            val banana = runBlocking { app.foods.get("cofid:banana") }!!
            logged(banana.key)
            runBlocking { app.diary.update(diary().single().copy(mealId = app.diary.meals().first { it.name == "Elevenses" }.id)) }
            tap("Elevenses")
            tap("Delete meal and move its food")
            await("no meal") { names() == before }
            assertEquals("Banana", diary().single().name)
            tap(hasContentDescription("Back"))
            tap("Diary")
            see("Banana")
        }
    }

    @Test
    fun `a spoon that was weighed counts from then on, and a favourite is kept`() {
        skipSetup()
        launch().use {
            find("porridge oats", "Porridge oats")
            scrollTo("Heaped tablespoon")
            tap("Heaped tablespoon")
            tap("Set weight")
            type("60/4", "Weight")
            tap("Save weight")
            see("15 g")
            tap(hasContentDescription("Add to favourites"))
            see(hasContentDescription("Remove from favourites"))
            tap(addButton)
            await("diary change") { diary().size == 1 }
            assertEquals(15.0, diary().single().grams)

            tap(hasContentDescription("Back"))
            tap("Porridge oats")
            see("15 g")
            tap("Set weight")
            tap("Go back to the typical weight")
            see("≈ 11 g")
            tap(hasContentDescription("Remove from diary"))
            await("diary change") { diary().isEmpty() }

            tap("Add food")
            tap("Favourites")
            tap(hasContentDescription("Add Porridge oats, ", substring = true))
            await("the favourite") { diary().singleOrNull()?.name == "Porridge oats" }
        }
    }

    @Test
    fun `a weigh-in and the goal weight are corrected and removed`() {
        skipSetup()
        runBlocking { app.body.saveWeight(WeighInEntity(today.minusDays(1).toEpochDay(), 81.0, takenAt = 0)) }
        val weight = { runBlocking { app.body.latestWeight() } }
        val goal = { runBlocking { app.settings.current().goalWeightKg } }
        val enter = { kg: String ->
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextReplacement(kg)
        }
        launch().use {
            tap("Trends")
            scrollListTo(hasText("Goal weight"))
            tap("Goal weight")
            enter("75")
            tap("Save goal weight")
            await("the goal") { goal() == 75.0 }

            scrollListTo(hasText("Weigh-ins"))
            tap("Weigh-ins")
            tap(hasText("Yesterday") and hasClickAction())
            enter("80.4")
            tap("Save weight")
            await("the weight") { weight()?.kg == 80.4 }

            tap("Weigh-ins")
            tap(hasText("Yesterday") and hasClickAction())
            tap("Remove this weigh-in")
            await("no weight") { weight() == null }
        }
    }

    @Test
    fun `a new food asks for the rest of the label only when it's wanted`() {
        skipSetup()
        fun type(text: String, label: String) = compose.onNode(hasText(label) and hasSetTextAction()).performScrollTo().performTextReplacement(text)
        launch().use {
            tap("Meals")
            tap("New food")
            type("Iced coffee", "Name")
            tap("Per 100 ml")
            for ((label, per100) in listOf("Energy" to "58", "Fat" to "1.6", "Carbs" to "9.1", "Protein" to "1.7")) type(per100, label)
            awaitNo("Salt")
            tap("Add saturates, sugars, fibre and salt")
            type("0.1", "Salt")
            type("", "Salt")
            compose.waitForIdle()
            type("0.12", "Salt")
            tap("Add the size of a serving or pack")
            type("250", "Whole pack")
            tap("Save food")
            awaitNo("Save food")
            val food = runBlocking { app.foods.observeOwn().first() }.single()
            assertEquals(listOf(58.0, 0.12, null), food.defaultState.per100.run { listOf(kcal, salt, fibre) })
            assertEquals(true to 250.0, food.isLiquid to food.packGrams)
        }
    }

    @Test
    fun `what the goal is worked out from is one line until it's changed`() {
        skipSetup()
        runBlocking {
            app.settings.update { it.copy(sex = Sex.Female, birthYear = LocalDate.now().year - 30, heightCm = 165.0, activity = Activity.Moderate) }
            app.body.logWeight(LocalDate.now(), 62.0)
        }
        launch().use {
            tap("Settings")
            tap("Daily goals")
            tap("Work it out for me")
            see("Female, 30, 165 cm, 62.0 kg, exercise 3 to 5 days")
            awaitNo("How active are you?")
            tap("Change")
            compose.onNode(hasText("Weight") and hasSetTextAction()).performScrollTo().performTextReplacement("60")
            see("Female, 30, 165 cm, 60.0 kg, exercise 3 to 5 days")
            tap("Save goals")
            await("the weight") { runBlocking { app.body.latestWeight() }?.kg == 60.0 }
        }
    }

    @Test
    fun `losing or gaining starts at a usual pace, which can be changed`() {
        skipSetup()
        runBlocking {
            app.settings.update { it.copy(sex = Sex.Male, birthYear = LocalDate.now().year - 30, heightCm = 180.0, activity = Activity.Moderate, weightUnit = WeightUnit.Kilograms) }
            app.body.logWeight(LocalDate.now(), 80.0)
        }
        launch().use {
            tap("Settings")
            tap("Daily goals")
            tap("Work it out for me")
            see("You eat what you burn.")
            awaitNo("0.5 kg a week")
            tap("Lose weight")
            see(isSelected() and hasText("0.5 kg a week"))
            see("That's 550 kcal a day less than you burn.")
            tap("0.75 kg a week")
            tap("Lose weight")
            see(isSelected() and hasText("0.75 kg a week"))
            tap("Gain weight")
            see("That's 275 kcal a day more than you burn.")
            tap("Save goals")
            await("the goal") { runBlocking { app.settings.current() }.run { pace == Pace.GainSlowly && goalKcal == 3030 } }
        }
    }

    @Test
    fun `exercise is never both in the goal and added to it without a warning`() {
        skipSetup()
        runBlocking {
            app.settings.update { it.copy(sex = Sex.Male, birthYear = LocalDate.now().year - 30, heightCm = 180.0, activity = Activity.Moderate) }
            app.body.logWeight(LocalDate.now(), 80.0)
        }
        launch().use {
            tap("Settings")
            tap("Daily goals")
            tap("Work it out for me")
            tap("You burn about 2,760 kcal a day")
            see("At rest it's 1,780 kcal, and the rest comes from how active you are.")
            tap("Save goals")
            see(hasText("2,760 kcal", substring = true))
            tap("Water, exercise and weight")
            see("Leave this off: your goal already includes your exercise.")
            tap("Add exercise to my goal")
            see(hasText("it now counts twice", substring = true))
            tap(hasContentDescription("Back"))
            tap("Daily goals")
            tap("Work it out for me")
            see("Leave out your exercise. It's added on the day.")
            awaitNo("Exercise 3 to 5 days")
            tap("On my feet a bit")
            tap("Save goals")
            see(hasText("2,450 kcal", substring = true))
            tap("Water, exercise and weight")
            see(hasText("Burn 300 kcal, eat 300 kcal more that day.", substring = true))
        }
    }

    @Test
    fun `the pan is taken off in one tap next time`() {
        skipSetup()
        val weight = hasContentDescription("Weight in grams")
        fun weigh(typed: String) {
            tap(weight)
            compose.onNode(weight).performTextReplacement(typed)
        }
        launch().use {
            find("cooked basmati rice", "White rice, basmati")
            weigh("1250−380")
            awaitNo("Less your pan")
            tap(addButton)
            await("the rice") { diary().singleOrNull()?.grams == 870.0 }

            tap(hasContentDescription("Back"))
            find("cooked basmati rice", "White rice, basmati")
            weigh("300")
            awaitNo("Less your pan")
            weigh("980")
            see("Less your pan")
            tap("380 g")
            see(hasText("= 600 g", substring = true))
            awaitNo("Less your pan")
            tap(addButton)
            await("less the pan") { diary().map { it.grams } == listOf(870.0, 600.0) }
        }
    }

    @Test
    fun `sums and shared food in the search are worked out`() {
        skipSetup()
        launch().use {
            tap("Add food")
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextReplacement("1250-380g cooked rice, 500g mince between 4")
            tap(hasText("Add 2 foods", substring = true))
            await("the share") { diary().map { it.grams } == listOf(870.0, 125.0) }
        }
    }
}
