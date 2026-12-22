package app.calcounter.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.BuildConfig
import app.calcounter.QuickTile
import app.calcounter.R
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.health.HealthLink
import app.calcounter.data.health.HealthState
import app.calcounter.data.health.isOn
import app.calcounter.data.health.with
import app.calcounter.data.remote.AppUpdate
import app.calcounter.data.settings.ClaudeModel
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.data.settings.ExtraNutrient
import app.calcounter.data.settings.PhotoEngine
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.ThemeMode
import app.calcounter.data.settings.Tracker
import app.calcounter.domain.StateKind
import app.calcounter.domain.WeightUnit
import app.calcounter.ui.components.ActionRow
import app.calcounter.ui.components.AppDialog
import app.calcounter.ui.components.AppField
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.Choice
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.Labelled
import app.calcounter.ui.components.Note
import app.calcounter.ui.components.RowLine
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SectionTitle
import app.calcounter.ui.components.SwitchRow
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.components.ToggleChip
import app.calcounter.ui.components.ValueSlider
import app.calcounter.ui.energy
import app.calcounter.ui.inWords
import app.calcounter.ui.theme.Look
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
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
    val goals: () -> Unit = {},
    val voice: () -> Unit = {},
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
    val problems: () -> Unit = {},
    val about: () -> Unit = {},
)

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onGoals: () -> Unit, onVoice: () -> Unit, onProblems: () -> Unit, onAbout: () -> Unit) {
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
        SettingsContent(
            current,
            SettingsActions(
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
                addTile = viewModel::addTile, goals = onGoals, voice = onVoice, saveMeal = viewModel::saveMeal, deleteMeal = viewModel::deleteMeal,
                saveClaudeKey = viewModel::saveClaudeKey, removeClaudeKey = viewModel::removeClaudeKey,
                backUpDaily = { on -> if (on) dailyBackup.launch(BACKUP_NAME) else viewModel.stopBackingUp() }, backUpNow = viewModel::backUpNow,
                backup = { backup.launch("CalCounter ${LocalDate.now()}.json") }, restore = { confirmRestore = true }, csv = { csv.launch("CalCounter ${LocalDate.now()}.csv") },
                checkForUpdate = viewModel::checkForUpdate, showUpdate = viewModel::showUpdate, installUpdates = viewModel::installUpdatesByItself, problems = onProblems, about = onAbout,
            ),
        )
    }
    if (confirmRestore) {
        AppDialog(
            "Restore a backup?", "Choose backup", { confirmRestore = false; restore.launch(BACKUP_TYPES) }, { confirmRestore = false },
        ) { Text("Everything in CalCounter now will be replaced by what's in the backup.") }
    }
}

