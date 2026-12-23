package app.calcounter

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.calcounter.data.BodyRepository
import app.calcounter.data.GoalCheck
import app.calcounter.data.GoalOffer
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.WeighInEntity
import app.calcounter.data.health.HealthConnection
import app.calcounter.data.health.HealthSync
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.Activity
import app.calcounter.domain.BodyProfile
import app.calcounter.domain.EnergyNeed
import app.calcounter.domain.GoalCalculator
import app.calcounter.domain.Pace
import app.calcounter.domain.Sex
import app.calcounter.domain.WeighIn
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class GoalCheckTest {
    @get:Rule val folder = TemporaryFolder()

    private val context = RuntimeEnvironment.getApplication()
    private val database = DiaryDatabase.create(context, fileOrNullForMemory = null)
    private val settings by lazy { SettingsStore(PreferenceDataStoreFactory.create { File(folder.root, "test.preferences_pb") }) }
    private val body by lazy { BodyRepository(database, HealthSync(context, database, settings, HealthConnection { null }), onChanged = {}) }
    private val check by lazy { GoalCheck(settings, body) }

    private val today: LocalDate = LocalDate.of(2026, 12, 23)
    private val answers = Settings(setupDone = true, sex = Sex.Male, birthYear = 1990, heightCm = 180.0, activity = Activity.Sedentary, pace = Pace.Lose, goalWorkedOut = true)
    private val at80kg = answers.withNewGoal(today.minusDays(60)) { copy(goalKcal = 1550) }

    @AfterTest
    fun close() = database.close()

    private fun offer(settings: Settings, kg: Double, need: EnergyNeed.Measured? = null, on: LocalDate = today) =
        GoalCheck.offer(settings, kg, listOf(WeighIn(on.toEpochDay(), kg)), need, on)

    @Test
    fun `a goal that still fits is left alone`() {
        assertEquals(1550, GoalCalculator.suggest(GoalCalculator.burnedInADay(BodyProfile(Sex.Male, 36, 180.0, 80.0, Activity.Sedentary, Pace.Lose)), 80.0, Pace.Lose, Sex.Male).kcal)
        assertNull(offer(at80kg, 80.0))
        assertNull(offer(at80kg, 77.0), "three kilos are 36 kcal")
    }

    @Test
    fun `a goal is offered when the weight has moved it, but not days after the last one`() {
        val offer = assertNotNull(offer(at80kg, 90.0))
        assertEquals(GoalOffer.Why.AtWeight(90.0), offer.why)
        assertEquals(1670, offer.options.single().goals.kcal)
        assertNull(offer(at80kg.copy(goalDecidedOn = today.minusDays(13).toEpochDay()), 90.0))
        assertNotNull(offer(at80kg.copy(goalDecidedOn = today.minusDays(14).toEpochDay()), 90.0))
    }

    @Test
    fun `a goal that was typed in is never questioned`() {
        assertNull(offer(at80kg.copy(goalWorkedOut = false), 90.0))
        assertNull(offer(Settings(setupDone = true, goalKcal = 2400), 90.0))
        assertNull(offer(at80kg.copy(goalWorkedOut = false), 90.0, EnergyNeed.Measured(2500, 100, 1, 28)))
    }

    @Test
    fun `an activity that nobody chose is asked about once`() {
        val old = at80kg.copy(goalWorkedOut = null, goalDecidedOn = 0, activity = Activity.Light, goalKcal = 1900)
        val offer = assertNotNull(offer(old, 80.0))
        assertEquals(GoalOffer.Why.ActivityWasGuessed, offer.why)
        assertEquals(listOf(Activity.Sedentary to 1550, Activity.Light to 1860), offer.options.map { it.activity to it.goals.kcal })
        assertNull(offer(old.copy(goalWorkedOut = true), 80.0))
        assertIs<GoalOffer.Why.DiaryShows>(offer(old, 80.0, EnergyNeed.Measured(2300, 60, 1, 28))?.why, "what was measured beats any answer")
    }

    @Test
    fun `what the diary shows has to differ by more than it can be wrong`() {
        assertNull(offer(at80kg, 80.0, EnergyNeed.Measured(2200, 150, 1, 28)))
        val offer = assertNotNull(offer(at80kg, 80.0, EnergyNeed.Measured(2350, 150, 1, 28)))
        assertEquals(1800, offer.options.single().goals.kcal)
    }

    @Test
    fun `reaching the goal weight offers to stay there, at once`() {
        val nearly = at80kg.copy(goalWeightKg = 80.0, goalDecidedOn = today.toEpochDay())
        assertNull(offer(nearly, 80.4))
        val offer = assertNotNull(offer(nearly, 79.9))
        assertEquals(Pace.Maintain, offer.pace)
        assertEquals(2100, offer.options.single().goals.kcal)
        assertNull(offer(nearly.copy(refusedGoalKcal = 2100), 79.5))
        assertNull(offer(nearly.copy(pace = Pace.Gain), 79.9), "somebody who wants to gain isn't there yet")
    }

    @Test
    fun `accepting changes today and the other days, and an undo brings all of it back`() = runBlocking {
        settings.update { at80kg.copy(otherDays = setOf(DayOfWeek.SATURDAY), otherDaysKcal = 2300) }
        body.saveWeight(WeighInEntity(today.toEpochDay(), 90.0, 1))
        val before = settings.current()
        val offer = assertNotNull(check.observe(today).first())
        val undo = check.accept(offer, offer.options.single(), today)
        val after = settings.current()
        assertEquals(listOf(1670, 2420), listOf(after.goalKcal, after.otherDaysKcal))
        assertEquals(1550, after.goalsOn(today.minusDays(1)).kcal)
        assertEquals(1670, after.goalsOn(today).kcal)
        assertNull(check.observe(today).first())
        undo()
        assertEquals(before, settings.current())
    }

    @Test
    fun `a goal that was kept is only questioned again when the answer changes`() = runBlocking<Unit> {
        settings.update { at80kg }
        body.saveWeight(WeighInEntity(today.toEpochDay(), 90.0, 1))
        check.keep(assertNotNull(check.observe(today).first()), today)
        val kept = settings.current()
        assertEquals(1550, kept.goalKcal)
        val later = today.plusDays(20)
        assertNull(offer(kept, 91.0, on = later))
        assertNotNull(offer(kept, 97.0, on = later))
    }

    @Test
    fun `each day keeps the goal it had`() {
        val first = at80kg.copy(otherDays = setOf(DayOfWeek.SATURDAY), otherDaysKcal = 2300)
        val second = first.withNewGoal(today.minusDays(10)) { copy(goalKcal = 1700) }
        val third = second.withNewGoal(today) { copy(goalKcal = 1650) }.withNewGoal(today) { copy(goalKcal = 1600) }
        val saturday = LocalDate.of(2026, 12, 12)
        assertEquals(listOf(1550, 2300, 1700, 1700, 1600, 1600), listOf(saturday.minusDays(1), saturday, saturday.plusDays(1), today.minusDays(1), today, today.plusDays(1)).map { third.goalsOn(it).kcal })
        assertEquals(first.earlierGoals.size + 2, third.earlierGoals.size, "changing it twice in a day is one change")
    }

    @Test
    fun `setting up for the first time leaves no earlier goal behind`() {
        assertEquals(emptyList(), Settings().withNewGoal(today) { copy(setupDone = true, goalKcal = 1800) }.earlierGoals)
    }
}
