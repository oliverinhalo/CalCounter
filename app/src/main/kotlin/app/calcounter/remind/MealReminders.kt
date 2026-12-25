package app.calcounter.remind

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.app.NotificationCompat
import androidx.core.graphics.createBitmap
import app.calcounter.AppContainer
import app.calcounter.MainActivity
import app.calcounter.R
import app.calcounter.data.MealOffer
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.ViewStyle
import app.calcounter.domain.FoodPicture
import app.calcounter.domain.MealReminder
import app.calcounter.ui.components.drawable
import app.calcounter.ui.detail
import app.calcounter.ui.labelInSentence
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.offerTitle
import app.calcounter.ui.text
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Sets an alarm only for the next moment that anything could be due, and decides the rest when it goes off. So it doesn't
 * matter what was logged, changed or restored in between.
 */
class MealReminders(private val app: AppContainer, private val now: () -> LocalDateTime = LocalDateTime::now) {
    private val context = app.context
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val turn = Mutex()

    val areAllowed: Boolean
        get() = notifications.areNotificationsEnabled() && notifications.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    suspend fun keepAlarmInStep() = app.settings.settings.map { it.remindAbout }.distinctUntilChanged().collectLatest { wanted ->
        if (wanted.isEmpty()) setAlarm(null) else app.diary.observeMeals().collect { askAboutWhatIsDue() }
    }

    suspend fun askAboutWhatIsDue() = turn.withLock {
        val settings = app.settings.current()
        val now = now()
        val today = now.toLocalDate()
        val times = app.diary.meals().filter { it.id in settings.remindAbout }
            .associateWith { today.atStartOfDay().plusMinutes(MealReminder.minuteFor(it.minuteOfDay, app.diary.minutesLoggedAt(it.id, today)).toLong()) }
        val since = maxOf(settings.remindedUntil, now.minusHours(HOURS_UNTIL_TOO_LATE).toMillis())
        val due = times.filterValues { it.toMillis() > since && it <= now }.keys
        if (due.isNotEmpty() && areAllowed) {
            val logged = mealsLogged(today)
            due.filter { it.id !in logged }.forEach { ask(it, today, settings) }
        }
        app.settings.update { it.copy(remindedUntil = now.toMillis()) }
        setAlarm(times.values.filter { it > now }.minOrNull() ?: times.values.minOrNull()?.plusDays(1))
    }

