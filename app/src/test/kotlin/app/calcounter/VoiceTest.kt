package app.calcounter

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.speech.RecognizerIntent
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.calcounter.data.ReadItem
import app.calcounter.data.settings.Tracker
import app.calcounter.domain.AdditionRole
import app.calcounter.domain.CookingMethod
import app.calcounter.domain.Exercise
import app.calcounter.ui.Target
import app.calcounter.ui.add.AddViewModel
import app.calcounter.voice.Asked
import app.calcounter.voice.Change
import app.calcounter.voice.DiaryFunctionService
import app.calcounter.voice.Heard
import app.calcounter.voice.NothingToRepeat
import app.calcounter.voice.Understood
import app.calcounter.voice.VoiceActivity
import app.calcounter.voice.result
import app.calcounter.voice.spoken
import app.calcounter.voice.title
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

class VoiceTest : AppTest() {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.now()

    private fun ask(vararg said: String) = runBlocking { app.voiceLog.understand(said.toList()) }

    private fun understand(vararg said: String) = ask(*said) as Heard?

    private val settings get() = runBlocking { app.settings.current() }

    @Test
    fun `an apple is an apple`() {
        val heard = assertNotNull(understand("cal add red apple"))
        assertTrue(heard.isSafeUnasked)
        val entry = heard.items.single().toEntry(today, 1, 0)!!
        assertEquals("Apple", entry.name)
        assertEquals(1.0, entry.quantity)
    }

    @Test
    fun `a steak in a pan with a large plate of chips comes with its oil`() {
        val heard = assertNotNull(understand("cal add 250 gram sirloin steak in frying pan with a large plate of chips"))
        assertTrue(heard.isSafeUnasked)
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
        assertFalse(assertNotNull(understand("chicken bacon caesar wrap")).isSafeUnasked)
        assertFalse(assertNotNull(understand("an apple and a flurble")).isSafeUnasked)
    }

    @Test
    fun `the reply says what was added and what is left`() = runBlocking {
        app.settings.update { it.copy(goalKcal = 2000, otherDays = emptySet()) }
        val heard = understand("two eggs and toast for breakfast")!!
        val logged = app.voiceLog.log(heard.items, heard.meal, heard.day)
        val kcal = logged.kcal.roundToInt()
        assertEquals("Added egg and white bread to breakfast. $kcal calories added, ${"%,d".format((2000 - logged.kcal).roundToInt())} calories left for today.", logged.spoken(settings))
        assertEquals(logged, app.voiceLog.undoLast())
        assertTrue(diary().isEmpty())
        assertNull(app.voiceLog.undoLast())
    }

    @Test
    fun `an assistant logs food, asks when unsure and takes it back`() = runBlocking {
        val service = Robolectric.buildService(DiaryFunctionService::class.java).create().get()
        assertTrue(service.logFood("cal add red apple", false).isLogged)
        assertEquals("Apple", diary().single().name)
        assertEquals("Took apple out again.", service.undoLast())
        assertTrue(diary().isEmpty())

        val asked = service.logFood("chicken bacon caesar wrap for lunch", false)
        assertFalse(asked.isLogged)
        assertTrue(asked.message.endsWith("Is that right?"), asked.message)
        assertTrue(diary().isEmpty())
        assertTrue(service.logFood("chicken bacon caesar wrap for lunch", true).isLogged)
        assertEquals(1, service.getToday().foods.size)

        // Agreeing to what wasn't found would leave it out without a word.
        assertFalse(service.logFood("an apple and a flurble", true).isLogged)
        assertEquals(1, diary().size)
    }

    @Test
    fun `an assistant keeps track of water, weight and exercise too`() = runBlocking {
        val service = Robolectric.buildService(DiaryFunctionService::class.java).create().get()
        assertEquals("Added 500 millilitres of water. 500 of 2,000 millilitres today.", service.logWater(500))
        assertEquals("Logged 78.4 kilos.", service.logWeight(78.4))
        assertTrue(service.logExercise("a run", 30).startsWith("Added 30 minutes of running. "))
        assertEquals("Took 30 minutes of running out again.", service.undoLast())
        assertEquals("Nothing to take back.", service.undoLast())
        assertFailsWith<AppFunctionInvalidArgumentException> { service.logWeight(784.0) }
        assertTrue(service.logFood("a pint of water", false).isLogged)
        assertEquals(1068, body().waterMl)
        assertEquals("Nothing is logged yet. How long was it?", service.logFood("I went for a run", true).message)
    }

    private fun body(day: LocalDate = today) = runBlocking { app.body.observeDay(day).first() }

