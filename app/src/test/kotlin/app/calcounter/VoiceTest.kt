package app.calcounter

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.speech.RecognizerIntent
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.CookingMethod
import app.calcounter.ui.Target
import app.calcounter.ui.add.AddViewModel
import app.calcounter.voice.DiaryFunctionService
import app.calcounter.voice.VoiceActivity
import app.calcounter.voice.inWords
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** Adds food by speaking, from the words that were heard to the diary. */
class VoiceTest : AppTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.now()

    private fun understand(vararg said: String) = runBlocking { app.voiceLog.understand(said.toList()) }

    @Test
    fun `an apple is an apple`() {
        val heard = assertNotNull(understand("cal add red apple"))
        assertTrue(heard.isSure)
        val entry = heard.items.single().toEntry(today, 1, 0)!!
        assertEquals("Apple", entry.name)
        assertEquals(1.0, entry.quantity)
    }

    @Test
    fun `a steak in a pan with a large plate of chips comes with its oil`() {
        val heard = assertNotNull(understand("cal add 250 gram sirloin steak in frying pan with a large plate of chips"))
        assertTrue(heard.isSure)
        val (steak, chips) = heard.items.map { it.toEntry(today, 1, 0)!! }
        assertEquals("Sirloin steak, lean", steak.name)
        assertEquals("Raw", steak.stateLabel)
        assertEquals(250.0, steak.grams)
        val cooking = steak.cooking!!.toPlan().cooking
        assertEquals(CookingMethod.StainlessSteel, cooking.method)
        assertTrue(cooking.find(AdditionRole.Fat)!!.grams in 5.0..12.0)
        assertEquals("Oven chips", chips.name)
        assertEquals(225.0, chips.grams)
    }

    @Test
    fun `the meal and the day are taken from the sentence, or stay as they were`() = runBlocking {
        val meals = app.diary.meals().associateBy { it.name }
        fun place(said: String, unsaid: Target = Target.today()) = runBlocking { app.voiceLog.place(said, unsaid)!! }
        with(place("add two eggs to yesterday's breakfast")) { assertEquals(Triple("two eggs", meals["Breakfast"], today.minusDays(1)), Triple(foods, meal, day)) }
        assertEquals(meals["Dinner"], place("fish and chips for tea").meal)
        val dinner = Target(today.minusDays(3).toEpochDay(), meals.getValue("Dinner").id)
        with(place("a banana", dinner)) { assertEquals(meals["Dinner"] to dinner.day, meal to day) }
        with(place("a banana for lunch", dinner)) { assertEquals(meals["Lunch"] to dinner.day, meal to day) }
    }

    @Test
    fun `a mishearing makes way for the food that sounds like it`() {
        assertEquals("a red apple", understand("a rad appal", "a red apple")?.said)
        assertNull(understand("what is the weather like in flurbleton"))
        assertNull(understand("cal add"))
        assertNull(understand())
    }

    @Test
    fun `one product among many isn't taken without asking`() {
        assertFalse(assertNotNull(understand("chicken wrap")).isSure)
        assertFalse(assertNotNull(understand("an apple and a flurble")).isSure)
    }

    @Test
    fun `the reply says what was added and what is left`() = runBlocking {
        app.settings.update { it.copy(goalKcal = 2000, otherDays = emptySet()) }
        val heard = understand("two eggs and toast for breakfast")!!
        val logged = app.voiceLog.log(heard.items, heard.meal, heard.day)
        val kcal = logged.kcal.roundToInt()
        assertEquals("Added egg and white bread to breakfast, $kcal calories. ${"%,d".format((2000 - logged.kcal).roundToInt())} left for today.", logged.inWords(EnergyUnit.Kcal))
        assertEquals(2, app.voiceLog.undoLast()?.ids?.size)
        assertTrue(diary().isEmpty())
        assertNull(app.voiceLog.undoLast())
    }

    @Test
    fun `an assistant logs food, asks when unsure and takes it back`() = runBlocking {
        val service = Robolectric.buildService(DiaryFunctionService::class.java).create().get()
        assertTrue(service.logFood("cal add red apple", false).isLogged)
        assertEquals("Apple", diary().single().name)
        assertEquals("Took Apple out of the diary again.", service.undoLastFood())
        assertTrue(diary().isEmpty())

        val asked = service.logFood("chicken wrap for lunch", false)
        assertFalse(asked.isLogged)
        assertTrue(asked.message.endsWith("Is that right?"), asked.message)
        assertTrue(diary().isEmpty())
        assertTrue(service.logFood("chicken wrap for lunch", true).isLogged)
        assertEquals(1, service.getToday().foods.size)

        // Agreeing to what wasn't found would leave it out without a word.
        assertFalse(service.logFood("an apple and a flurble", true).isLogged)
        assertEquals(1, diary().size)
    }

    private fun open(words: String? = null): ActivityScenario<VoiceActivity> {
        skipSetup()
        runBlocking { app.settings.update { it.copy(voiceReply = false) } }
        val speech = ComponentName("com.example.speech", "Speech")
        shadowOf(context.packageManager).run {
            addActivityIfNotPresent(speech)
            addIntentFilterForActivity(speech, IntentFilter(RecognizerIntent.ACTION_RECOGNIZE_SPEECH))
        }
        return ActivityScenario.launch(Intent(context, VoiceActivity::class.java).putExtra(Intent.EXTRA_TEXT, words))
    }

    /** Has the phone's speech input, which is waited for, come back with [heard]. */
    private fun ActivityScenario<VoiceActivity>.say(vararg heard: String) {
        var asked: Intent? = null
        await("speech input") {
            onActivity { asked = shadowOf(it).nextStartedActivityForResult?.intent }
            asked != null
        }
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, asked!!.action)
        val result = Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, ArrayList(heard.toList()))
        onActivity { shadowOf(it).receiveResult(asked, if (heard.isEmpty()) Activity.RESULT_CANCELED else Activity.RESULT_OK, result) }
    }

    @Test
    fun `it listens at once, logs what is clear and takes it back`() {
        open().use {
            it.say("250 gram sirloin steak in frying pan with a large plate of chips for dinner")
            see("Added to dinner")
            assertEquals(listOf("Sirloin steak, lean", "Oven chips"), diary().map { entry -> entry.name })
            tap("Undo")
            await("empty diary") { diary().isEmpty() }
            assertTrue(it.closed())
        }
    }

    @Test
    fun `something that was added can be changed and added again`() {
        open().use {
            it.say("an apple for lunch")
            see("Added to lunch")
            tap("Change")
            see("Change it, then add it")
            await("empty diary") { diary().isEmpty() }
            tap(hasText("Lunch") )
            tap("Dinner")
            tap(hasText("Add 1 food", substring = true))
            see("Added to dinner")
            assertEquals(runBlocking { app.diary.meals() }.first { meal -> meal.name == "Dinner" }.id, diary().single().mealId)
        }
    }

    @Test
    fun `what isn't clear is shown before it's added`() {
        open().use {
            it.say("an apple and a flurble")
            see("Is this right?")
            see("“flurble” wasn't found")
            assertTrue(diary().isEmpty())
            tap(hasContentDescription("Leave out flurble"))
            tap(hasText("Add 1 food", substring = true))
            see(hasText("Added to", substring = true))
            assertEquals("Apple", diary().single().name)
        }
    }

    @Test
    fun `words from another app are never logged by themselves`() {
        open("an apple").use {
            see("Is this right?")
            assertTrue(diary().isEmpty())
        }
    }

    @Test
    fun `saying nothing closes it, and no food offers to type`() {
        open().use {
            it.say()
            await("closing") { it.closed() }
        }
        open().use {
            it.say("what is the weather like in flurbleton")
            see("No food in that")
            tap("Type it")
            val next = shadowOf(ApplicationProvider.getApplicationContext<CalCounterApp>()).nextStartedActivity
            assertEquals(MainActivity::class.java.name, next.component!!.className)
            assertEquals("what is the weather like in flurbleton", next.getStringExtra(Intent.EXTRA_TEXT))
        }
    }

    @Test
    fun `words to type on with are looked up in the app, for their own meal`() {
        skipSetup()
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_ADD).putExtra(Intent.EXTRA_TEXT, "cal add a banana for lunch")).use {
            see("a banana")
            see(hasText("Lunch", substring = true))
            see("Banana")
        }
    }

    @Test
    fun `speaking on the add screen goes on from what was typed`() {
        val lunch = runBlocking { app.diary.meals() }.first { it.name == "Lunch" }
        val model = AddViewModel(app, Target(today.toEpochDay(), lunch.id), "2 eggs, ")
        fun hear(said: String, foods: String) {
            model.hear(said)
            await(foods) { model.search.query == foods }
        }
        hear("cal add toast", "2 eggs, toast")
        assertEquals(lunch.id, model.target.value.mealId)
        hear("and a banana for dinner", "2 eggs, toast, a banana")
        assertEquals("Dinner", runBlocking { app.diary.meals() }.first { it.id == model.target.value.mealId }.name)
    }

    private fun ActivityScenario<VoiceActivity>.closed(): Boolean {
        var closing = true
        if (state != Lifecycle.State.DESTROYED) onActivity { closing = it.isFinishing }
        return closing
    }
}
