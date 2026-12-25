package app.calcounter

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.KeyCharacterMap
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.core.net.toUri
import androidx.test.core.app.ActivityScenario
import app.calcounter.data.KnownCalories
import app.calcounter.data.Portion
import app.calcounter.data.QuickCalories
import app.calcounter.data.db.ExerciseEntity
import app.calcounter.data.settings.ViewStyle
import app.calcounter.domain.Activity as HowActive
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.Exercise
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasurePrecision
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Pace
import app.calcounter.domain.Sex
import app.calcounter.domain.StateKind
import app.calcounter.domain.WeightUnit
import app.calcounter.ui.Target
import app.calcounter.ui.food.FoodDraft
import app.calcounter.ui.scan.ScanMode
import app.calcounter.ui.scan.ScanState
import app.calcounter.ui.scan.ScanViewModel
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf

class AppFlowTest : AppTest() {
    @Test
    fun `first run, then logging a cooked food`() {
        runBlocking { app.settings.update { it.copy(setupDone = false, checkUpdates = false) } }
        launch().use {
            tap("I'll type it in")
            tap("Start tracking")
            find("chicken breast", "Chicken breast, skinless")
            tap("Grilled")
            compose.onNode(hasSetTextAction()).performTextReplacement("150")
            tap(addButton)
            await("diary change") { diary().isNotEmpty() }
            val entry = diary().single()
            assertEquals("Grilled", entry.stateLabel)
            assertEquals(150.0, entry.grams)
            tap(hasContentDescription("Back"))
            see("150 g")
        }
    }

    @Test
    fun `the brand of an everyday food can still be chosen`() {
        skipSetup()
        launch().use {
            find("banana", "Banana")
            tap(hasContentDescription("Back"))
            tap(hasContentDescription("Choose a brand or kind of Banana"))
            see(hasContentDescription("Hide kinds of Banana"))
            compose.onAllNodes(hasContentDescription("Add ", substring = true))[1].performClick()
            await("diary change") { diary().isNotEmpty() }
            assertTrue(diary().single().foodKey.startsWith("off:"))
        }
    }

    @Test
    fun `tapping add twice logs once`() {
        skipSetup()
        launch().use {
            find("banana", "Banana")
            see(hasText("Leaves", substring = true))
            val button = compose.onNode(addButton)
            button.performTouchInput {
                down(center); up()
                advanceEventTime(40)
                down(center); up()
            }
            await("diary change") { diary().isNotEmpty() }
            see("Food, brand or meal")
            assertEquals(1, diary().size)
        }
    }

    @Test
    fun `correcting a food from the diary changes the entry instead of adding one`() {
        skipSetup()
        launch().use {
            find("banana", "Banana")
            tap(addButton)
            await("diary change") { diary().size == 1 }
            tap(hasContentDescription("Back"))
            tap("Banana")
            tap(hasContentDescription("Edit this food"))
            type("Red banana", "Name")
            tap("Save food")
            tap(hasText("Save,", substring = true))
            await("diary change") { diary().single().name == "Red banana" }
        }
    }

    @Test
    fun `a swiped entry comes back in full when undone`() {
        skipSetup()
        launch().use {
            find("banana", "Banana")
            tap(addButton)
            await("diary change") { diary().size == 1 }
            tap(hasContentDescription("Back"))
            see("Banana")
            compose.onNode(hasText("Banana")).performTouchInput { swipeLeft() }
            await("diary change") { diary().isEmpty() }
            see("Removed Banana")
            tap("Undo")
            await("diary change") { diary().size == 1 }
            tap("Banana")
            see(hasText("Save,", substring = true))
            assertEquals(1, diary().size)
        }
    }

    @Test
    fun `fast typing keeps every letter in order`() {
        skipSetup()
        launch().use {
            tap("Add food")
            typeWithoutWaiting("chicken breast")
            see(hasSetTextAction() and hasText("chicken breast"))
            tap("Chicken breast, skinless")
            see(hasText("Add,", substring = true))
            tap(hasSetTextAction())
            typeWithoutWaiting("1875")
            see(hasSetTextAction() and hasText("1875"))
        }
    }

