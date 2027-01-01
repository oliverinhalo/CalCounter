package app.calcounter.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import app.calcounter.BuildConfig
import app.calcounter.QuickTile
import app.calcounter.R
import app.calcounter.data.db.MealKind
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.health.HealthLink
import app.calcounter.data.health.isOn
import app.calcounter.data.health.with
import app.calcounter.data.settings.ClaudeModel
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.data.settings.ExtraNutrient
import app.calcounter.data.settings.PhotoEngine
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.ThemeMode
import app.calcounter.data.settings.Tracker
import app.calcounter.domain.StateKind
import app.calcounter.domain.WeightUnit
import app.calcounter.ui.body.ExerciseCountsSwitch
import app.calcounter.ui.components.ActionRow
import app.calcounter.ui.components.AppDialog
import app.calcounter.ui.components.AppField
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.Choice
import app.calcounter.ui.components.ChoiceChip
import app.calcounter.ui.components.FoldedRow
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.Labelled
import app.calcounter.ui.components.Note
import app.calcounter.ui.components.PageGutter
import app.calcounter.ui.components.RowLine
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SectionTitle
import app.calcounter.ui.components.SwitchRow
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.components.ToggleChip
import app.calcounter.ui.components.ValueSlider
import app.calcounter.ui.energy
import app.calcounter.ui.inWords
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.theme.Look
import java.time.LocalTime
import kotlin.math.roundToInt

@Composable
fun SettingsPageContent(page: SettingsPage, state: SettingsState, actions: SettingsActions, navigation: SettingsNavigation) = Screen(page.title, navigation.back) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 28.dp), Arrangement.spacedBy(12.dp)) {
        when (page) {
            SettingsPage.Look -> Look(state.settings, actions.change)
            SettingsPage.Meals -> Meals(state, actions)
            SettingsPage.Adding -> Adding(state, actions)
            SettingsPage.Trackers -> Trackers(state.settings, actions.change)
            SettingsPage.Voice -> Voice(state.settings, actions, navigation.voice)
            SettingsPage.Health -> Health(state, actions.health)
            SettingsPage.Backup -> Backup(state.settings, actions)
            SettingsPage.About -> About(state, actions, navigation)
        }
    }
}

@Composable
private fun Look(settings: Settings, change: ((Settings) -> Settings) -> Unit) {
    PaddedCard { ViewChoice(settings.view) { view -> change { it.copy(view = view) } } }
    Card {
        Padded {
            Labelled("Light or dark") { Choice(ThemeMode.entries.map { it.words }, settings.theme.ordinal) { index -> change { it.copy(theme = ThemeMode.entries[index]) } } }
            Labelled("Show energy in") { Choice(EnergyUnit.entries.map { it.words }, settings.energyUnit.ordinal) { index -> change { it.copy(energyUnit = EnergyUnit.entries[index]) } } }
        }
        RowLine()
        SwitchRow("Use wallpaper colours", settings.wallpaperColours, { on -> change { it.copy(wallpaperColours = on) } }, body = "Matches the app to your phone.")
    }
    PaddedCard {
        Labelled("Also show in the diary", "The day's total, under protein, carbs and fat.") {
            Toggles(ExtraNutrient.entries, settings.extraNutrients, { it.label }) { chosen -> change { it.copy(extraNutrients = chosen) } }
        }
    }
}

internal val ThemeMode.words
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
private fun Meals(state: SettingsState, actions: SettingsActions) {
    var editing by remember { mutableStateOf<MealSlotEntity?>(null) }
    Card {
        state.meals.forEach { meal ->
            ActionRow(meal.name, { editing = meal }, value = clock(meal.minuteOfDay))
            RowLine()
        }
        ActionRow("Add a meal", { editing = MealSlotEntity(name = "", kind = MealKind.Snack, minuteOfDay = 16 * 60) }, icon = R.drawable.ic_add)
    }
    Note("Food goes to the meal nearest the time you add it.", Modifier.padding(horizontal = PageGutter))
    Card {
        val chosen = state.reminded.toSet()
        SwitchRow("Remind me to log", chosen.isNotEmpty(), actions.remind, body = "When a meal isn't in the diary a while after its time.")
        if (chosen.isNotEmpty()) {
            Toggles(state.meals, chosen, { it.name }, Modifier.padding(horizontal = Gutter).padding(bottom = Gutter)) { meals -> actions.change { it.remindingFromNowOn(meals.map(MealSlotEntity::id).toSet()) } }
        }
    }
    editing?.let { slot ->
        MealDialog(
            slot, canDelete = slot.id != 0L && state.meals.size > 1, onDismiss = { editing = null },
            onDelete = { editing = null; actions.deleteMeal(slot) }, onSave = { editing = null; actions.saveMeal(it) },
        )
    }
}

