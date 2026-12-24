package app.calcounter

import android.graphics.Bitmap
import android.net.Uri
import app.calcounter.data.photo.PhotoEstimator
import app.calcounter.data.photo.PhotoFoods
import app.calcounter.domain.SeenFood
import app.calcounter.domain.TextBox
import app.calcounter.ui.Target
import app.calcounter.ui.meals.RecipePhotoViewModel
import app.calcounter.ui.meals.RecipeViewModel
import app.calcounter.ui.photo.PhotoViewModel
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the camera reads is made up here. How pages are laid out is tested with [app.calcounter.domain.PrintedRecipe]. */
class RecipePhotoTest : AppTest() {
    private val photo: Bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
    private val page = lines("Nan's flapjacks", "Makes 12", "250g oats", "125g butter", "125g brown sugar", "3 tbsp golden syrup")

    private fun lines(vararg lines: String) = lines.mapIndexed { index, text -> TextBox(text, 0f, index * 60f, text.length * 20f, index * 60f + 40) }

    private fun screen(photo: Bitmap?, print: List<TextBox>) = RecipePhotoViewModel(app, Uri.EMPTY, { _, _ -> photo }) { print }

    @Test
    fun `a page becomes a meal with its calories a serving`() {
        val screen = screen(photo, page)
        waitUntil("the recipe") { screen.state.value.recipe != null }
        val recipe = RecipeViewModel(app, screen.state.value.recipe!!)
        waitUntil("its ingredients") { recipe.state.areIngredientsRead }
        assertEquals("Nan's flapjacks" to "12", recipe.state.name to recipe.state.servings)
        assertEquals(4, recipe.draft.meal.known.size)
        val kcalEach = recipe.draft.meal.kcal / 12
        assertTrue(kcalEach in 200.0..230.0, "$kcalEach kcal in one flapjack")
    }

    @Test
    fun `another page, and a picture that can't be opened, say that there's no list`() {
        for (screen in listOf(screen(photo, lines("Opening hours", "Monday 9 to 5", "Sunday 10 to 4")), screen(null, page))) {
            waitUntil("the end of reading") { screen.state.value.hasNoRecipe }
            assertNull(screen.state.value.recipe)
        }
    }

    @Test
    fun `a shared photo of a recipe offers to open it, and only then looks for food`() {
        var timesAsked = 0
        val finder = PhotoFoods(app.mealReader, app.foods) {
            PhotoEstimator { _, _, _ ->
                timesAsked++
                listOf(SeenFood("flapjack", grams = 60.0))
            }
        }
        val screen = PhotoViewModel(app, Uri.EMPTY, { _, _ -> photo }, "", Target(LocalDate.now().toEpochDay(), 1), finder) { page }
        waitUntil("the recipe") { screen.state.value.recipe != null }
        assertEquals("Nan's flapjacks", screen.state.value.recipe?.name)
        assertEquals(0, timesAsked)
        assertNull(screen.state.value.step)
        screen.look()
        waitUntil("the food") { screen.draft.meal.items.singleOrNull()?.said?.name == "flapjack" }
        assertNull(screen.state.value.recipe)
        assertEquals(1, timesAsked)
    }
}
