package app.calcounter.ui.settings

import android.database.SQLException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.BuildConfig
import app.calcounter.R
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.health.HealthStatus
import app.calcounter.data.remote.AppUpdate
import app.calcounter.data.settings.ClaudeModel
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.data.settings.ExtraNutrient
import app.calcounter.data.settings.PhotoEngine
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.ThemeMode
import app.calcounter.domain.Amounts
import app.calcounter.domain.StateKind
import app.calcounter.ui.components.ActionRow
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.ValueSlider
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.SectionTitle
import app.calcounter.ui.components.SwitchRow
import app.calcounter.ui.food.Choice
import app.calcounter.widget.TodayWidget
import java.io.IOException
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

data class SettingsState(
    val settings: Settings,
    val meals: List<MealSlotEntity>,
    val health: HealthStatus,
    val hasClaudeKey: Boolean,
    val update: AppUpdate? = null,
)

class SettingsViewModel(private val app: AppContainer) : ViewModel() {
    private val health = MutableStateFlow(HealthStatus.Unavailable)
    private val update = MutableStateFlow<AppUpdate?>(null)
    val healthPermissions = app.healthSync.permissions

    val state: StateFlow<SettingsState?> =
        combine(app.settings.settings, app.diary.observeMeals(), health, app.secrets.hasClaudeKey, update, ::SettingsState)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun change(change: (Settings) -> Settings) {
        viewModelScope.launch { app.settings.update(change) }
    }

    fun refreshHealth() {
        viewModelScope.launch { health.value = app.healthSync.status() }
    }

    /** Switches sync on and offers the last month, so Samsung Health isn't empty before today. */
    fun onHealthPermission(granted: Boolean) {
        viewModelScope.launch {
            health.value = app.healthSync.status()
            if (!granted) {
                app.messages.show("Health Connect needs permission to receive your meals")
                return@launch
            }
            app.settings.update { it.copy(healthSync = true) }
            app.healthSync.syncRecent()
            app.messages.show("Syncing the last 30 days")
        }
    }

    fun setHealthSync(on: Boolean) = change { it.copy(healthSync = on) }

    fun saveMeal(slot: MealSlotEntity) {
        viewModelScope.launch { app.diary.saveMeal(slot) }
    }

    fun deleteMeal(slot: MealSlotEntity) {
        viewModelScope.launch { app.diary.deleteMeal(slot) }
    }

    fun saveClaudeKey(key: String) {
        app.secrets.saveClaudeKey(key)
        change { it.copy(photoEngine = PhotoEngine.Claude) }
    }

    fun removeClaudeKey() {
        app.secrets.clearClaudeKey()
        change { it.copy(photoEngine = PhotoEngine.OnDevice) }
    }

    fun export(uri: Uri) = file("Backup saved") { app.backup.exportTo(uri) }

    fun exportCsv(uri: Uri) = file("Spreadsheet saved") { app.backup.exportCsv(uri) }

    fun restore(uri: Uri) = file("Backup restored") {
        app.backup.importFrom(uri)
        app.healthSync.syncRecent()
        TodayWidget.refresh(app.context)
    }

    private fun file(done: String, work: suspend () -> Unit) {
        app.scope.launch {
            val message = try {
                work()
                done
            } catch (_: IOException) {
                "That file couldn't be opened"
            } catch (_: SecurityException) {
                "That file couldn't be opened"
            } catch (_: IllegalArgumentException) {
                "That isn't a CalCounter backup"
            } catch (_: SQLException) {
                "That backup is damaged. Nothing was changed."
            }
            app.messages.show(message)
        }
    }

    fun checkForUpdate() {
        viewModelScope.launch {
            try {
                update.value = app.updates.check()
                if (update.value == null) app.messages.show("You have the latest version")
            } catch (_: IOException) {
                app.messages.show("Couldn't check for updates. Are you online?")
            } catch (_: SerializationException) {
                app.messages.show("Couldn't check for updates")
            }
        }
    }
}