    private fun log(said: String, day: LocalDate? = null) = runBlocking { understand(said)!!.let { app.voiceLog.log(it.items, it.meal, day ?: it.day) } }

    @Test
    fun `a weight far from the last one is asked about`() {
        assertFalse((ask("I weigh 78.4 kilos") as Asked).isSafeUnasked)
        runBlocking { app.body.logWeight(today.minusDays(3), 78.9) }
        val near = ask("I weigh 78.4 kilos") as Asked
        assertTrue(near.isSafeUnasked)
        assertFalse((ask("I weigh 87.4 kilos") as Asked).isSafeUnasked)
        val logged = runBlocking { app.voiceLog.make(near.change) }
        assertTrue(logged.result(settings).startsWith("0.5 kg less than on "), logged.result(settings))
        assertEquals(78.4, body().latestWeight!!.kg)
        runBlocking { app.voiceLog.undo(logged) }
        assertEquals(78.9, body().latestWeight!!.kg)
    }

    @Test
    fun `yesterday's lunch comes again, but not on top of today's`() = runBlocking {
        assertEquals("No lunch to repeat", (ask("same lunch as yesterday") as NothingToRepeat).title())
        log("two eggs and toast for lunch", today.minusDays(1))
        val again = ask("same lunch as yesterday") as Asked
        assertTrue(again.isSafeUnasked)
        val logged = app.voiceLog.make(again.change)
        assertEquals("Added to lunch", logged.title(settings))
        assertEquals(listOf("Egg", "White bread, sliced"), diary().map { it.name })
        assertFalse((ask("same lunch as yesterday") as Asked).isSafeUnasked)
        // "Usual" is a habit, and one day is none.
        assertFalse((ask("my usual lunch for today") as Asked).isSafeUnasked)
    }

    @Test
    fun `an undo further down the list is udon`() {
        assertIs<Heard>(ask("udon noodles", "undo"))
        assertEquals(Understood.UndoLast, ask("undo"))
        assertEquals(Understood.UndoLast, ask("flurble", "undo"))
    }

    @Test
    fun `without a place for water it's a drink like any other`() {
        assertIs<Asked>(ask("a glass of water"))
        val trackers = settings.trackers
        runBlocking { app.settings.update { it.copy(trackers = trackers - Tracker.Water) } }
        assertIs<Heard>(ask("a glass of water"))
        runBlocking { app.settings.update { it.copy(trackers = trackers) } }
    }

