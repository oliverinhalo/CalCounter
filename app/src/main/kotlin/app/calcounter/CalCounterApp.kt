package app.calcounter

import android.app.Application
import app.calcounter.widget.TodayWidget
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class CalCounterApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container.scope.launch { container.catalog.warmUp() }
        container.scope.launch {
            container.settings.settings.map { listOf(it.goals, it.energyUnit, it.view, it.wallpaperColours) }.distinctUntilChanged().drop(1).collect { TodayWidget.refresh(this@CalCounterApp) }
        }
        // Picks up anything a previous run couldn't write, including days that were still in the future.
        container.scope.launch { if (container.settings.current().healthSync) container.healthSync.schedule() }
    }
}
