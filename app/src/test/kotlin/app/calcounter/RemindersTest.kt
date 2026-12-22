package app.calcounter

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import app.calcounter.data.QuickCalories
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.settings.Settings
import app.calcounter.domain.Nutrients
import app.calcounter.remind.MealReminders
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Reminders about meals, with a clock of their own. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class RemindersTest {
    private val context = RuntimeEnvironment.getApplication()
    private val app = AppContainer(context, DiaryDatabase.create(context, fileOrNullForMemory = null), FoodCatalog { File("src/main/assets/foods.db") })
    private val today: LocalDate = LocalDate.of(2026, 12, 22)
    private var now = today.atTime(8, 0)
    private val reminders = MealReminders(app) { now }
    private val notifications = context.getSystemService(NotificationManager::class.java)

    @BeforeTest
    fun remindAboutBreakfastAndLunch() = runBlocking {
        val meals = setOf(slot("Breakfast"), slot("Lunch"))
        app.settings.update { Settings(remindAbout = meals, remindedUntil = now.toMillis()) }
    }

    @AfterTest
    fun close() {
        runBlocking { app.settings.update { Settings() } }
        app.database.close()
    }

    private fun LocalDateTime.toMillis() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private suspend fun slot(name: String) = app.diary.meals().first { it.name == name }.id

    private suspend fun eat(meal: String, at: LocalDateTime, vararg foods: String) =
        app.diary.addAll(foods.map { QuickCalories.entry(it, Nutrients(100.0, 5.0, 10.0, 2.0), at.toLocalDate(), slot(meal), at.toMillis()) })

    private suspend fun breakfastsBefore(hour: Int = 8, minute: Int = 0) = (1L..5L).forEach { eat("Breakfast", today.minusDays(it).atTime(hour, minute), "Porridge", "Banana", "Coffee, white") }

    private fun check(hour: Int, minute: Int = 0) = runBlocking {
        now = today.atTime(hour, minute)
        reminders.askAboutWhatIsDue()
    }

    private suspend fun diary(): List<DiaryEntryEntity> = app.diary.observeDay(today).first()

    private fun shown(): List<Notification> = notifications.activeNotifications.map { it.notification }
    private val Notification.title get() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private val Notification.text get() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()
    private val Notification.buttons get() = actions.map { it.title.toString() }

    private fun nextAlarm(): LocalDateTime? = shadowOf(context.getSystemService(AlarmManager::class.java)).peekNextScheduledAlarm()
        ?.let { Instant.ofEpochMilli(it.triggerAtMs).atZone(ZoneId.systemDefault()).toLocalDateTime() }

    @Test
    fun `asks once, and offers the usual meal`() = runBlocking {
        breakfastsBefore()
        check(8, 29)
        assertEquals(emptyList(), shown())
        assertEquals(today.atTime(8, 30), nextAlarm(), "half an hour after it is usually logged")
        check(8, 31)
        val asked = shown().single()
        assertEquals("Nothing logged for breakfast yet", asked.title)
        assertEquals("Usual breakfast, 300 kcal: porridge, banana, coffee", asked.text)
        assertEquals(listOf("Add it", "Scan"), asked.buttons)
        notifications.cancelAll()
        check(8, 40)
        assertEquals(emptyList(), shown(), "it was swiped away")
    }

    @Test
    fun `adding from the reminder logs the meal once, and can be undone`() = runBlocking {
        breakfastsBefore()
        check(9)
        reminders.logOffered(slot("Breakfast"), today)
        assertEquals(listOf("Porridge", "Banana", "Coffee, white"), diary().map { it.name })
        val added = shown().single()
        assertEquals("Added usual breakfast", added.title)
        assertEquals("300 kcal, 1,700 kcal left today", added.text)
        assertEquals(listOf("Undo"), added.buttons)

        reminders.logOffered(slot("Breakfast"), today)
        assertEquals(3, diary().size, "a second tap changes nothing")

        reminders.undo(slot("Breakfast"), today, diary().map { it.id })
        assertEquals(emptyList(), diary())
        assertEquals(emptyList(), shown())
    }

    @Test
    fun `says nothing about a meal that is logged, and moves on to the next`() = runBlocking {
        eat("Breakfast", today.atTime(8, 10), "Toast")
        check(9, 30)
        assertEquals(emptyList(), shown())
        val lunch = app.diary.meals().first { it.name == "Lunch" }
        assertEquals(today.atStartOfDay().plusMinutes(lunch.minuteOfDay + 60L), nextAlarm())
    }

    @Test
    fun `logging the meal in the app takes the reminder away`() = runBlocking {
        val breakfast = app.diary.meals().first { it.name == "Breakfast" }
        now = today.atStartOfDay().plusMinutes(breakfast.minuteOfDay + 61L)
        reminders.askAboutWhatIsDue()
        assertEquals("Tap to add what you had.", shown().single().text)
        assertEquals(listOf("Scan"), shown().single().buttons, "there is nothing to offer yet")
        eat("Lunch", now, "Soup")
        reminders.removeThoseAboutLoggedMeals()
        assertEquals(1, shown().size)
        eat("Breakfast", now, "Toast")
        reminders.removeThoseAboutLoggedMeals()
        assertEquals(emptyList(), shown())
    }

    @Test
    fun `after a long time off, only what is still worth asking`() = runBlocking {
        breakfastsBefore()
        check(23)
        assertEquals(emptyList(), shown())
        assertEquals(today.plusDays(1).atTime(8, 30), nextAlarm())
    }

    @Test
    fun `no alarm without reminders`() = runBlocking {
        check(8)
        assertNotNull(nextAlarm())
        app.settings.update { it.remindingFromNowOn(emptySet()) }
        check(8, 1)
        assertNull(nextAlarm())
        assertTrue(shown().isEmpty())
    }
}