    private fun typeWithoutWaiting(text: String) {
        see(hasSetTextAction() and isFocused())
        val keys = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(text.toCharArray())
        compose.mainClock.autoAdvance = false
        keys.forEach { key ->
            compose.onNode(hasSetTextAction()).performKeyPress(KeyEvent(key))
            if (key.action == android.view.KeyEvent.ACTION_UP) compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun `cooking adds the oil and the next food is suggested`() {
        skipSetup()
        launch().use {
            find("chicken breast", "Chicken breast, skinless")
            compose.onNode(hasSetTextAction()).performTextReplacement("180")
            scrollTo("Stainless steel pan")
            tap("Stainless steel pan")
            scrollTo("Butter for basting")
            tap("Butter for basting")
            tap(addButton)
            await("diary change") { diary().isNotEmpty() }
            val chicken = diary().single()
            assertEquals("stainless", chicken.cooking?.method)
            assertEquals(listOf(AdditionRole.Fat to 7.0, AdditionRole.Baste to 15.0, AdditionRole.Salt to 0.9, AdditionRole.Pepper to 0.2), chicken.cooking?.additions?.map { it.role to it.grams })
            assertEquals(chicken.nutrients.kcal, chicken.foodNutrients.kcal + chicken.cooking!!.toPlan().cooking.nutrients.kcal, 1e-6)

            see("Goes with chicken breast")
            tap(hasContentDescription("Add White rice, basmati", substring = true))
            await("diary change") { diary().size == 2 }
            val rice = diary().last()
            assertEquals("White rice, basmati" to StateKind.Uncooked, rice.name to rice.stateKind)
            assertTrue(rice.grams in 50.0..80.0, "a normal helping, weighed dry, not ${rice.grams} g")

            tap(hasContentDescription("Back"))
            tap("Chicken breast, skinless")
            see("Stainless steel pan")
            tap(hasText("Save,", substring = true))
            await("diary") { compose.onAllNodes(hasText("Add food")).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(chicken.cooking, diary().first().cooking)
            assertEquals(chicken.nutrients.kcal, diary().first().nutrients.kcal, 1e-6)
        }
    }

    @Test
    fun `what goes with a typed meal is added to it in one tap, and stays while the typing goes on`() {
        skipSetup()
        launch().use {
            tap("Add food")
            val field = compose.onNode(hasSetTextAction())
            field.performTextReplacement("180g grilled chicken, oven chips")
            val broccoli = hasText("Broccoli") and isToggleable()
            await("what goes with it") { compose.onAllNodes(broccoli).fetchSemanticsNodes().isNotEmpty() }
            tap(broccoli)
            see(hasText("Add 3 foods", substring = true))
            see(broccoli and isOn())
            tap(broccoli)
            see(hasText("Add 2 foods", substring = true))
            tap(broccoli)
            see(hasText("Add 3 foods", substring = true))

            field.performTextReplacement("180g grilled chicken, oven chips, peas")
            see(hasText("Add 4 foods", substring = true))
            field.performTextReplacement("180g grilled chicken, oven chips, 80g broccoli")
            see(hasText("Add 3 foods", substring = true))
            tap(hasText("Add 3 foods", substring = true))
            await("diary change") { diary().size == 3 }
            assertEquals(listOf("Chicken breast, skinless", "Oven chips", "Broccoli"), diary().map { it.name })
            assertEquals(80.0, diary().last().grams)
        }
    }

    @Test
    fun `the chosen pan is one line, where it's changed or removed`() {
        skipSetup()
        launch().use {
            find("chicken breast", "Chicken breast, skinless")
            scrollTo("Stainless steel pan")
            tap("Stainless steel pan")
            awaitNo("How did you cook it?")
            scrollTo("Olive oil")
            tap("Stainless steel pan")
            scrollTo("Oven")
            tap("Oven")
            awaitNo("Stainless steel pan")
            tap("Oven")
            scrollTo("Remove")
            tap("Remove")
            see("How did you cook it?")
            awaitNo("Olive oil")
        }
    }

    @Test
    fun `just a number is logged as calories`() {
        skipSetup()
        launch().use {
            tap("Add food")
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextInput("640")
            tap("Add 640 kcal")
            await("diary change") { diary().size == 1 }
            assertEquals(640.0, diary().single().nutrients.kcal, 1e-6)
            see("Usual")
        }
    }

    @Test
    fun `a whole meal is logged from one line and taken back together`() {
        skipSetup()
        launch().use {
            tap("Add food")
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextInput("180g grilled chicken breast, 200ml milk, flurble, dessert 300 kcal")
            see("\u201cflurble\u201d wasn't found")
            tap(hasText("Add 3 foods", substring = true))
            await("diary change") { diary().size == 3 }
            assertEquals(listOf("Chicken breast, skinless" to 180.0, "Milk, semi-skimmed" to 200.0), diary().take(2).map { it.name to it.grams })
            assertEquals("Grilled", diary().first().stateLabel)
            assertEquals("Dessert" to 300.0, diary().last().let { it.name to it.nutrients.kcal })
            tap("Undo")
            await("diary change") { diary().isEmpty() }
        }
    }

    @Test
    fun `a place without a menu here helps to a typical dish and to its calories`() {
        skipSetup()
        launch().use {
            tap("Add food")
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextInput("five guys")
            see(hasText("No Five Guys menu here. Type what", substring = true))
            compose.onNode(hasSetTextAction()).performTextReplacement("five guys cheeseburger")
            see(hasText("No Five Guys menu here, so this is typical", substring = true))
            see(hasText("Cheeseburger, homemade or pub", substring = true))
            compose.onNode(hasSetTextAction()).performTextReplacement("five guys cheeseburger 840 kcal")
            see("Protein, carbs and fat guessed")
            tap(hasText("Add", substring = true) and hasText("840 kcal", substring = true))
            await("diary change") { diary().size == 1 }
            assertEquals("Five guys cheeseburger" to 840.0, diary().single().let { it.name to it.nutrients.kcal })
        }
    }

    @Test
    fun `a weight typed for one food of a meal isn't a count`() {
        skipSetup()
        launch().use {
            tap("Add food")
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextInput("chicken breast, banana")
            tap("Banana")
            see("Another food")
            compose.onNode(hasText("Amount") and hasSetTextAction()).performTextReplacement("150")
            tap("Done")
            tap(hasText("Add 2 foods", substring = true))
            await("diary change") { diary().size == 2 }
            assertEquals("Banana" to 150.0, diary().last().let { it.name to it.grams })
        }
    }

    @Test
    fun `the plus logs the amount that was typed`() {
        skipSetup()
        launch().use {
            tap("Add food")
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextInput("85g banana")
            tap(hasContentDescription("Add Banana, 85 g", substring = true))
            await("diary change") { diary().isNotEmpty() }
            assertEquals("Banana" to 85.0, diary().single().let { it.name to it.grams })
        }
    }

    @Test
    fun `a weight by itself lists what is usually weighed, with that weight`() {
        skipSetup()
        launch().use {
            tap("Add food")
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextInput("180g")
            tap(hasContentDescription("Add Chicken breast, skinless, 180 g", substring = true))
            await("diary change") { diary().isNotEmpty() }
            assertEquals("Chicken breast, skinless" to 180.0, diary().single().let { it.name to it.grams })
        }
    }

    @Test
    fun `opening a result keeps the amount and state that were typed`() {
        skipSetup()
        launch().use {
            find("165g grilled chicken breast", "Chicken breast, skinless")
            see(hasSetTextAction() and hasText("165"))
            tap(addButton)
            await("diary change") { diary().isNotEmpty() }
            assertEquals("Grilled" to 165.0, diary().single().let { it.stateLabel to it.grams })
        }
    }

    @Test
    fun `calories can be logged without a food and changed later`() {
        skipSetup()
        launch().use {
            tap("Add food")
            tap(hasContentDescription("More"))
            tap("Quick calories")
            type("640", "Energy")
            tap("Add calories")
            await("diary change") { diary().isNotEmpty() }
            assertEquals(640.0, diary().single().nutrients.kcal)
            tap(hasContentDescription("Back"))
            tap("Quick calories")
            type("700", "Energy")
            tap("Save calories")
            await("diary change") { diary().single().nutrients.kcal == 700.0 }
        }
    }

    @Test
    fun `protein, carbs and fat are called a guess until one of them is typed`() {
        skipSetup()
        val fishAndChips = KnownCalories("Fish and chips", Nutrients(1240.0, 40.0, 130.0, 60.0), isRestGuessed = true)
        launch().use {
            runBlocking { app.diary.add(QuickCalories.entry(fishAndChips, LocalDate.now(), mealId = 2)) }
            tap("Fish and chips")
            type("620", "Energy")
            see("Protein, carbs and fat are guessed from a typical dish.")
            tap("Save calories")
            await("diary change") { diary().single().nutrients.toDomain() == Nutrients(620.0, 20.0, 65.0, 30.0) }
            see("Protein, carbs and fat guessed")
            tap("Fish and chips")
            type("35", "Protein")
            tap("Save calories")
            await("diary change") { diary().single().nutrients.toDomain() == Nutrients(620.0, 35.0, 65.0, 30.0) }
            see("Your own figures")
        }
    }

    @Test
    fun `yesterday's meal is one tap away`() {
        skipSetup()
        logged("cofid:banana", "cofid:almonds", day = LocalDate.now().minusDays(1))
        launch().use {
            tap(hasContentDescription("Add breakfast from yesterday", substring = true))
            await("diary change") { diary().size == 2 }
            see("Banana")
        }
    }

    @Test
    fun `the minimal view is switched on from the diary and logs just the same`() {
        skipSetup()
        launch().use {
            tap(hasContentDescription("More"))
            tap("Show just numbers")
            await("the setting") { runBlocking { app.settings.current().view } == ViewStyle.Minimal }
            find("banana", "Banana")
            tap(addButton)
            await("diary change") { diary().size == 1 }
            tap(hasContentDescription("Back"))
            see("Banana")
            tap(hasContentDescription("More"))
            tap("Show pictures")
            await("the setting") { runBlocking { app.settings.current().view } == ViewStyle.Full }
        }
    }

    @Test
    fun `several foods are moved, copied and deleted together`() {
        skipSetup()
        logged("cofid:banana", "cofid:almonds", "cofid:porridge-oats")
        assertEquals(3, diary().size)
        val tomorrow = { runBlocking { app.diary.observeDay(LocalDate.now().plusDays(1)).first() } }
        launch().use {
            see("Banana")
            compose.onNode(hasText("Banana")).performTouchInput { longClick() }
            tap("Select several")
            tap("Almonds")
            see("2 selected")
            tap("Move or copy")
            tap("Tomorrow")
            // Not the heading behind the sheet.
            tap(hasText("Lunch") and hasClickAction())
            tap("Move")
            await("the move") { diary().size == 1 && tomorrow().size == 2 }
            assertEquals(listOf("Lunch"), runBlocking { app.diary.meals() }.filter { slot -> tomorrow().any { it.mealId == slot.id } }.map { it.name })
            see("Moved 2 foods to Lunch, tomorrow")
            tap("Undo")
            await("the undo") { diary().size == 3 && tomorrow().isEmpty() }

            val before = diary().associate { it.name to it.nutrients.kcal }
            compose.onNode(hasText("Banana")).performTouchInput { longClick() }
            tap("Select several")
            tap("Almonds")
            tap("Amount")
            tap("Half")
            await("the halves") { diary().first { it.name == "Banana" }.nutrients.kcal < before.getValue("Banana") }
            assertEquals(before.mapValues { (name, kcal) -> if (name == "Porridge oats") kcal else kcal / 2 }, diary().associate { it.name to it.nutrients.kcal })
            tap("Undo")
            await("the undo") { diary().associate { it.name to it.nutrients.kcal } == before }

            tap(hasContentDescription("More"))
            tap("Select foods")
            tap("All")
            see("3 selected")
            tap("Move or copy")
            tap("Tomorrow")
            tap("Copy")
            await("the copy") { diary().size == 3 && tomorrow().size == 3 }

            tap(hasContentDescription("More"))
            tap("Select foods")
            tap("Banana")
            tap("Porridge oats")
            tap("Delete")
            await("the deletion") { diary().size == 1 }
            see("Removed 2 foods")
            tap("Undo")
            await("the undo") { diary().size == 3 }
        }
    }

    @Test
    fun `a pasted recipe becomes a meal and is logged by the serving`() {
        skipSetup()
        launch().use {
            tap("Meals")
            tap("Meal from a recipe")
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextInput("Chilli\nServes 4\n500g lean beef mince\n2 x 400g tins chopped tomatoes\n1 tsp of flurble\nsalt, to taste\nMethod\nCook it all.")
            tap("Read it")
            see("\u201cflurble\u201d wasn't found")
            see(hasText("salt", substring = true))
            tap("Save and log")
            tap(addButton)
            await("diary change") { diary().isNotEmpty() }
            val meal = runBlocking { app.savedMeals.observe().first() }.single()
            assertEquals("Chilli" to 4.0, meal.entity.name to meal.entity.servings)
            assertEquals(listOf(500.0, 800.0), meal.items.map { it.grams })
            assertEquals(meal.items.sumOf { it.nutrients.kcal } / 4, diary().single().nutrients.kcal, 0.5)
        }
    }

    @Test
    fun `turning the phone while something is being saved still opens the next page`() {
        skipSetup()
        launch().use { phone ->
            tap("Meals")
            tap("New meal")
            phone.recreate()
            see("Saved meal")
            tap(hasContentDescription("Back"))

            tap("New food")
            type("Flapjack", "Name")
            for ((label, per100) in listOf("Energy" to "460", "Fat" to "22", "Carbs" to "59", "Protein" to "6")) type(per100, label)
            tap("Save food")
            phone.recreate()
            awaitNo("Save food")
            see("Flapjack")
            tap(hasContentDescription("New meal or food"))
            tap("New meal")
            see("Saved meal")
        }
    }

    @Test
    fun `a food of your own is changed and deleted from the meals page`() {
        skipSetup()
        val ownFoods = { runBlocking { app.foods.observeOwn().first() } }
        runBlocking { app.foods.save(FoodDraft(name = "Flapjack", kcal = "460", fat = "22", carbs = "59", protein = "6").toFood()!!) }
        val before = ownFoods().single()
        launch().use { phone ->
            tap("Meals")
            tap("Flapjack")
            see(hasContentDescription("Delete this food"))
            type("Oat bar", "Name")
            phone.recreate()
            see(hasText("Oat bar") and hasSetTextAction())
            tap("Save food")
            awaitNo("Save food")
            assertEquals(before.copy(name = "Oat bar"), ownFoods().single())

            tap("Oat bar")
            tap(hasContentDescription("Delete this food"))
            awaitNo("Save food")
            assertEquals(emptyList(), ownFoods())
        }
    }

    @Test
    fun `correcting a food changes past days only when asked, and an undo puts them back`() {
        skipSetup()
        val kcalLogged = { runBlocking { app.diary.observeDay(LocalDate.now()).first().map { it.nutrients.kcal } } }
        runBlocking {
            val food = FoodDraft(name = "Flapjack", kcal = "400", fat = "22", carbs = "59", protein = "6").toFood()!!
            app.foods.save(food)
            app.diary.add(Portion(food, food.defaultState, Measure(Measure.GRAMS, "g", 1.0, MeasurePrecision.Exact), 100.0).toEntry(LocalDate.now(), app.diary.meals().first().id))
        }
        launch().use { phone ->
            tap("Meals")
            tap("Flapjack")
            see(hasContentDescription("Delete this food"))
            awaitNo("Correct past days too")
            type("450", "Energy")
            tap("Save food")
            awaitNo("Save food")
            assertEquals(listOf(400.0), kcalLogged())

            tap("Flapjack")
            see(hasContentDescription("Delete this food"))
            type("460", "Energy")
            scrollTo("Correct past days too")
            tap("Correct past days too")
            phone.recreate()
            see(hasText("Correct past days too") and isOn())
            tap("Save food")
            see("Corrected 1 food in your diary")
            assertEquals(listOf(460.0), kcalLogged())
            tap("Undo")
            await("the old figures") { kcalLogged() == listOf(400.0) }
        }
    }

    @Test
    fun `a pack that says something else than most is questioned until it's corrected`() {
        skipSetup()
        val mars = "5000159563574"
        runBlocking {
            val food = app.foods.byBarcode(mars)!!
            app.diary.add(Portion(food, food.defaultState, Measure(Measure.GRAMS, "g", 1.0, MeasurePrecision.Exact), 45.0).toEntry(LocalDate.now(), app.diary.meals().first().id))
        }
        launch().use {
            tap("Mars")
            see("Check your pack")
            tap("Correct this food")
            type("442", "Energy")
            tap("Save food")
            await("the corrected food") { runBlocking { app.foods.byBarcode(mars) }?.defaultState?.per100?.kcal == 442.0 }
            awaitNo("Check your pack")
        }
    }

    @Test
    fun `products scanned in a row are logged together, each once`() {
        skipSetup()
        launch().use {
            see("Add food")
            val scan = ScanViewModel(app, ScanMode.Barcode, FoodDraft(), Target.today())
            val read = { code: String -> repeat(6) { scan.onBarcode(code) } }
            scan.gather(true)
            read("5010029000016")
            await("the first product") { scan.basket.meal.items.size == 1 }
            read("5010029000016")
            assertEquals(false, scan.state.value.isRepeat, "nothing new to say while it stays in view")
            read("5010029221701")
            await("the second product") { scan.basket.meal.items.size == 2 }
            read("5010029000016")
            await("the message") { scan.state.value.isRepeat }
            assertEquals(2, scan.basket.meal.items.size)
            assertEquals(null, scan.result.value)
            scan.review(true)
            read("5010029208610")
            assertEquals(ScanState.Outcome.Looking, scan.state.value.outcome, "the camera is ignored while looking over the list")
            repeat(2) { scan.logBasket {} }
            await("diary change") { diary().isNotEmpty() }
            assertEquals(listOf("Weetabix", "Weetabix Protein"), diary().map { it.name })
        }
    }

    @Test
    fun `a shared shop link opens its page`() {
        skipSetup()
        launch {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Heinz Baked Beans 415g https://www.ocado.com/products/heinz-baked-beans-415g-1234")
        }.use { see("From Ocado") }
    }

    @Test
    fun `shared words are searched for`() {
        skipSetup()
        launch {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "greek yogurt")
        }.use { see(hasText("yogurt", substring = true, ignoreCase = true) and !hasSetTextAction()) }
    }

    @Test
    fun `a shared recipe is read as one`() {
        skipSetup()
        launch {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Banana bread\nServes 8\n3 bananas\n250g plain flour\nMethod\nBake it.\nhttps://example.com/banana-bread")
        }.use {
            see(hasText("Banana bread") and hasSetTextAction())
            see("Plain flour")
        }
    }

    @Test
    fun `the scan shortcut asks for the camera`() {
        skipSetup()
        launch { action = MainActivity.ACTION_SCAN }.use { see("CalCounter needs the camera to scan") }
    }

    @Test
    fun `only the last thing done can be undone`() {
        skipSetup()
        val undone = mutableListOf<String>()
        launch().use {
            see("Add food")
            listOf("First", "Second", "Third").forEach { app.messages.show(it, "Undo") { undone += it } }
            see("Third")
            tap("Undo")
            awaitNo("Undo")
            await("the undoing") { undone.isNotEmpty() }
            assertEquals(listOf("Third"), undone)
        }
    }

    @Test
    fun `undo works while the next message is taking over`() {
        skipSetup()
        val undone = mutableListOf<String>()
        fun show(text: String) = app.messages.show(text, "Undo") { undone += text }
        launch().use {
            see("Add food")
            show("First")
            see("First")
            compose.mainClock.autoAdvance = false
            show("Second")
            compose.mainClock.advanceTimeUntil { listOf("First", "Second").all { compose.onAllNodes(hasText(it)).fetchSemanticsNodes().isNotEmpty() } }
            val undoFirst = compose.onNode(hasText("Undo") and hasAnySibling(hasText("First")))
            repeat(2) { undoFirst.performClick() }
            compose.mainClock.autoAdvance = true
            await("the undoing") { undone.isNotEmpty() }
            assertEquals(listOf("First"), undone)
        }
    }

    private fun doubleTap(what: SemanticsMatcher) {
        see(what)
        compose.onNode(what).performTouchInput {
            down(center); up()
            advanceEventTime(40)
            down(center); up()
        }
    }

    @Test
    fun `one tap adds a bottle of water, or the last run again`() {
        skipSetup()
        val today = LocalDate.now()
        fun day() = runBlocking { app.body.observeDay(today).first() }
        runBlocking {
            for (daysAgo in 1L..5L) app.body.saveExercise(
                ExerciseEntity(date = today.minusDays(daysAgo).toEpochDay(), kind = if (daysAgo == 3L) Exercise.Hiit else Exercise.Running, minutes = 40, kcal = 300.0 + daysAgo, startedAt = -daysAgo),
            )
        }
        launch().use {
            scrollListTo(hasContentDescription("Log weight"))
            tap("Water")
            doubleTap(hasText("Bottle") and hasClickAction())
            see("Added 500 ml of water")
            assertEquals(500, day().waterMl)

            tap("Water")
            tap("Change total or goal")
            type("1200", "Drunk so far")
            tap("Save water")
            await("the total") { day().waterMl == 1200 }

            tap(hasContentDescription("Add exercise"))
            see("HIIT")
            doubleTap(hasText("Running") and hasClickAction())
            see("Added running, 40 min")
            assertEquals(listOf(Exercise.Running to 301.0), day().exercise.map { it.kind to it.kcal })
            tap("Undo")
            await("the undoing") { day().exercise.isEmpty() }

            tap(hasContentDescription("Add exercise"))
            tap("Something else")
            tap("More")
            see("Tennis")
            compose.onNode(hasText("Tennis")).performScrollTo().performClick()
            await("the list to fold away") { compose.onAllNodes(hasText("Golf")).fetchSemanticsNodes().isEmpty() }
            compose.onNode(hasText("Tennis") and hasClickAction()).assertIsSelected()
            tap(hasText("Add exercise") and hasClickAction())
            see("Added tennis, 30 min")
        }
    }

    @Test
    fun `water, weight and exercise are kept in the diary`() {
        skipSetup()
        launch().use {
            val glass = hasContentDescription("Add 250 ml of water")
            scrollListTo(hasContentDescription("Log weight"))
            repeat(2) { tap(glass) }
            see("500 ml")
            tap("Undo")
            see("250 ml")

            tap(hasContentDescription("Log weight"))
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextReplacement("80")
            tap("Save weight")
            see("80.0 kg")

            tap(hasContentDescription("Add exercise"))
            tap("Running")
            type("40", "How long")
            doubleTap(hasText("Add exercise") and hasClickAction())
            await("the run") { runBlocking { app.body.observeDay(LocalDate.now()).first() }.exercise.isNotEmpty() }
            val day = runBlocking { app.body.observeDay(LocalDate.now()).first() }
            assertEquals(Triple(250, 80.0, 1), Triple(day.waterMl, day.latestWeight?.kg, day.exercise.size))
            assertEquals(Exercise.Running.extraKcal(40.0, 80.0), day.exerciseKcal, 1.0)

            tap("Exercise")
            see("40 min")
            tap("Add exercise to my goal")
            await("the setting") { runBlocking { app.settings.current().exerciseCounts } }
            tap("Running")
            tap("Save exercise")
            see(hasText("from exercise", substring = true))

            tap("Trends")
            scrollListTo(hasText("direction shows", substring = true))
            see("80.0 kg")
        }
    }

    @Test
    fun `what fits is offered and logged`() {
        skipSetup()
        launch().use {
            tap("Add food")
            tap("What fits")
            see(hasText("Up to", substring = true))
            see("Ideas")
            compose.onAllNodes(hasContentDescription("Add ", substring = true)).onFirst().performClick()
            await("diary change") { diary().size == 1 }
            assertTrue(diary().single().nutrients.kcal > 0)
        }
    }

    @Test
    fun `a day of the week gets its own goal`() {
        skipSetup()
        launch().use {
            tap("Settings")
            tap("Daily goals")
            tap("A different goal on some days")
            compose.onNode(hasContentDescription(LocalDate.now().dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK))).performScrollTo().performClick()
            see("Calories on this day")
            compose.onNode(hasText("Calories on this day") and hasSetTextAction()).performScrollTo().performTextReplacement("3000")
            tap("Save goals")
            await("the setting") { runBlocking { app.settings.current().goalsOn(LocalDate.now()).kcal } == 3000 }
            val other = runBlocking { app.settings.current() }
            assertEquals(2000, other.goalsOn(LocalDate.now().plusDays(1)).kcal)
            assertEquals(other.goalProtein, other.goalsOn(LocalDate.now()).protein)
            see(hasText("3,000 kcal on", substring = true))
            tap("Diary")
            see("3,000")
        }
    }

    @Test
    fun `the diary offers a better goal, and an undo takes it back`() {
        skipSetup()
        val before = runBlocking {
            app.settings.update { it.copy(goalKcal = 2040, sex = Sex.Male, birthYear = LocalDate.now().year - 36, heightCm = 180.0, activity = HowActive.Light, pace = Pace.Lose) }
            app.body.logWeight(LocalDate.now(), 80.0)
            app.settings.current()
        }
        launch().use {
            see("How active are you?")
            tap("Mostly sitting: 1,550 kcal")
            await("the new goal") { runBlocking { app.settings.current() }.run { goalKcal == 1550 && activity == HowActive.Sedentary } }
            await("the card to go") { compose.onAllNodes(hasText("How active are you?")).fetchSemanticsNodes().isEmpty() }
            tap("Undo")
            await("the old goal") { runBlocking { app.settings.current() }.withGoalOf(before) == runBlocking { app.settings.current() } }
            see("Keep 2,040 kcal")
            tap("How it's worked out")
            see("Choose the one that fits a normal week. Between two, take the lower one.")
        }
    }

    @Test
    fun `the first run works out a goal and keeps the weight`() {
        runBlocking { app.settings.update { it.copy(setupDone = false, checkUpdates = false) } }
        launch().use {
            tap("st, ft")
            type("40", "Age")
            type("5", "Height")
            type("12", "Weight")
            compose.onAllNodes(hasText("and") and hasSetTextAction()).run {
                get(0).performTextInput("10")
                get(1).performTextInput("8")
            }
            see("Choose the one that fits a normal week. Between two, take the lower one.")
            tap("Male")
            tap("Mostly sitting")
            tap("Lose weight")
            see("That's 550 kcal a day less than you burn.")
            tap("Start tracking")
            see("Add food")
            val (settings, weight) = runBlocking { app.settings.current() to app.body.latestWeight() }
            assertEquals(WeightUnit.Stones to true, settings.weightUnit to settings.setupDone)
            assertEquals(177.8, settings.heightCm ?: 0.0, 0.01)
            assertEquals(79.83, weight?.kg ?: 0.0, 0.01)
            assertEquals(1510, settings.goalKcal)
        }
    }

    @Test
    fun `a backup brings everything to a new phone, and another file says what's wrong`() {
        skipSetup()
        logged("cofid:banana")
        val (backup, before) = runBlocking {
            app.settings.update { it.copy(goalKcal = 1850) }
            app.backup.export() to diary()
        }
        runBlocking {
            app.settings.update { it.copy(setupDone = false, goalKcal = 2000) }
            app.diary.delete(before.single())
        }
        val file = "content://com.example/backup".toUri()
        launch().use { screen ->
            for (content in listOf("holiday photo", backup)) {
                shadowOf(app.context.contentResolver).registerInputStream(file, content.byteInputStream())
                tap("I have a backup")
                screen.choose(file)
                see(if (content == backup) "Add food" else "That isn't a CalCounter backup")
            }
            see(hasText("Everything is back", substring = true))
            assertEquals(1850 to before, runBlocking { app.settings.current().goalKcal } to diary())
        }
    }

    private fun ActivityScenario<MainActivity>.choose(file: Uri) {
        var asked: Intent? = null
        await("the file picker") {
            onActivity { asked = shadowOf(it).nextStartedActivityForResult?.intent }
            asked != null
        }
        onActivity { shadowOf(it).receiveResult(asked, Activity.RESULT_OK, Intent().setData(file)) }
    }

    @Test
    fun `at the start it says one thing at most, the most important first`() {
        skipSetup()
        val longAgo = System.currentTimeMillis() - 30 * 86_400_000L
        runBlocking { app.settings.update { it.copy(openedVersion = null, backupFile = "content://com.example/backup", lastBackup = longAgo, backupFailed = true) } }
        launch().use {
            see("CalCounter is now version ${BuildConfig.VERSION_NAME}")
            assertEquals(BuildConfig.VERSION_NAME, runBlocking { app.settings.current().openedVersion })
        }
        launch().use {
            see(hasText("Your last backup is from", substring = true))
            tap("Try now")
            see(hasText("That didn't work", substring = true))
        }
    }
}
