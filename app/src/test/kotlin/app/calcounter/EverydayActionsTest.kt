package app.calcounter

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import app.calcounter.data.QuickCalories
import app.calcounter.data.db.SavedMealItemEntity
import app.calcounter.data.db.WeighInEntity
import app.calcounter.data.db.toColumns
import app.calcounter.domain.Activity
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Sex
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class EverydayActionsTest : AppTest() {
    private val today = LocalDate.now()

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
            type("Snack plate", "Name")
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

            scrollListTo(hasText("How much it makes"))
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

            tap(hasContentDescription(" ${LocalDate.now().minusDays(1).dayOfMonth}, ", substring = true))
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
            tap("You burn about 2,759 kcal a day")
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
            see("Leave out your exercise, because that is added to your goal on the day.")
            awaitNo("Exercise 3 to 5 days")
            tap("On my feet a bit")
            tap("Save goals")
            see(hasText("2,450 kcal", substring = true))
            tap("Water, exercise and weight")
            see(hasText("Burn 300 kcal, eat 300 kcal more that day.", substring = true))
        }
    }
}
