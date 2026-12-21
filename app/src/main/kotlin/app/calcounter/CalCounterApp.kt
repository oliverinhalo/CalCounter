package app.calcounter

import android.app.Application
import kotlinx.coroutines.launch

class CalCounterApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container.scope.launch { container.catalog.warmUp() }
        // Picks up anything a previous run couldn't write, including days that were still in the future.
        container.scope.launch { if (container.settings.current().healthSync) container.healthSync.schedule() }
    }
}
