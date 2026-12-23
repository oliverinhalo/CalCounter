package app.calcounter

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import app.calcounter.data.QuickCalories
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.NutrientColumns
import app.calcounter.data.settings.ViewStyle
import app.calcounter.domain.Nutrients
import app.calcounter.domain.Provenance
import app.calcounter.domain.StateKind
import app.calcounter.ui.food.FoodDraft
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlinx.coroutines.runBlocking

/** Taps, types, scrolls, goes back and turns the phone at random, because people do things in an order that no test was written for. */
class AnyTapTest : AppTest() {
    private val typed = listOf("", "0", "1", "2.5", "-3", "1/0", "99999999999", ".", "w", "water", "2 eggs on toast", "250g sirloin steak", "é🍎", "https://www.ocado.com/products/x-123", "  ", "30/0+5", "a".repeat(300))

    private fun wander(seed: Int, view: ViewStyle) {
        val random = Random(seed)
        val done = mutableListOf<String>()
        skipSetup()
        runBlocking {
            app.settings.update { it.copy(view = view) }
            fillOddly(random)
        }
        var scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            repeat(STEPS) {
                if (scenario.state == Lifecycle.State.DESTROYED) scenario = ActivityScenario.launch(MainActivity::class.java)
                compose.waitForIdle()
                done += when (random.nextInt(100)) {
                    in 0..64 -> onAny(tappable, random) { index -> compose.onAllNodes(tappable)[index].performSemanticsAction(SemanticsActions.OnClick) }
                    in 65..82 -> typed.random(random).let { text -> "“$text” into " + onAny(hasSetTextAction() and isEnabled(), random) { compose.onAllNodes(hasSetTextAction() and isEnabled())[it].performTextReplacement(text) } }
                    in 83..90 -> "scroll " + onAny(hasScrollAction(), random) { index ->
                        compose.onAllNodes(hasScrollAction())[index].performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, random.nextInt(-2_000, 4_000).toFloat()) }
                    }
                    in 91..97 -> "back".also { scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() } }
                    else -> "turn the phone".also { scenario.recreate() }
                }
            }
            compose.waitForIdle()
        } catch (e: Throwable) {
            throw AssertionError("Seed $seed, after:\n" + done.takeLast(25).joinToString("\n"), e)
        } finally {
            scenario.close()
        }
        println("Seed $seed: ${done.distinct().size} different steps")
    }

    /** What months of real use leave behind: foods that no longer exist, no calories, hardly any weight, names without end. */
    private suspend fun fillOddly(random: Random) {
        val today = LocalDate.now()
        val meals = app.diary.meals()
        val names = listOf("Water", "", "Chicken breast, skinless", "Crème brûlée 🍮", "Everything ".repeat(30), "100%")
        val entries = List(60) {
            val grams = listOf(0.1, 1.0, 33.0, 250.0, 12_000.0).random(random)
            val kcal = listOf(0.0, 0.04, 1.65, 9.0).random(random) * grams
            DiaryEntryEntity(
                date = today.minusDays(random.nextLong(12)).toEpochDay(), mealId = meals.random(random).id, foodKey = listOf("own:gone", "cofid:gone", "meal:99", "").random(random),
                name = names.random(random), brand = names.random(random).takeIf { random.nextBoolean() }, stateLabel = "Raw".takeIf { random.nextBoolean() }, stateKind = StateKind.entries.random(random),
                provenance = Provenance.entries.random(random), isLiquid = random.nextBoolean(), grams = grams, quantity = listOf(1.0, grams, 0.5).random(random),
                measureId = listOf("g", "serving", "piece:gone").random(random), measureLabel = "g", nutrients = NutrientColumns(kcal, kcal / 10, 0.0, kcal / 30),
                loggedAt = System.currentTimeMillis() - random.nextLong(1_000_000_000),
            )
        }
        app.diary.addAll(entries + listOf(0.0, 640.0).map { QuickCalories.entry("", Nutrients(it, 0.0, 0.0, 0.0), today, meals.random(random).id) })
        app.savedMeals.saveFromDiary("", entries.take(3))
        app.savedMeals.saveFromDiary("Nothing in it", emptyList())
        app.foods.setFavourite("own:gone", true)
        for (name in names.filter { it.isNotBlank() }) app.foods.save(FoodDraft(name = name, kcal = "0", fat = "0", carbs = "0", protein = "0").toFood()!!)
        repeat(4) { app.body.logWeight(today.minusDays(it * 9L), listOf(20.0, 82.5, 300.0).random(random)) }
        app.body.setWater(today, 12_000)
    }

    private val tappable = SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick) and isEnabled()

    /** What was there may be gone by the time it's touched, which is no fault of the app. */
    private fun onAny(matcher: SemanticsMatcher, random: Random, act: (index: Int) -> Unit): String {
        val nodes = compose.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false)
        if (nodes.isEmpty()) return "nothing"
        val index = nodes.indices.random(random)
        try {
            act(index)
        } catch (_: AssertionError) {
            return "${nodes[index].words} (gone)"
        }
        return nodes[index].words
    }

    private val SemanticsNode.words: String
        get() = (listOf(this) + children).firstNotNullOfOrNull { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() ?: node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
        } ?: "something without words"

    @Test
    fun `anything can be done in any order`() = wander(seed = SEED, ViewStyle.Full)

    @Test
    fun `anything can be done in any order in the minimal view`() = wander(seed = SEED + 1, ViewStyle.Minimal)

    private companion object {
        val SEED = System.getenv("SEED")?.toInt() ?: 1
        val STEPS = System.getenv("STEPS")?.toInt() ?: 250
    }
}
