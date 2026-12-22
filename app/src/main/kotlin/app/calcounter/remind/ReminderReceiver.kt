package app.calcounter.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.calcounter.CalCounterApp
import app.calcounter.MainActivity
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Wakes up for the next reminder, after a restart and when the clock changes, and takes the taps on the buttons of reminders and the widget. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = (context.applicationContext as CalCounterApp).container
        val meal = intent.getLongExtra(MainActivity.EXTRA_MEAL, 0)
        val day = LocalDate.ofEpochDay(intent.getLongExtra(MainActivity.EXTRA_DAY, 0))
        val result = goAsync()
        app.scope.launch {
            try {
                when (intent.action) {
                    ACTION_ADD -> app.reminders.add(meal, day)
                    ACTION_LOG -> app.oneTapMeals.log(meal, day)
                    ACTION_UNDO -> app.reminders.undo(meal, day, intent.getLongArrayExtra(EXTRA_IDS)?.toList().orEmpty())
                    else -> app.reminders.check()
                }
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        const val ACTION_CHECK = "app.calcounter.CHECK_MEALS"

        /** From a reminder, which then says what was added. */
        const val ACTION_ADD = "app.calcounter.ADD_MEAL"

        /** From the widget, which shows it by itself. */
        const val ACTION_LOG = "app.calcounter.LOG_MEAL"
        const val ACTION_UNDO = "app.calcounter.UNDO_MEAL"
        const val EXTRA_IDS = "ids"
    }
}