@Composable
fun SettingsContent(state: SettingsState, actions: SettingsActions) {
    var editing by remember { mutableStateOf<MealSlotEntity?>(null) }
    var enteringKey by rememberSaveable { mutableStateOf(false) }
    val settings = state.settings
    Screen("Settings") {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp)) {
            state.update?.let { update ->
                item { UpdateCard(update, actions.showUpdate) }
            }
            item {
                Card {
                    ActionRow(
                        "Daily goals", actions.goals, icon = R.drawable.ic_tune,
                        body = "${energy(settings.goalKcal.toDouble())}, protein ${settings.goalProtein} g, carbs ${settings.goalCarbs} g, fat ${settings.goalFat} g" + settings.otherDaysText(),
                    )
                }
            }
            section("How it looks") { Look(settings, actions.change) }
            section("Water, exercise and weight") { Trackers(settings, actions.change) }
            section("Samsung Health and Google") { Health(state, actions.health) }
            item {
                SectionTitle("Meals", SectionGap) { IconAction(R.drawable.ic_add, "Add a meal", { editing = MealSlotEntity(name = "", kind = MealKind.Snack, minuteOfDay = 16 * 60) }) }
                Card {
                    SectionNote("Food goes to the meal nearest the time you add it. Tap a meal to change its name or time.")
                    state.meals.forEachIndexed { index, meal ->
                        if (index > 0) RowLine()
                        ActionRow(meal.name, { editing = meal }, value = clock(meal.minuteOfDay))
                    }
                    RowLine()
                    Reminders(state, actions)
                }
            }
            section("Adding food") { Adding(settings, actions) }
            section("Voice") {
                ActionRow("Your diary by voice", actions.voice, icon = R.drawable.ic_mic, body = "What you can say, and how to start it with Google, Bixby or the side button.")
                RowLine()
                ActionRow("Microphone for Quick Settings", { actions.addTile(QuickTile.Voice) }, icon = R.drawable.ic_dashboard_customize, body = "Adds Cal Add to the panel that you swipe down, to speak from any screen.")
                RowLine()
                SwitchRow("Answer out loud", settings.voiceReply, { on -> actions.change { it.copy(voiceReply = on) } }, icon = R.drawable.ic_volume_up, body = "Reads the answer to you, unless the phone is on silent or vibrate.")
            }
            section("Photo estimates") { Photos(state, actions) { enteringKey = true } }
            section("Your data") { BackupSection(settings, actions) }
            section("About") {
                ActionRow("Check for updates", actions.checkForUpdate, value = BuildConfig.VERSION_NAME, icon = R.drawable.ic_sync)
                RowLine()
                SwitchRow("Look for updates every day", settings.checkUpdates, { on -> actions.change { it.copy(checkUpdates = on, installUpdates = on && it.installUpdates) } }, icon = R.drawable.ic_schedule, body = "Tells you when a new version is ready.")
                RowLine()
                SwitchRow(
                    "Install updates by itself", settings.installUpdates && state.canInstallUpdates, actions.installUpdates, icon = R.drawable.ic_download,
                    body = "On Wi-Fi, while you aren't using the app. Android asks you to allow this once.",
                )
                RowLine()
                ActionRow("Problem reports", actions.problems, icon = R.drawable.ic_history, body = "When something goes wrong, what happened is written down here. You choose whether to share it.")
                RowLine()
                ActionRow("Privacy and data sources", actions.about, icon = R.drawable.ic_info)
            }
        }
    }
    editing?.let { slot ->
        MealDialog(
            slot, canDelete = slot.id != 0L && state.meals.size > 1, onDismiss = { editing = null },
            onDelete = { editing = null; actions.deleteMeal(slot) }, onSave = { editing = null; actions.saveMeal(it) },
        )
    }
    if (enteringKey) KeyDialog({ enteringKey = false }) { enteringKey = false; actions.saveClaudeKey(it) }
}

private val SectionGap = Modifier.padding(top = 8.dp)

private fun LazyListScope.section(title: String, content: @Composable ColumnScope.() -> Unit) = item(key = title) {
    SectionTitle(title, SectionGap)
    Card(content = content)
}

@Composable
private fun UpdateCard(update: AppUpdate, onShow: () -> Unit) {
    Card { ActionRow("Version ${update.version} is ready", onShow, body = "Tap to see what's new and to install it.", icon = R.drawable.ic_download) }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun Look(settings: Settings, change: ((Settings) -> Settings) -> Unit) {
    Padded {
        ViewChoice(settings.view) { view -> change { it.copy(view = view) } }
        Labelled("Light or dark") { Choice(ThemeMode.entries.map { it.words }, settings.theme.ordinal) { index -> change { it.copy(theme = ThemeMode.entries[index]) } } }
        Labelled("Show energy in") { Choice(EnergyUnit.entries.map { it.words }, settings.energyUnit.ordinal) { index -> change { it.copy(energyUnit = EnergyUnit.entries[index]) } } }
        Labelled("Also show in the diary", "The day's total of each, under protein, carbs and fat.") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExtraNutrient.entries.forEach { which ->
                    ToggleChip(which.label, which in settings.extraNutrients) { shown -> change { it.copy(extraNutrients = if (shown) it.extraNutrients + which else it.extraNutrients - which) } }
                }
            }
        }
    }
    RowLine()
    SwitchRow("Use wallpaper colours", settings.wallpaperColours, { on -> change { it.copy(wallpaperColours = on) } }, icon = R.drawable.ic_palette, body = "Colours the app to match your phone.")
}

private val ThemeMode.words
    get() = when (this) {
        ThemeMode.System -> "Like my phone"
        ThemeMode.Light -> "Light"
        ThemeMode.Dark -> "Dark"
    }

private val EnergyUnit.words
    get() = when (this) {
        EnergyUnit.Kcal -> "Calories (kcal)"
        EnergyUnit.Kj -> "Kilojoules (kJ)"
    }

