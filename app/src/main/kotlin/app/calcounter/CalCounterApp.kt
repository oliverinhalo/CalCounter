package app.calcounter

import android.app.Application
import app.calcounter.data.BackupWorker
import app.calcounter.data.health.HealthLink
import app.calcounter.data.health.isOn
import app.calcounter.update.UpdateWorker
import app.calcounter.widget.TodayWidget
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class CalCounterApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container.problems.recordCrashes()
        container.scope.launch { container.catalog.warmUp() }
        container.scope.launch {
            container.settings.settings.map { listOf(it.goals, it.otherDays, it.otherDaysKcal, it.exerciseCounts, it.energyUnit, it.view, it.wallpaperColours) }.distinctUntilChanged().drop(1).collect { TodayWidget.refresh(this@CalCounterApp) }
        }
        container.scope.launch { container.reminders.keepAlarmInStep() }
        container.scope.launch { writeHealthLeftFromEarlierRuns() }
        container.scope.launch { container.settings.follow({ it.backupFile != null }, { BackupWorker.schedule(this@CalCounterApp) }, { BackupWorker.cancel(this@CalCounterApp) }) }
        // To Android a debug build is another app, which no release can update.
        container.scope.launch { container.settings.follow({ it.installsUpdates && !BuildConfig.DEBUG }, { UpdateWorker.schedule(this@CalCounterApp) }, { UpdateWorker.cancel(this@CalCounterApp) }) }
    }

    private suspend fun writeHealthLeftFromEarlierRuns() {
        val settings = container.settings.current()
        if (settings.isOn(HealthLink.Meals) || settings.isOn(HealthLink.Body)) container.healthSync.schedule()
    }
}