@Composable
private fun Adding(state: SettingsState, actions: SettingsActions) {
    val settings = state.settings
    var enteringKey by rememberSaveable { mutableStateOf(false) }
    Card {
        Padded {
            Labelled("I usually weigh food", "You can switch it for each food.") {
                Choice(listOf("Before cooking", "After cooking"), if (settings.preferredState == StateKind.Cooked) 1 else 0) { index ->
                    actions.change { it.copy(preferredState = if (index == 1) StateKind.Cooked else StateKind.Uncooked) }
                }
            }
        }
        RowLine()
        SwitchRow("Suggest what goes with a food", settings.suggestFoods, { on -> actions.change { it.copy(suggestFoods = on) } }, body = "Learns from your diary, on this phone.")
        RowLine()
        ActionRow("Add a scan button to Quick Settings", { actions.addTile(QuickTile.Scan) }, body = "The panel that you swipe down.")
    }
    SectionTitle("Photo estimates")
    Photos(state, actions) { enteringKey = true }
    if (enteringKey) KeyDialog({ enteringKey = false }) { enteringKey = false; actions.saveClaudeKey(it) }
}

@Composable
private fun Photos(state: SettingsState, actions: SettingsActions, onEnterKey: () -> Unit) = Card {
    val settings = state.settings
    val change = actions.change
    Padded {
        Labelled("Who looks at the photo") {
            Choice(PhotoEngine.entries.map { it.label }, settings.photoEngine.ordinal) { index ->
                if (index == 1 && !state.hasClaudeKey) onEnterKey() else change { it.copy(photoEngine = PhotoEngine.entries[index]) }
            }
            Note(
                if (settings.photoEngine == PhotoEngine.OnDevice) "Free and private. It works best when you say what's in the photo."
                else "More accurate. Photos go to Anthropic, and each one is billed to your own API key.",
            )
        }
    }
    RowLine()
    if (settings.photoEngine == PhotoEngine.Claude) {
        FoldedRow("Which Claude", "${settings.claudeModel.label}, ${settings.claudeModel.note.lowercaseFirst()}.") {
            FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                ClaudeModel.entries.forEach { model -> ChoiceChip(model.label, model == settings.claudeModel, { change { it.copy(claudeModel = model) } }) }
            }
            Note("Anthropic keeps photos sent to some models for up to 30 days.")
        }
        RowLine()
    }
    Padded {
        Labelled("Your dinner plate is ${settings.plateCm} cm across", "It shows how big the food on it is.") {
            ValueSlider(
                settings.plateCm.toFloat(), { value -> change { it.copy(plateCm = value.roundToInt()) } }, 18f..34f, steps = 15,
                modifier = Modifier.semantics { contentDescription = "Plate size"; stateDescription = "${settings.plateCm} centimetres" },
            )
        }
    }
    if (state.hasClaudeKey) {
        RowLine()
        ActionRow("Remove Claude key", actions.removeClaudeKey, icon = R.drawable.ic_key)
    }
}

@Composable
private fun Trackers(settings: Settings, change: ((Settings) -> Settings) -> Unit) {
    PaddedCard {
        Labelled("Track in the diary", "Nothing you logged is lost when you switch one off.") {
            Toggles(Tracker.entries, settings.trackers, { it.label }) { chosen -> change { it.copy(trackers = chosen) } }
        }
        if (Tracker.Weight in settings.trackers) {
            Labelled("Show weight in") { Choice(WeightUnit.entries.map { it.label }, settings.weightUnit.ordinal) { index -> change { it.copy(weightUnit = WeightUnit.entries[index]) } } }
        }
    }
    if (Tracker.Exercise in settings.trackers) Card { ExerciseCountsSwitch(settings, { on -> change { it.copy(exerciseCounts = on) } }) }
}

@Composable
private fun Voice(settings: Settings, actions: SettingsActions, onHelp: () -> Unit) = Card {
    ActionRow("What you can say", onHelp, icon = R.drawable.ic_mic, body = "And how to start it with Google, Bixby or the side button.")
    RowLine()
    ActionRow("Add a microphone to Quick Settings", { actions.addTile(QuickTile.Voice) }, icon = R.drawable.ic_dashboard_customize, body = "The panel that you swipe down.")
    RowLine()
    SwitchRow("Answer out loud", settings.voiceReply, { on -> actions.change { it.copy(voiceReply = on) } }, icon = R.drawable.ic_volume_up, body = "Unless the phone is on silent or vibrate.")
}