@Composable
private fun ColumnScope.Trackers(settings: Settings, change: ((Settings) -> Settings) -> Unit) {
    Padded {
        Labelled("Track in the diary", "Switch off what you don't need. Nothing you logged is lost.") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Tracker.entries.forEach { which ->
                    ToggleChip(which.label, which in settings.trackers) { kept -> change { it.copy(trackers = if (kept) it.trackers + which else it.trackers - which) } }
                }
            }
        }
        if (Tracker.Weight in settings.trackers) {
            Labelled("Show weight in") { Choice(WeightUnit.entries.map { it.label }, settings.weightUnit.ordinal) { index -> change { it.copy(weightUnit = WeightUnit.entries[index]) } } }
        }
    }
    if (Tracker.Exercise in settings.trackers) {
        RowLine()
        SwitchRow(
            "Add exercise to my goal", settings.exerciseCounts, { on -> change { it.copy(exerciseCounts = on) } }, icon = R.drawable.ic_exercise,
            body = "Burn ${energy(300.0)} and you can eat ${energy(300.0)} more that day. Leave this off if your goal already counts how active you are.",
        )
    }
}

@Composable
private fun ColumnScope.Health(state: SettingsState, onLink: (HealthLink, Boolean) -> Unit) {
    if (!state.health.isAvailable) {
        Note("Health Connect isn't available on this phone.", Modifier.padding(Gutter))
        return
    }
    SectionNote("These go through Health Connect, the part of Android where health apps share what they know.")
    val on = HealthLink.entries.filter { state.settings.isOn(it) && it in state.health.allowed }
    HealthLink.entries.forEach { link ->
        if (link != HealthLink.entries.first()) RowLine()
        val (title, body) = link.words
        SwitchRow(title, link in on, { onLink(link, it) }, icon = link.icon, body = body)
    }
    if (on.isNotEmpty()) {
        val names = on.map { when (it) { HealthLink.Meals -> "nutrition"; HealthLink.Body -> "weight"; HealthLink.Exercise -> "exercise" } }
        Note(
            "In Samsung Health, open Settings, then Health Connect, and allow ${names.inWords()}." +
                (if (HealthLink.Meals in on) " Don't log food in both apps, or days are counted twice." else "") +
                (if (HealthLink.Body in on) " Samsung doesn't say that it takes over water, so that may only show in other apps." else ""),
            Modifier.padding(horizontal = Gutter).padding(bottom = 14.dp),
        )
    }
}

private val HealthLink.words: Pair<String, String>
    get() = when (this) {
        HealthLink.Meals -> "Send what I eat" to "The calories and nutrients of each meal, for other health apps to show."
        HealthLink.Body -> "Share weight and water" to "Sends what you log here, and brings in weigh-ins from your scales or watch."
        HealthLink.Exercise -> "Show my workouts here" to "Brings them into the diary from Samsung Health, your watch and other apps."
    }

private val HealthLink.icon: Int
    @DrawableRes get() = when (this) {
        HealthLink.Meals -> R.drawable.ic_ecg_heart
        HealthLink.Body -> R.drawable.ic_monitor_weight
        HealthLink.Exercise -> R.drawable.ic_exercise
    }

@Composable
private fun ColumnScope.Reminders(state: SettingsState, actions: SettingsActions) {
    val chosen = state.reminded.map { it.id }.toSet()
    SwitchRow(
        "Remind me to log", chosen.isNotEmpty(), actions.remind, icon = R.drawable.ic_notifications,
        body = "If a meal isn't in the diary a while after its usual time. You can add your usual one right from the reminder.",
    )
    if (chosen.isEmpty()) return
    FlowRow(Modifier.padding(horizontal = Gutter).padding(bottom = Gutter), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        state.meals.forEach { meal ->
            ToggleChip(meal.name, meal.id in chosen) { on -> actions.change { it.remindingFromNowOn(if (on) chosen + meal.id else chosen - meal.id) } }
        }
    }
}

@Composable
private fun ColumnScope.Adding(settings: Settings, actions: SettingsActions) {
    val change = actions.change
    Padded {
        Labelled("I usually weigh food", "New foods start with this. You can switch it for each one.") {
            Choice(listOf("Before cooking", "After cooking"), if (settings.preferredState == StateKind.Cooked) 1 else 0) { index ->
                change { it.copy(preferredState = if (index == 1) StateKind.Cooked else StateKind.Uncooked) }
            }
        }
    }
    RowLine()
    SwitchRow(
        "Suggest what goes with a food", settings.suggestFoods, { on -> change { it.copy(suggestFoods = on) } }, icon = R.drawable.ic_nutrition,
        body = "After each food, shows what you're likely to have with it. Learns from your diary, on this phone.",
    )
    RowLine()
    ActionRow("Scan button for Quick Settings", { actions.addTile(QuickTile.Scan) }, icon = R.drawable.ic_dashboard_customize, body = "Adds it to the panel that you swipe down, to scan from any screen.")
}

