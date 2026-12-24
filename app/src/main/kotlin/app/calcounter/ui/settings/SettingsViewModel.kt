package app.calcounter.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.QuickTile
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.health.HealthLink
import app.calcounter.data.health.HealthState
import app.calcounter.data.health.with
import app.calcounter.data.remote.AppUpdate
import app.calcounter.data.settings.PhotoEngine
import app.calcounter.data.settings.Settings
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsState(
    val settings: Settings,
    val meals: List<MealSlotEntity>,
    val health: HealthState,
    val hasClaudeKey: Boolean,
    val update: AppUpdate? = null,
    val canRemind: Boolean = false,
    val canInstallUpdates: Boolean = false,
) {
    val reminded: List<MealSlotEntity> get() = if (canRemind) meals.filter { it.id in settings.remindAbout } else emptyList()
}

class SettingsViewModel(private val app: AppContainer) : ViewModel(app.screenScope()) {
    private val health = MutableStateFlow(HealthState())
    private val canRemind = MutableStateFlow(false)
    private val canInstallUpdates = MutableStateFlow(false)

    val state: StateFlow<SettingsState?> =
        combine(app.settings.settings, app.diary.observeMeals(), health, app.secrets.hasClaudeKey, app.updater.offer, ::SettingsState)
            .combine(canRemind) { state, canRemind -> state.copy(canRemind = canRemind) }
            .combine(canInstallUpdates) { state, canInstall -> state.copy(canInstallUpdates = canInstall) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun change(change: (Settings) -> Settings) {
        viewModelScope.launch { app.settings.update(change) }
    }

    /** Permissions can be changed outside the app at any time. */
    fun refreshPermissions() {
        canRemind.value = app.reminders.areAllowed
        canInstallUpdates.value = app.updater.mayInstall
        viewModelScope.launch { health.value = app.health.state() }
    }

    fun remindAboutMainMealsIfAllowed() {
        canRemind.value = app.reminders.areAllowed
        if (!canRemind.value) {
            app.messages.show("Notifications are off for CalCounter", "Open settings") {
                app.context.startActivity(
                    Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, app.context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return
        }
        viewModelScope.launch {
            val meals = app.diary.meals()
            val main = meals.filter { it.kind != MealKind.Snack }.ifEmpty { meals }.map { it.id }.toSet()
            app.settings.update { it.remindingFromNowOn(it.remindAbout.ifEmpty { main }) }
        }
    }

    fun addTile(tile: QuickTile) = tile.askToAdd(app.context) { app.messages.show("It's in Quick Settings already") }

    /** Offers the last month too, so that the other side isn't empty before today. */
    fun onHealthAnswer(link: HealthLink) {
        viewModelScope.launch {
            val state = app.health.state()
            health.value = state
            if (link !in state.allowed) {
                app.messages.show(if (link == HealthLink.Exercise) "Health Connect needs permission to show your exercise" else "Health Connect needs permission to receive your ${if (link == HealthLink.Meals) "meals" else "weight and water"}")
                return@launch
            }
            app.settings.update { it.with(link, on = true) }
            app.healthSync.writeLastMonth(link)
            if (link != HealthLink.Meals) app.healthReader.read(evenIfJustRead = true)
            app.messages.show(if (link == HealthLink.Exercise) "Reading the last 30 days" else "Syncing the last 30 days")
        }
    }

    fun saveMeal(slot: MealSlotEntity) {
        viewModelScope.launch { app.diary.saveMeal(slot) }
    }

    fun deleteMeal(slot: MealSlotEntity) {
        viewModelScope.launch { app.diary.deleteMealMovingItsEntries(slot) }
    }

    fun saveClaudeKey(key: String) {
        viewModelScope.launch {
            app.secrets.saveClaudeKey(key)
            app.settings.update { it.copy(photoEngine = PhotoEngine.Claude) }
        }
    }

    fun removeClaudeKey() {
        app.secrets.clearClaudeKey()
        change { it.copy(photoEngine = PhotoEngine.OnDevice) }
    }

    fun export(uri: Uri) = file("Backup saved") { app.backup.exportTo(uri) }

    fun exportCsv(uri: Uri) = file("Spreadsheet saved") { app.backup.exportSpreadsheet(uri) }

    fun restore(uri: Uri) = file("Backup restored") { app.restore(uri) }

    private fun file(done: String, work: suspend () -> Unit) {
        app.scope.launch { app.messages.show(problemWithFile(work) ?: done) }
    }

    fun backUpDailyTo(file: Uri) {
        app.scope.launch {
            val works = app.autoBackup.startWith(file)
            app.messages.show(if (works) "Backed up. That happens every day from now on." else "That place can't keep a backup up to date. Try Google Drive, or a folder on this phone.")
        }
    }

    fun stopBackingUp() {
        app.scope.launch { app.autoBackup.stop() }
    }

    fun backUpNow() {
        app.scope.launch { if (app.autoBackup.saveIfOn()) app.messages.show("Backup saved") }
    }

    fun checkForUpdate() {
        viewModelScope.launch {
            try {
                if (app.updater.look() == null) app.messages.show("You have the latest version") else showUpdate()
            } catch (_: IOException) {
                app.messages.show("Couldn't check for updates. Are you online?")
            }
        }
    }

    fun showUpdate() {
        app.updater.isShown.value = true
    }

    /** Stays on when Android still has to allow it, because allowing it can end the app. The switch shows both together. */
    fun installUpdatesByItself(on: Boolean) {
        change { it.copy(installUpdates = on, checkUpdates = on || it.checkUpdates) }
        if (!on || app.updater.mayInstall) return
        app.context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${app.context.packageName}".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

data class SettingsActions(
    val change: ((Settings) -> Settings) -> Unit = {},
    val health: (HealthLink, Boolean) -> Unit = { _, _ -> },
    val remind: (Boolean) -> Unit = {},
    val addTile: (QuickTile) -> Unit = {},
    val saveMeal: (MealSlotEntity) -> Unit = {},
    val deleteMeal: (MealSlotEntity) -> Unit = {},
    val saveClaudeKey: (String) -> Unit = {},
    val removeClaudeKey: () -> Unit = {},
    val backUpDaily: (Boolean) -> Unit = {},
    val backUpNow: () -> Unit = {},
    val backup: () -> Unit = {},
    val restore: () -> Unit = {},
    val csv: () -> Unit = {},
    val checkForUpdate: () -> Unit = {},
    val showUpdate: () -> Unit = {},
    val installUpdates: (Boolean) -> Unit = {},
)