internal val SettingsState.connected: List<HealthLink> get() = HealthLink.entries.filter { settings.isOn(it) && it in health.allowed }

@Composable
private fun Health(state: SettingsState, onLink: (HealthLink, Boolean) -> Unit) {
    if (!state.health.isAvailable) {
        PaddedCard { Note("Health Connect isn't available on this phone.") }
        return
    }
    val on = state.connected
    Card {
        HealthLink.entries.forEach { link ->
            if (link != HealthLink.entries.first()) RowLine()
            val (title, body) = link.words
            SwitchRow(title, link in on, { onLink(link, it) }, icon = link.icon, body = body)
        }
    }
    if (on.isEmpty()) {
        Note("Shared through Health Connect, the part of Android where health apps meet.", Modifier.padding(horizontal = PageGutter))
        return
    }
    Card {
        FoldedRow("To see it in Samsung Health", "What to allow there${if (HealthLink.Meals in on) ", and where to log food" else ""}.") {
            Note("Open its Settings, then Health Connect, and allow ${on.map { it.samsungName }.inWords()}.")
            if (HealthLink.Meals in on) Note("Log food in only one of the two apps, or days are counted twice.")
            if (HealthLink.Body in on) Note("Samsung doesn't say that it takes over water, so that may only show in other apps.")
        }
    }
}

private val HealthLink.words: Pair<String, String>
    get() = when (this) {
        HealthLink.Meals -> "Send what I eat" to "Calories and nutrients of each meal."
        HealthLink.Body -> "Share weight and water" to "Sends what you log, and brings in weigh-ins from your scales or watch."
        HealthLink.Exercise -> "Show my workouts here" to "From Samsung Health, your watch and other apps."
    }

internal val HealthLink.shares: List<String>
    get() = when (this) {
        HealthLink.Meals -> listOf("meals")
        HealthLink.Body -> listOf("weight", "water")
        HealthLink.Exercise -> listOf("workouts")
    }

private val HealthLink.samsungName: String
    get() = when (this) {
        HealthLink.Meals -> "nutrition"
        HealthLink.Body -> "weight"
        HealthLink.Exercise -> "exercise"
    }

private val HealthLink.icon: Int
    @DrawableRes get() = when (this) {
        HealthLink.Meals -> R.drawable.ic_ecg_heart
        HealthLink.Body -> R.drawable.ic_monitor_weight
        HealthLink.Exercise -> R.drawable.ic_exercise
    }

@Composable
private fun About(state: SettingsState, actions: SettingsActions, navigation: SettingsNavigation) {
    val settings = state.settings
    Card {
        ActionRow("Check for updates", actions.checkForUpdate, value = BuildConfig.VERSION_NAME, icon = R.drawable.ic_sync)
        RowLine()
        SwitchRow("Look for updates every day", settings.checkUpdates, { on -> actions.change { it.copy(checkUpdates = on, installUpdates = on && it.installUpdates) } }, icon = R.drawable.ic_schedule)
        RowLine()
        SwitchRow(
            "Install updates by itself", settings.installsUpdates && state.canInstallUpdates, actions.installUpdates, icon = R.drawable.ic_download,
            body = if (state.canInstallUpdates) "On Wi-Fi, after you leave the app." else "On Wi-Fi, after you leave the app. Turn this on and allow it once in Android.",
        )
    }
    Card {
        ActionRow("Problem reports", navigation.problems, icon = R.drawable.ic_history, body = "What happened when something went wrong.")
        RowLine()
        ActionRow("Privacy and data sources", navigation.about, icon = R.drawable.ic_info)
    }
}

private fun clock(minute: Int) = clock(LocalTime.of(minute / 60, minute % 60))

@Composable
private fun <T> Toggles(options: List<T>, chosen: Set<T>, name: (T) -> String, modifier: Modifier = Modifier, onChange: (Set<T>) -> Unit) =
    FlowRow(modifier, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        options.forEach { option -> ToggleChip(name(option), option in chosen) { on -> onChange(if (on) chosen + option else chosen - option) } }
    }

@Composable
private fun Padded(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.padding(Gutter), Arrangement.spacedBy(18.dp), content = content)

@Composable
private fun PaddedCard(content: @Composable ColumnScope.() -> Unit) = Card { Padded(content) }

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