@Composable
private fun ColumnScope.Photos(state: SettingsState, actions: SettingsActions, onEnterKey: () -> Unit) {
    val settings = state.settings
    val change = actions.change
    Padded {
        Labelled("Who looks at the photo") {
            Choice(PhotoEngine.entries.map { it.label }, settings.photoEngine.ordinal) { index ->
                if (index == 1 && !state.hasClaudeKey) onEnterKey() else change { it.copy(photoEngine = PhotoEngine.entries[index]) }
            }
            Note(
                if (settings.photoEngine == PhotoEngine.OnDevice) "Free and private: photos never leave the phone. It works best when you say what's in the photo."
                else "More accurate, even if you don't name the foods. Photos are sent to Anthropic with your own API key, which is billed for each one. Some models keep requests for up to 30 days.",
            )
        }
        if (settings.photoEngine == PhotoEngine.Claude) {
            Labelled("Which Claude") {
                FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                    ClaudeModel.entries.forEach { model -> ChoiceChip(model.label, model == settings.claudeModel, { change { it.copy(claudeModel = model) } }) }
                }
                Note(settings.claudeModel.note)
            }
        }
        Labelled("Your dinner plate is ${settings.plateCm} cm across") {
            ValueSlider(
                settings.plateCm.toFloat(), { value -> change { it.copy(plateCm = value.roundToInt()) } }, 18f..34f, steps = 15,
                modifier = Modifier.semantics { contentDescription = "Plate size"; stateDescription = "${settings.plateCm} centimetres" },
            )
            Note("Measure it once. The plate in a photo shows how big the food on it is.")
        }
    }
    if (state.hasClaudeKey) {
        RowLine()
        ActionRow("Remove Claude key", actions.removeClaudeKey, icon = R.drawable.ic_key, body = "Photos are then looked at by this phone again.")
    }
}

private fun clock(minute: Int) = clock(LocalTime.of(minute / 60, minute % 60))

@Composable
private fun Padded(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.padding(Gutter), Arrangement.spacedBy(18.dp), content = content)

@Composable
private fun SectionNote(text: String) = Note(text, Modifier.padding(horizontal = Gutter).padding(top = 14.dp, bottom = 4.dp))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MealDialog(slot: MealSlotEntity, canDelete: Boolean, onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (MealSlotEntity) -> Unit) {
    var name by rememberSaveable { mutableStateOf(slot.name) }
    val time = rememberTimePickerState(slot.minuteOfDay / 60, slot.minuteOfDay % 60, is24Hour = true)
    val save = {
        val minute = time.hour * 60 + time.minute
        onSave(slot.copy(name = name.trim(), minuteOfDay = minute, kind = if (slot.id == 0L) kindAt(minute) else slot.kind))
    }
    AppDialog(if (slot.id == 0L) "New meal" else "Edit meal", "Save meal", save, onDismiss, enabled = name.isNotBlank()) {
        AppField(name, { name = it }, "Name", Modifier.fillMaxWidth())
        Text("Usual time")
        TimeInput(time)
        if (canDelete) TextAction("Delete meal and move its food", onDelete, colour = MaterialTheme.colorScheme.error)
    }
}

/** Health Connect only knows four kinds of meal, so a new one takes the kind that suits its time. */
private fun kindAt(minute: Int): MealKind = when (minute) {
    in 5 * 60 until 10 * 60 -> MealKind.Breakfast
    in 12 * 60 until 14 * 60 + 30 -> MealKind.Lunch
    in 17 * 60 + 30 until 21 * 60 -> MealKind.Dinner
    else -> MealKind.Snack
}

private val claudeKey = Regex("sk-ant-[A-Za-z0-9_-]+")

@Composable
private fun KeyDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    // Not saveable, because a key must not end up in the system's saved state.
    var key by remember { mutableStateOf("") }
    AppDialog("Your Claude API key", "Save key", { onSave(key) }, onDismiss, enabled = claudeKey.matches(key.trim())) {
        Text("Create one at platform.claude.com. It's encrypted on this phone and only ever sent to Anthropic.")
        AppField(key, { key = it }, "API key", Modifier.fillMaxWidth(), secret = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done))
    }
}

@Composable
private fun Settings.otherDaysText(): String =
    if (otherDays.isEmpty()) "" else ". ${energy(otherDaysKcal.toDouble())} on ${otherDays.sorted().map { it.getDisplayName(TextStyle.FULL, Locale.UK) }.inWords()}"