data class SettingsActions(
    val change: ((Settings) -> Settings) -> Unit = {},
    val healthSync: (Boolean) -> Unit = {},
    val goals: () -> Unit = {},
    val saveMeal: (MealSlotEntity) -> Unit = {},
    val deleteMeal: (MealSlotEntity) -> Unit = {},
    val saveClaudeKey: (String) -> Unit = {},
    val removeClaudeKey: () -> Unit = {},
    val backup: () -> Unit = {},
    val restore: () -> Unit = {},
    val csv: () -> Unit = {},
    val checkForUpdate: () -> Unit = {},
    val about: () -> Unit = {},
)

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onGoals: () -> Unit, onAbout: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshHealth() }
    val askHealth = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        viewModel.onHealthPermission(granted.containsAll(viewModel.healthPermissions))
    }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(viewModel::export) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(viewModel::exportCsv) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(viewModel::restore) }
    var confirmRestore by rememberSaveable { mutableStateOf(false) }
    state?.let { current ->
        SettingsContent(
            current,
            SettingsActions(
                change = viewModel::change,
                healthSync = { on ->
                    if (on) askHealth.launch(viewModel.healthPermissions) else viewModel.setHealthSync(false)
                },
                goals = onGoals, saveMeal = viewModel::saveMeal, deleteMeal = viewModel::deleteMeal,
                saveClaudeKey = viewModel::saveClaudeKey, removeClaudeKey = viewModel::removeClaudeKey,
                backup = { backup.launch("calcounter-${LocalDate.now()}.json") }, restore = { confirmRestore = true },
                csv = { csv.launch("calcounter-${LocalDate.now()}.csv") }, checkForUpdate = viewModel::checkForUpdate, about = onAbout,
            ),
        )
    }
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Restore a backup?", style = MaterialTheme.typography.titleLarge) },
            text = { Text("Everything in CalCounter now will be replaced by what's in the backup.") },
            confirmButton = { TextButton({ confirmRestore = false; restore.launch(arrayOf("application/json", "application/octet-stream")) }) { Text("Choose backup") } },
            dismissButton = { TextButton({ confirmRestore = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun SettingsContent(state: SettingsState, actions: SettingsActions) {
    val settings = state.settings
    val change = actions.change
    val uris = LocalUriHandler.current
    var editing by remember { mutableStateOf<MealSlotEntity?>(null) }
    var enteringKey by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item { Text("Settings", Modifier.padding(horizontal = Gutter, vertical = 14.dp), style = MaterialTheme.typography.titleLarge) }
        state.update?.let { update ->
            item { ActionRow("Version ${update.version} is ready", { uris.openUri(update.url) }, body = "Tap to download it, then open the file to install.", icon = R.drawable.ic_download) }
        }
        item {
            ActionRow(
                "Daily goals", actions.goals, icon = R.drawable.ic_tune,
                body = "${Amounts.wholeNumber(settings.goalKcal.toDouble())} kcal, protein ${settings.goalProtein} g, carbs ${settings.goalCarbs} g, fat ${settings.goalFat} g",
            )
        }

        item { SectionTitle("Samsung Health and Google", Modifier.padding(top = 14.dp)) }
        item {
            when (state.health) {
                HealthStatus.Unavailable -> Text(
                    "Health Connect isn't available on this phone.", Modifier.padding(horizontal = Gutter), color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> SwitchRow(
                    "Share meal totals", settings.healthSync && state.health == HealthStatus.Ready, actions.healthSync,
                    body = "Each meal's energy and nutrients go to Health Connect. In Samsung Health, open Settings, then Health Connect, and allow nutrition so it can read them.",
                )
            }
        }
        if (settings.healthSync && state.health == HealthStatus.Ready) {
            item {
                Text(
                    "Let only one app share nutrition with Health Connect. If you also log food in Samsung Health, days are counted twice.",
                    Modifier.padding(horizontal = Gutter, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item { SectionTitle("Meals", Modifier.padding(top = 14.dp)) { IconAction(R.drawable.ic_add, "Add a meal", { editing = MealSlotEntity(name = "", kind = MealKind.Snack, minuteOfDay = 16 * 60) }) } }
        state.meals.forEach { meal -> item(key = "meal-${meal.id}") { ActionRow(meal.name, { editing = meal }, value = clock(meal.minuteOfDay)) } }

        item { SectionTitle("Adding food", Modifier.padding(top = 14.dp)) }
        item {
            Labelled("I usually weigh food") {
                Choice(listOf("Before cooking", "After cooking"), if (settings.preferredState == StateKind.Cooked) 1 else 0) { index ->
                    change { it.copy(preferredState = if (index == 1) StateKind.Cooked else StateKind.Uncooked) }
                }
            }
        }

        item {
            SwitchRow(
                "Suggest what goes with it", settings.suggestFoods, { on -> change { it.copy(suggestFoods = on) } },
                body = "After each food, shows what you're likely to have with it. Learns from your diary, on this phone.",
            )
        }

        item { SectionTitle("Photo estimates", Modifier.padding(top = 14.dp)) }
        item {
            Labelled("Estimate with") {
                Choice(PhotoEngine.entries.map { it.label }, settings.photoEngine.ordinal) { index ->
                    if (index == 1 && !state.hasClaudeKey) enteringKey = true
                    else change { it.copy(photoEngine = PhotoEngine.entries[index]) }
                }
            }
        }
        item {
            Text(
                if (settings.photoEngine == PhotoEngine.OnDevice) "Free and private. Photos never leave the phone."
                else "More accurate. Photos are sent to Anthropic with your own API key, which is billed for each one. Some models keep requests for up to 30 days.",
                Modifier.padding(horizontal = Gutter, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (settings.photoEngine == PhotoEngine.Claude) {
            item {
                Labelled("Model") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClaudeModel.entries.forEach { model ->
                            FilterChip(model == settings.claudeModel, { change { it.copy(claudeModel = model) } }, { Text(model.label) }, shape = MaterialTheme.shapes.small)
                        }
                    }
                    Text(settings.claudeModel.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (state.hasClaudeKey) item { ActionRow("Remove Claude key", actions.removeClaudeKey) }
        item {
            Labelled("Your dinner plate is ${settings.plateCm} cm across") {
                ValueSlider(
                    settings.plateCm.toFloat(), { value -> change { it.copy(plateCm = value.roundToInt()) } }, 18f..34f, steps = 15,
                    modifier = Modifier.semantics { contentDescription = "Plate size"; stateDescription = "${settings.plateCm} centimetres" },
                )
                Text("Measure it once. It gives the estimate its sense of scale.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item { SectionTitle("Display", Modifier.padding(top = 14.dp)) }
        item { Labelled("Theme") { Choice(ThemeMode.entries.map { it.name }, settings.theme.ordinal) { index -> change { it.copy(theme = ThemeMode.entries[index]) } } } }
        item { Labelled("Energy in") { Choice(EnergyUnit.entries.map { it.label }, settings.energyUnit.ordinal) { index -> change { it.copy(energyUnit = EnergyUnit.entries[index]) } } } }
        item { SwitchRow("Use wallpaper colours", settings.wallpaperColours, { on -> change { it.copy(wallpaperColours = on) } }) }
        item {
            Labelled("Also show each day") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExtraNutrient.entries.forEach { which ->
                        val shown = which in settings.extraNutrients
                        FilterChip(shown, { change { it.copy(extraNutrients = if (shown) it.extraNutrients - which else it.extraNutrients + which) } }, { Text(which.label) }, shape = MaterialTheme.shapes.small)
                    }
                }
            }
        }

        item { SectionTitle("Your data", Modifier.padding(top = 14.dp)) }
        item { ActionRow("Save a backup", actions.backup, icon = R.drawable.ic_upload) }
        item { ActionRow("Restore a backup", actions.restore, icon = R.drawable.ic_download) }
        item { ActionRow("Export diary as a spreadsheet", actions.csv, icon = R.drawable.ic_ios_share) }

        item { SectionTitle("About", Modifier.padding(top = 14.dp)) }
        item { ActionRow("Check for updates", actions.checkForUpdate, value = BuildConfig.VERSION_NAME, icon = R.drawable.ic_sync) }
        item { SwitchRow("Check once a day", settings.checkUpdates, { on -> change { it.copy(checkUpdates = on) } }) }
        item { ActionRow("Privacy and data sources", actions.about, icon = R.drawable.ic_info) }
    }

    editing?.let { slot ->
        MealDialog(
            slot, canDelete = slot.id != 0L && state.meals.size > 1, onDismiss = { editing = null },
            onDelete = { editing = null; actions.deleteMeal(slot) }, onSave = { editing = null; actions.saveMeal(it) },
        )
    }
    if (enteringKey) KeyDialog({ enteringKey = false }) { enteringKey = false; actions.saveClaudeKey(it) }
}

private fun clock(minute: Int) = "%02d:%02d".format(minute / 60, minute % 60)

@Composable
private fun Labelled(label: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MealDialog(slot: MealSlotEntity, canDelete: Boolean, onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (MealSlotEntity) -> Unit) {
    var name by rememberSaveable { mutableStateOf(slot.name) }
    val time = rememberTimePickerState(slot.minuteOfDay / 60, slot.minuteOfDay % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (slot.id == 0L) "New meal" else "Edit meal", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
                Text("Usual time")
                TimeInput(time)
                if (canDelete) TextButton(onDelete) { Text("Delete meal and move its food", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton({
                val minute = time.hour * 60 + time.minute
                onSave(slot.copy(name = name.trim(), minuteOfDay = minute, kind = if (slot.id == 0L) kindAt(minute) else slot.kind))
            }, enabled = name.isNotBlank()) { Text("Save meal") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** Health Connect only knows four kinds of meal, so a new one takes the kind that suits its time. */
private fun kindAt(minute: Int): MealKind = when (minute) {
    in 5 * 60 until 10 * 60 -> MealKind.Breakfast
    in 12 * 60 until 14 * 60 + 30 -> MealKind.Lunch
    in 17 * 60 + 30 until 21 * 60 -> MealKind.Dinner
    else -> MealKind.Snack
}

@Composable
private fun KeyDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    // Not saveable on purpose: a key must not end up in the system's saved state.
    var key by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your Claude API key", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Create one at platform.claude.com. It's encrypted on this phone and only ever sent to Anthropic.")
                OutlinedTextField(
                    key, { key = it }, Modifier.fillMaxWidth(), label = { Text("API key") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
        },
        confirmButton = { TextButton({ onSave(key) }, enabled = key.trim().startsWith("sk-ant-")) { Text("Save key") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
