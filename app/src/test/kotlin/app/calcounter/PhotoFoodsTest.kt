package app.calcounter

import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import app.calcounter.data.ReadItem
import app.calcounter.data.photo.EstimateException
import app.calcounter.data.photo.PhotoEstimator
import app.calcounter.data.photo.PhotoFindings
import app.calcounter.data.photo.PhotoFoods
import app.calcounter.domain.Nutrients
import app.calcounter.domain.PhotoQuestion
import app.calcounter.domain.Provenance
import app.calcounter.domain.SeenFood
import app.calcounter.domain.TextBox
import app.calcounter.ui.Target
import app.calcounter.ui.amountText
import app.calcounter.ui.photo.PhotoViewModel
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf

/** From a photo to foods with a brand and a size. What the camera and the model see is made up here. */
class PhotoFoodsTest : AppTest() {
    private val photo: Bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
    private val questions = mutableListOf<PhotoQuestion>()

    private val threePacks = pack(0, "Walkers", "Cheese & Onion", "25g e") + pack(600, "Cadbury", "Dairy Milk", "45g") + pack(1200, "GREGGS")

    private fun pack(x: Int, vararg lines: String) = lines.mapIndexed { index, text -> TextBox(text, x.toFloat(), index * 100f, x + 100f, index * 100f + 50 - 10 * index) }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val end = System.nanoTime() + 8_000_000_000
        while (!condition()) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
            check(System.nanoTime() < end) { "Never came: $what" }
        }
    }

    private fun finder(seen: suspend () -> List<SeenFood>) = PhotoFoods(app.mealReader, app.foods) {
        PhotoEstimator { _, question, _ ->
            questions += question
            seen()
        }
    }

    private fun look(words: String, printed: List<TextBox> = emptyList(), vararg seen: SeenFood): List<PhotoFindings> =
        runBlocking { finder { seen.toList() }.find(photo, { printed }, words, 27).toList() }

    private fun PhotoFindings.short() = items.map {
        val found = assertIs<ReadItem.Found>(it, "${it.said.name} wasn't found")
        with(found) { listOfNotNull(portion.food.brand, portion.food.name, portion.amountText(), portion.state.label, "guessed".takeIf { isAmountGuessed }, "pack".takeIf { isSizeFromPack }).joinToString() }
    }

    @Test
    fun `named foods are there at once and get their brand and size from the packs`() {
        val steps = look("crisps, chocolate, sausage roll", threePacks, SeenFood(number = 3, onPack = "Greggs", grams = 100.0))
        assertEquals(listOf("Potato crisps, Small bag (25 g)", "Milk chocolate, Small bar (45 g)", "Sausage roll, Medium roll (60 g)"), steps.first().short())
        assertEquals(
            listOf("Walkers, Walkers Cheese & Onion Crisps, Serving (25 g), pack", "Cadbury, Dairy milk chocolate bar, 45 g, pack", "Greggs, Greggs Sausage Rolls 4pk, Serving (103 g), guessed"),
            steps.last().short(),
        )
        assertEquals(listOf("crisps", "chocolate", "sausage roll"), questions.single().named)
        assertTrue("Dairy Milk" in questions.single().printed)
    }

    @Test
    fun `a brand that only the model saw is enough`() {
        val found = look("crisps, chocolate", emptyList(), SeenFood(number = 1, onPack = "Pringles Sour Cream & Onion", grams = 40.0), SeenFood(number = 2, onPack = "Galaxy", grams = 42.0)).last()
        assertEquals(listOf("Pringles", "Galaxy"), found.items.map { (it as ReadItem.Found).portion.food.brand })
    }

    @Test
    fun `diet cola is only logged when the can says so`() {
        assertEquals(listOf("Coca-Cola, Coca-Cola, 330 ml, pack"), look("coke", pack(0, "Coca-Cola", "330ml")).last().short())
    }

    @Test
    fun `a brand nearby that doesn't make the named food changes nothing`() {
        assertEquals(listOf("Potato crisps, Small bag (25 g)"), look("crisps", pack(0, "Greggs", "100g")).last().short())
    }

    @Test
    fun `a size that nobody would eat is not believed`() {
        assertEquals(listOf("Potato crisps, Small bag (25 g)"), look("crisps", emptyList(), SeenFood(number = 1, grams = 1200.0)).last().short())
    }

    @Test
    fun `what was said about the amount is kept`() {
        val found = look("50g crisps", threePacks, SeenFood(number = 1, grams = 25.0)).last().items.single() as ReadItem.Found
        assertEquals("Walkers", found.portion.food.brand)
        assertEquals(50.0, found.portion.grams)
    }

    @Test
    fun `a plate is weighed as it is shown, cooked`() {
        val seen = arrayOf(SeenFood(number = 1, isCooked = true, grams = 180.0), SeenFood(number = 2, isCooked = true, grams = 140.0))
        assertEquals(listOf("White rice, basmati, 180 g, Boiled, guessed", "Chicken breast, skinless, Small breast (125 g), Grilled, guessed"), look("rice, grilled chicken breast", emptyList(), *seen).last().short())
    }

    @Test
    fun `without words the model says what there is`() {
        val rice = SeenFood("white rice", isCooked = true, grams = 180.0, per100 = Nutrients(130.0, 2.7, 28.0, 0.3))
        val unusual = SeenFood("fried ants", isCooked = true, grams = 40.0, per100 = Nutrients(310.0, 40.0, 9.0, 12.0))
        val found = look("", emptyList(), rice, unusual).last()
        assertEquals("White rice, basmati, 180 g, Boiled, guessed", found.copy(items = found.items.take(1)).short().single())
        val ants = assertIs<ReadItem.Found>(found.items.last())
        assertEquals(124.0, ants.portion.nutrients.kcal)
        assertEquals(Provenance.Estimated, ants.portion.state.provenance)
        assertTrue(questions.single().named.isEmpty())
    }

    @Test
    fun `when the model fails the named foods stay`() = runBlocking {
        val found = finder { throw EstimateException("Busy.") }.find(photo, { threePacks }, "crisps", 27).toList().last()
        assertEquals("Busy.", found.problem)
        assertEquals(listOf("Walkers, Walkers Cheese & Onion Crisps, Serving (25 g), pack"), found.short())
    }

    @Test
    fun `corrections outlast what the photo shows later, and guesses are logged as estimates`() {
        val answer = CompletableDeferred<List<SeenFood>>()
        val screen = PhotoViewModel(app, Uri.EMPTY, { _, _ -> photo }, "crisps, chocolate, sausage roll", Target(LocalDate.now().toEpochDay(), 1), finder { answer.await() }) { emptyList() }
        waitUntil("the named foods") { screen.draft.meal.items.size == 3 && screen.state.value.step == "Looking at the photo" }
        val (crisps, chocolate) = screen.draft.meal.items
        val twoBags = (crisps as ReadItem.Found).let { it.copy(portion = it.portion.copy(quantity = 2.0)) }
        screen.draft.actions.correct(crisps, twoBags)
        screen.draft.actions.remove(chocolate)
        answer.complete(listOf(SeenFood(number = 1, grams = 25.0), SeenFood(number = 2, grams = 45.0), SeenFood(number = 3, grams = 100.0)))
        waitUntil("the end of looking") { screen.state.value.step == null }
        assertEquals(listOf("Potato crisps, 2 × small bag (50 g)", "Sausage roll, Large roll (105 g), guessed"), PhotoFindings(screen.draft.meal.items).short())

        repeat(2) { screen.log {} }
        waitUntil("both in the diary") { diary().size == 2 }
        assertEquals(listOf(Provenance.Measured, Provenance.Estimated), diary().map { it.provenance })
    }

    @Test
    fun `what the model found can be corrected by editing its names`() {
        val screen = PhotoViewModel(app, Uri.EMPTY, { _, _ -> photo }, "", Target(LocalDate.now().toEpochDay(), 1), finder { listOf(SeenFood("rice", grams = 150.0), SeenFood("salmon", grams = 120.0)) }) { emptyList() }
        waitUntil("the names") { screen.words == "rice, salmon" }
        assertEquals("rice, salmon", screen.state.value.lookedFor)
        screen.look("crisps")
        waitUntil("the corrected food") { screen.draft.meal.items.singleOrNull()?.said?.name == "crisps" }
    }
}
