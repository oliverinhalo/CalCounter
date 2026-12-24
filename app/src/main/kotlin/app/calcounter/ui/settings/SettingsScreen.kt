package app.calcounter.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.calcounter.BuildConfig
import app.calcounter.R
import app.calcounter.data.health.HealthLink
import app.calcounter.data.health.with
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.ThemeMode
import app.calcounter.data.settings.Tracker
import app.calcounter.domain.StateKind
import app.calcounter.ui.components.ActionRow
import app.calcounter.ui.components.AppDialog
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.RowLine
import app.calcounter.ui.components.Screen
import app.calcounter.ui.energy
import app.calcounter.ui.inWords
import app.calcounter.ui.theme.Look
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch

/** The settings in groups, so that only what belongs together is on the screen at once. */
enum class SettingsPage(val title: String, @param:DrawableRes val icon: Int) {
    Look("How it looks", R.drawable.ic_palette),
    Meals("Meals and reminders", R.drawable.ic_notifications),
    Adding("Adding food and photos", R.drawable.ic_nutrition),
    Trackers("Water, exercise and weight", R.drawable.ic_monitor_weight),
    Voice("Voice", R.drawable.ic_mic),
    Health("Samsung Health and Google", R.drawable.ic_ecg_heart),
    Backup("Backup", R.drawable.ic_upload),
    About("Updates and about", R.drawable.ic_info),
}

class SettingsNavigation(
    val back: () -> Unit = {}, val page: (SettingsPage) -> Unit = {}, val goals: () -> Unit = {}, val voice: () -> Unit = {}, val problems: () -> Unit = {}, val about: () -> Unit = {},
)

/** @param page one group of settings, or null for the list of them all. */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, page: SettingsPage?, navigation: SettingsNavigation) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshPermissions() }
    var asked by rememberSaveable { mutableStateOf(HealthLink.Meals) }
    val askHealth = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { viewModel.onHealthAnswer(asked) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.remindAboutMainMealsIfAllowed() }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(viewModel::export) }
    val dailyBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(viewModel::backUpDailyTo) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(viewModel::exportCsv) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(viewModel::restore) }
    var confirmRestore by rememberSaveable { mutableStateOf(false) }
    state?.let { current ->
        val actions = SettingsActions(
            change = viewModel::change,
            health = { link, on ->
                if (on) {
                    asked = link
                    askHealth.launch(link.permissions)
                } else {
                    viewModel.change { it.with(link, on = false) }
                }
            },
            remind = { on ->
                if (on) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else viewModel.change { it.remindingFromNowOn(emptySet()) }
            },
            addTile = viewModel::addTile, saveMeal = viewModel::saveMeal, deleteMeal = viewModel::deleteMeal,
            saveClaudeKey = viewModel::saveClaudeKey, removeClaudeKey = viewModel::removeClaudeKey,
            backUpDaily = { on -> if (on) dailyBackup.launch(BACKUP_NAME) else viewModel.stopBackingUp() }, backUpNow = viewModel::backUpNow,
            backup = { backup.launch("CalCounter ${LocalDate.now()}.json") }, restore = { confirmRestore = true }, csv = { csv.launch("CalCounter ${LocalDate.now()}.csv") },
            checkForUpdate = viewModel::checkForUpdate, showUpdate = viewModel::showUpdate, installUpdates = viewModel::installUpdatesByItself,
        )
        if (page == null) SettingsList(current, viewModel::showUpdate, navigation) else SettingsPageContent(page, current, actions, navigation)
    }
    if (confirmRestore) {
        AppDialog(
            "Restore a backup?", "Choose backup", { confirmRestore = false; restore.launch(BACKUP_TYPES) }, { confirmRestore = false },
        ) { Text("Everything in CalCounter now will be replaced by what's in the backup.") }
    }
}

@Composable
fun SettingsList(state: SettingsState, onUpdate: () -> Unit, navigation: SettingsNavigation) = Screen("Settings") {
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.update?.let { update ->
            item { Card { ActionRow("Version ${update.version} is ready", onUpdate, body = "See what's new and install it.", icon = R.drawable.ic_download) } }
        }
        item { Card { ActionRow("Daily goals", navigation.goals, icon = R.drawable.ic_tune, body = state.settings.goalText()) } }
        SettingsPage.entries.groupBy { it < SettingsPage.Health }.values.forEach { pages ->
            item {
                Card {
                    pages.forEachIndexed { index, page ->
                        if (index > 0) RowLine()
                        ActionRow(page.title, { navigation.page(page) }, icon = page.icon, body = state.summary(page))
                    }
                }
            }
        }
    }
}

@Composable
private fun Settings.goalText(): String =
    energy(goalKcal.toDouble()) + if (otherDays.isEmpty()) "" else ", ${energy(otherDaysKcal.toDouble())} on ${otherDays.sorted().map { it.getDisplayName(TextStyle.FULL, Locale.UK) }.inWords()}"

private fun SettingsState.summary(page: SettingsPage): String = when (page) {
    SettingsPage.Look -> listOfNotNull(settings.view.title, settings.theme.words.takeIf { settings.theme != ThemeMode.System }?.lowercase()).joinToString(", ")
    SettingsPage.Meals -> "${meals.size} ${if (meals.size == 1) "meal" else "meals"}, ${if (reminded.isEmpty()) "no reminders" else "${reminded.size} with a reminder"}"
    SettingsPage.Adding -> "Weighed ${if (settings.preferredState == StateKind.Cooked) "after" else "before"} cooking"
    SettingsPage.Trackers -> when (settings.trackers.size) {
        Tracker.entries.size -> "All in the diary"
        0 -> "Not in the diary"
        else -> "Only ${settings.trackers.sorted().map { it.label.lowercase() }.inWords()}"
    }
    SettingsPage.Voice -> "Google, Bixby and the side button"
    SettingsPage.Health -> if (!health.isAvailable) "Not available on this phone" else connected.flatMap { it.shares }.inWords().replaceFirstChar(Char::uppercase).ifEmpty { "Not connected" }
    SettingsPage.Backup -> when {
        settings.backupFile == null -> "Not backed up by itself"
        settings.backupFailed -> "The last one didn't work"
        else -> "Saved ${momentText(settings.lastBackup)}"
    }
    SettingsPage.About -> "Version ${BuildConfig.VERSION_NAME}"
}
