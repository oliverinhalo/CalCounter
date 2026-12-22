package app.calcounter

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.KeyCharacterMap
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.core.net.toUri
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.calcounter.data.settings.ViewStyle
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.BodyProfile
import app.calcounter.domain.Exercise
import app.calcounter.domain.GoalCalculator
import app.calcounter.domain.SaidFood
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
    private fun launch(intent: Intent.() -> Unit = {}): ActivityScenario<MainActivity> =
        ActivityScenario.launch(Intent(ApplicationProvider.getApplicationContext<Context>(), MainActivity::class.java).apply(intent))

    private fun find(food: String, name: String) {
        tap("Add food")
        see(hasSetTextAction())
        compose.onNode(hasSetTextAction()).performTextInput(food)
        tap(name)
        see(hasText("Add,", substring = true))
    }

    private fun addButton() = hasText("Add,", substring = true)

    @Test
    fun `first run, then logging a cooked food`() {
        runBlocking { app.settings.update { it.copy(setupDone = false, checkUpdates = false) } }
        launch().use {
            tap("I'll type it in")
            tap("Start tracking")
            find("chicken breast", "Chicken breast, skinless")
            tap("Grilled")
            compose.onNode(hasSetTextAction()).performTextReplacement("150")
            tap("Use 150 g")
            tap(addButton())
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
            val button = compose.onNode(addButton())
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
            tap(addButton())
            await("diary change") { diary().size == 1 }
            tap(hasContentDescription("Back"))
            tap("Banana")
            tap(hasContentDescription("Edit this food"))
            see(hasText("Name"))
            compose.onNode(hasText("Name") and hasSetTextAction()).performTextReplacement("Red banana")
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
            tap(addButton())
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
            tap("Use 180 g")
            scrollTo("Stainless steel pan")
            tap("Stainless steel pan")
            scrollTo("15 g")
            tap("15 g")
            tap(addButton())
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
            see("What did you cook it in?")
            tap(hasText("Save,", substring = true))
            await("diary") { compose.onAllNodes(hasText("Add food")).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(chicken.cooking, diary().first().cooking)
            assertEquals(chicken.nutrients.kcal, diary().first().nutrients.kcal, 1e-6)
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
    fun `opening a result keeps the amount and state that were typed`() {
        skipSetup()
        launch().use {
            find("165g grilled chicken breast", "Chicken breast, skinless")
            see(hasSetTextAction() and hasText("165"))
            tap(addButton())
            await("diary change") { diary().isNotEmpty() }
            assertEquals("Grilled" to 165.0, diary().single().let { it.stateLabel to it.grams })
        }
    }

    @Test
    fun `calories can be logged without a food and changed later`() {
        skipSetup()
        launch().use {
            tap("Add food")
            tap("Quick calories")
            see(hasText("Energy") and hasSetTextAction())
            compose.onNode(hasText("Energy") and hasSetTextAction()).performTextInput("640")
            tap("Add calories")
            await("diary change") { diary().isNotEmpty() }
            assertEquals(640.0, diary().single().nutrients.kcal)
            tap(hasContentDescription("Back"))
            tap("Quick calories")
            see(hasText("Energy") and hasSetTextAction())
            compose.onNode(hasText("Energy") and hasSetTextAction()).performTextReplacement("700")
            tap("Save calories")
            await("diary change") { diary().single().nutrients.kcal == 700.0 }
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
            tap(addButton())
            await("diary change") { diary().size == 1 }
            tap(hasContentDescription("Back"))
            see("Banana")
            tap(hasContentDescription("More"))
            tap("Show pictures")
            await("the setting") { runBlocking { app.settings.current().view } == ViewStyle.Full }
        }
    }

    private fun logged(vararg keys: String, day: LocalDate = LocalDate.now()) = runBlocking {
        val meal = app.diary.meals().first()
        app.diary.addAll(keys.mapNotNull { app.foods.get(it) }.map { app.mealReader.portion(it, SaidFood(it.name), null).toEntry(day, meal.id) })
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
            tap(addButton())
            await("diary change") { diary().isNotEmpty() }
            val meal = runBlocking { app.savedMeals.observe().first() }.single()
            assertEquals("Chilli" to 4.0, meal.entity.name to meal.entity.servings)
            assertEquals(listOf(500.0, 800.0), meal.items.map { it.grams })
            assertEquals(meal.items.sumOf { it.nutrients.kcal } / 4, diary().single().nutrients.kcal, 0.5)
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

    private fun scrollTo(text: String) {
        see(hasText(text))
        compose.onAllNodes(hasText(text)).onFirst().performScrollTo()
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

    private fun scrollListTo(matcher: SemanticsMatcher) {
        see(hasScrollToNodeAction())
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(matcher)
    }

    @Test
    fun `water, weight and exercise are kept in the diary`() {
        skipSetup()
        launch().use {
            val glass = hasContentDescription("Add 250 ml of water")
            scrollListTo(hasContentDescription("Log weight"))
            repeat(2) { tap(glass) }
            see("500 of 2,000 ml")
            tap("Undo")
            see("250 of 2,000 ml")

            tap(hasContentDescription("Log weight"))
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextReplacement("80")
            tap("Save weight")
            see("80.0 kg")

            tap(hasContentDescription("Add exercise"))
            tap("Running")
            compose.onNode(hasText("How long") and hasSetTextAction()).performTextReplacement("40")
            compose.onNode(hasText("Add exercise") and hasClickAction()).performTouchInput {
                down(center); up()
                advanceEventTime(40)
                down(center); up()
            }
            see("40 min")
            val day = runBlocking { app.body.observeDay(LocalDate.now()).first() }
            assertEquals(Triple(250, 80.0, 1), Triple(day.waterMl, day.latestWeight?.kg, day.exercise.size))
            assertEquals(Exercise.Running.extraKcal(40.0, 80.0), day.exerciseKcal, 1.0)

            tap("Running")
            tap("Add exercise to my goal")
            await("the setting") { runBlocking { app.settings.current().exerciseCounts } }
            tap("Save exercise")
            see(hasText("from exercise", substring = true))

            tap("Trends")
            scrollListTo(hasText("Your trend", substring = true))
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
            see("A different goal on some days")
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
    fun `the first run works out a goal and keeps the weight`() {
        runBlocking { app.settings.update { it.copy(setupDone = false, checkUpdates = false) } }
        launch().use {
            tap("st, ft")
            fun type(label: String, text: String, last: Boolean = false) = compose.onAllNodes(hasText(label) and hasSetTextAction()).run { if (last) onLast() else onFirst() }.performTextInput(text)
            type("Age", "40")
            type("Height", "5")
            type("and", "10")
            type("Weight", "12")
            type("and", "8", last = true)
            tap("Start tracking")
            see("Add food")
            val (settings, weight) = runBlocking { app.settings.current() to app.body.latestWeight() }
            assertEquals(WeightUnit.Stones to true, settings.weightUnit to settings.setupDone)
            assertEquals(177.8, settings.heightCm ?: 0.0, 0.01)
            assertEquals(79.83, weight?.kg ?: 0.0, 0.01)
            val profile = BodyProfile(Sex.Female, 40, 177.8, 79.83, settings.activity, settings.pace)
            assertEquals(GoalCalculator.suggest(profile).kcal, settings.goalKcal)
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