    /** The punctual one waits while the phone has been lying still for long. The patient one doesn't, but may be an hour late. */
    private fun setAlarm(at: LocalDateTime?) {
        val (punctual, patient) = List(2) { which ->
            PendingIntent.getBroadcast(context, which, Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_CHECK), PendingIntent.FLAG_IMMUTABLE)
        }
        if (at == null) {
            alarms.cancel(punctual)
            alarms.cancel(patient)
        } else {
            alarms.setWindow(AlarmManager.RTC_WAKEUP, at.toMillis(), TimeUnit.MINUTES.toMillis(SHORTEST_WINDOW_ALLOWED_MINUTES), punctual)
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toMillis(), patient)
        }
    }

    suspend fun logOffered(mealId: Long, day: LocalDate) {
        val logged = app.oneTapMeals.logOnce(mealId, day)
        if (logged == null) {
            notifications.cancel(day.tag, mealId.toInt())
            return
        }
        val meal = logged.meal
        val settings = app.settings.current()
        val today = now().toLocalDate()
        val undo = Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_UNDO).about(meal, day).putExtra(ReminderReceiver.EXTRA_IDS, logged.entryIds.toLongArray())
        show(
            meal, day,
            note(meal, day, settings, logged.offer).setSilent(true).setTimeoutAfter(OneTapMeals.UNDO_MS)
                .setContentTitle("Added ${offerTitle(logged.offer, meal.name, today).lowercaseFirst()}")
                .setContentText("${settings.energyUnit.text(logged.offer.kcal)}, ${if (day == today) leftTodayText(day, settings) else day.labelInSentence(today)}")
                .addAction(0, "Undo", broadcast(meal, undo)),
        )
    }

    private suspend fun leftTodayText(day: LocalDate, settings: Settings): String {
        val left = settings.goalKcalOn(day, app.body.observeDay(day).first().exerciseKcal) - app.diary.observeDay(day).first().sumOf { it.nutrients.kcal }
        return "${settings.energyUnit.text(abs(left))} ${if (left < 0) "over" else "left"} today"
    }

    suspend fun undo(mealId: Long, day: LocalDate, ids: List<Long>) {
        app.oneTapMeals.undo(ids, day)
        notifications.cancel(day.tag, mealId.toInt())
    }

    suspend fun removeThoseAboutLoggedMeals() {
        notifications.activeNotifications.groupBy { it.tag?.toLongOrNull() }.forEach { (day, shown) ->
            if (day == null) return@forEach
            val logged = mealsLogged(LocalDate.ofEpochDay(day))
            shown.filter { it.id.toLong() in logged }.forEach { notifications.cancel(it.tag, it.id) }
        }
    }

    private suspend fun mealsLogged(day: LocalDate): Set<Long> = app.diary.observeDay(day).first().map { it.mealId }.toSet()

    private suspend fun ask(meal: MealSlotEntity, day: LocalDate, settings: Settings) {
        val offer = app.mealOffers.forEmptyMeal(meal.id, day).firstOrNull()
        val note = note(meal, day, settings, offer).setTimeoutAfter(TimeUnit.HOURS.toMillis(SHOWN_HOURS)).setContentTitle("Nothing logged for ${meal.name.lowercaseFirst()} yet")
        if (offer == null) {
            note.setContentText("Tap to add what you had.")
        } else {
            val what = "${offerTitle(offer, meal.name, day)}, ${settings.energyUnit.text(offer.kcal)}: ${offer.detail().lowercaseFirst()}"
            note.setContentText(what).setStyle(NotificationCompat.BigTextStyle().bigText(what))
                .addAction(0, "Add it", broadcast(meal, Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_ADD_FROM_REMINDER).about(meal, day)))
        }
        show(meal, day, note.addAction(0, "Scan", open(MainActivity.ACTION_SCAN, meal, day)))
    }

    private fun note(meal: MealSlotEntity, day: LocalDate, settings: Settings, offer: MealOffer?) =
        NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification).setColor(COBALT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(open(MainActivity.ACTION_ADD, meal, day))
            .setLargeIcon(offer?.takeIf { settings.view == ViewStyle.Full }?.let { plate(it.entries.maxBy { entry -> entry.nutrients.kcal }.name) })

    private fun show(meal: MealSlotEntity, day: LocalDate, note: NotificationCompat.Builder) {
        // Repeating this changes nothing, not even what somebody has set for the channel.
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminders_channel), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.reminders_channel_description) },
        )
        notifications.notify(day.tag, meal.id.toInt(), note.build())
    }

    /** With the meal as the number, each meal of a day has one reminder at most. */
    private val LocalDate.tag get() = toEpochDay().toString()

    private fun broadcast(meal: MealSlotEntity, intent: Intent) =
        PendingIntent.getBroadcast(context, meal.id.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun open(action: String, meal: MealSlotEntity, day: LocalDate) =
        PendingIntent.getActivity(context, meal.id.toInt(), Intent(context, MainActivity::class.java).setAction(action).about(meal, day), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun Intent.about(meal: MealSlotEntity, day: LocalDate) = putExtra(MainActivity.EXTRA_MEAL, meal.id).putExtra(MainActivity.EXTRA_DAY, day.toEpochDay())

    /** The plate that Compose draws in the app. */
    private fun plate(food: String): Bitmap = createBitmap(PLATE, PLATE).also { bitmap ->
        val canvas = Canvas(bitmap)
        val centre = PLATE / 2f
        val rim = PLATE * 0.036f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawCircle(centre, centre, centre, paint)
        canvas.drawCircle(centre, centre, PLATE * 0.4f, paint.apply { color = WELL })
        canvas.drawCircle(centre, centre, centre - rim / 2, paint.apply { color = COBALT; style = Paint.Style.STROKE; strokeWidth = rim })
        val inset = (PLATE * 0.16f).toInt()
        context.getDrawable(FoodPicture.of(food).drawable)?.apply { setBounds(inset, inset, PLATE - inset, PLATE - inset) }?.draw(canvas)
    }

    private fun LocalDateTime.toMillis() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private companion object {
        const val CHANNEL = "meals"

        const val HOURS_UNTIL_TOO_LATE = 3L
        const val SHOWN_HOURS = 12L

        const val SHORTEST_WINDOW_ALLOWED_MINUTES = 10L
        const val PLATE = 192
        const val COBALT = 0xFF1C3FAA.toInt()
        const val WELL = 0xFFE2EAFA.toInt()
    }
}