    private fun open(words: String? = null, day: LocalDate? = null): ActivityScenario<VoiceActivity> {
        skipSetup()
        runBlocking { app.settings.update { it.copy(voiceReply = false) } }
        val speech = ComponentName("com.example.speech", "Speech")
        shadowOf(context.packageManager).run {
            addActivityIfNotPresent(speech)
            addIntentFilterForActivity(speech, IntentFilter(RecognizerIntent.ACTION_RECOGNIZE_SPEECH))
        }
        return ActivityScenario.launch(Intent(context, VoiceActivity::class.java).putExtra(Intent.EXTRA_TEXT, words).apply { if (day != null) putExtra(MainActivity.EXTRA_DAY, day.toEpochDay()) })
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
    fun `water goes in at once, and out and in again`() {
        open().use {
            it.say("a pint of water")
            see("Added 568 ml of water")
            see("568 of 2,000 ml today")
            tap("Add more")
            it.say("undo that")
            see("Took 568 ml of water out again")
            assertEquals(0, body().waterMl)
            tap("Put it back")
            see("Added 568 ml of water")
            assertEquals(568, body().waterMl)
        }
    }

    @Test
    fun `exercise asks how long it was`() {
        open().use {
            it.say("I went for a run")
            see("How long was it?")
            assertTrue(body().exercise.isEmpty())
            tap("30 min")
            see("Added 30 minutes of running")
            with(body().exercise.single()) { assertEquals(Exercise.Running to 30, kind to minutes) }
        }
    }

    @Test
    fun `a distance says enough, and so does the energy`() {
        runBlocking { app.body.logWeight(today, 80.0) }
        open().use {
            it.say("I ran 5k")
            see("Added 5 km of running")
            see(hasText("368 kcal burned in about 32 minutes", substring = true))
            with(body().exercise.single()) { assertEquals(Triple(Exercise.Running, 32, 368), Triple(kind, minutes, kcal.roundToInt())) }
            tap("Undo")
        }
        // With both, the energy still goes by the distance.
        val both = (ask("I ran 5k in 25 minutes") as Asked).change as Change.Workout
        assertEquals(25 to 368, both.likelyMinutes to both.kcal.roundToInt())
        val burned = ask("I burned 300 calories") as Asked
        assertTrue(burned.isSafeUnasked)
        assertEquals(300.0, (burned.change as Change.Workout).kcal)
        assertFalse((ask("I walked 90 miles") as Asked).isSafeUnasked)
    }

    @Test
    fun `a food is taken out of the diary by its name, and put back`() {
        log("a banana for breakfast")
        log("a coffee and a banana for lunch")
        log("fish and chips for dinner")
        val breakfast = runBlocking { app.diary.meals() }.first { it.name == "Breakfast" }.id
        fun names() = diary().map { it.name.lowercase() }
        open().use {
            it.say("remove the banana")
            see("Took banana out again")
            assertEquals(1, names().count { name -> "banana" in name })
            assertEquals(listOf(breakfast), diary().filter { "banana" in it.name.lowercase() }.map { it.mealId })
            tap("Put it back")
            await("the banana") { names().count { name -> "banana" in name } == 2 }
        }
        open().use {
            it.say("take out the banana from breakfast")
            await("one banana") { names().count { name -> "banana" in name } == 1 }
            assertTrue(diary().none { it.mealId == breakfast })
        }
        open().use {
            it.say("remove the coffee and the banana")
            see("Took coffee with milk and banana out again")
            assertTrue(names().none { "banana" in it || "coffee" in it })
        }
        open().use {
            it.say("I didn't have the pizza")
            see("No pizza to take out")
            assertTrue(diary().isNotEmpty())
        }
    }

    @Test
    fun `an assistant takes a food out too, and another app doesn't`() = runBlocking {
        log("an apple")
        open("remove the apple").use {
            see("No food in that")
            assertEquals(1, diary().size)
        }
        val service = Robolectric.buildService(DiaryFunctionService::class.java).create().get()
        assertEquals("Took apple out again.", service.logFood("remove the apple", false).message)
        assertTrue(diary().isEmpty())
        assertEquals("No apple to take out. It isn't in the diary today.", service.logFood("remove the apple", false).message)
    }

    @Test
    fun `it says how the day is going`() {
        skipSetup()
        runBlocking { app.settings.update { it.copy(goalKcal = 2000, otherDays = emptySet()) } }
        val kcal = log("two eggs and toast for breakfast").kcal
        open().use {
            it.say("how many calories have I got left")
            see("${"%,d".format((2000 - kcal).roundToInt())} kcal left for today")
            see("Breakfast")
            assertEquals(2, diary().size)
        }
    }

    @Test
    fun `asking what's in something logs nothing`() {
        open().use {
            it.say("how many calories are in a banana")
            see("Banana")
            see(hasText("g protein", substring = true))
            assertTrue(diary().isEmpty())
            tap(hasText("Add 1 food", substring = true))
            see(hasText("Added to", substring = true))
            assertEquals("Banana", diary().single().name)
        }
    }

    @Test
    fun `from another day's page it goes to that day`() {
        val yesterday = today.minusDays(1)
        open(day = yesterday).use {
            it.say("half a litre of water")
            see("Added 500 ml of water, yesterday")
            assertEquals(500 to 0, body(yesterday).waterMl to body().waterMl)
        }
    }

    @Test
    fun `another app can't undo or drink anything by itself`() {
        log("an apple")
        open("undo that").use {
            see("No food in that")
            assertEquals(1, diary().size)
        }
        open("a pint of water").use {
            see("Is this right?")
            assertEquals(0, body().waterMl)
            tap("Add 568 ml of water")
            see("Added 568 ml of water")
        }
    }

    @Test
    fun `never mind closes it`() {
        open().use {
            it.say("never mind")
            await("closing") { it.closed() }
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

    @Test
    fun `what was tapped is saved although the screen closes at once`() {
        val lunch = runBlocking { app.diary.meals() }.first { it.name == "Lunch" }
        val apple = assertNotNull(understand("cal add red apple")).items.single() as ReadItem.Found
        val model = AddViewModel(app, Target(today.toEpochDay(), lunch.id), "apple")
        model.log(apple.portion)
        model.viewModelScope.cancel()
        await("the apple is in the diary") { runBlocking { app.diary.entriesOf(today, lunch.id) }.any { it.name == "Apple" } }
    }

    private fun ActivityScenario<VoiceActivity>.closed(): Boolean {
        var closing = true
        if (state != Lifecycle.State.DESTROYED) onActivity { closing = it.isFinishing }
        return closing
    }
}
