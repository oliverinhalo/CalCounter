package app.calcounter.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.calcounter.CalCounterApp
import app.calcounter.MainActivity
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Also runs after a restart and when the clock changes, because alarms don't survive those. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = (context.applicationContext as CalCounterApp).container
        val meal = intent.getLongExtra(MainActivity.EXTRA_MEAL, 0)
        val day = LocalDate.ofEpochDay(intent.getLongExtra(MainActivity.EXTRA_DAY, 0))
        val result = goAsync()
        app.scope.launch {
            try {
                when (intent.action) {
                    ACTION_ADD_FROM_REMINDER -> app.reminders.logOffered(meal, day)
                    ACTION_LOG_FROM_WIDGET -> app.oneTapMeals.logOnce(meal, day)
                    ACTION_UNDO -> app.reminders.undo(meal, day, intent.getLongArrayExtra(EXTRA_IDS)?.toList().orEmpty())
                    else -> app.reminders.askAboutWhatIsDue()
                }
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        const val ACTION_CHECK = "app.calcounter.CHECK_MEALS"

        const val ACTION_ADD_FROM_REMINDER = "app.calcounter.ADD_MEAL"

        const val ACTION_LOG_FROM_WIDGET = "app.calcounter.LOG_MEAL"
        const val ACTION_UNDO = "app.calcounter.UNDO_MEAL"
        const val EXTRA_IDS = "ids"
    }
}
