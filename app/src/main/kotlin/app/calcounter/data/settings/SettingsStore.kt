package app.calcounter.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.calcounter.domain.Goals
import app.calcounter.domain.StateKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

enum class ThemeMode { System, Light, Dark }

/** The whole kitchen, or just names and numbers. */
enum class ViewStyle(val label: String) { Full("Full"), Minimal("Minimal") }

enum class EnergyUnit(val label: String) { Kcal("kcal"), Kj("kJ") }

/** Extra nutrients that can be shown under the day's macros. */
enum class ExtraNutrient(val label: String) { Fibre("Fibre"), Sugar("Sugars"), Saturates("Saturates"), Salt("Salt") }

enum class PhotoEngine(val label: String) { OnDevice("On this phone"), Claude("Claude") }

/** Models offered for photo estimates, most accurate first. */
enum class ClaudeModel(val id: String, val label: String, val note: String) {
    Opus("claude-opus-5-6", "Opus 5.6", "Most accurate"),
    Sonnet("claude-sonnet-5-6", "Sonnet 5.6", "Half the price"),
    Haiku("claude-haiku-5-5", "Haiku 5.5", "Cheapest and quickest"),
}

@Serializable
data class Settings(
    val setupDone: Boolean = false,
    val goalKcal: Int = Goals.Default.kcal,
    val goalProtein: Int = Goals.Default.protein,
    val goalCarbs: Int = Goals.Default.carbs,
    val goalFat: Int = Goals.Default.fat,
    val energyUnit: EnergyUnit = EnergyUnit.Kcal,
    val theme: ThemeMode = ThemeMode.System,
    val view: ViewStyle = ViewStyle.Full,
    val wallpaperColours: Boolean = false,
    val showRemaining: Boolean = true,
    val extraNutrients: Set<ExtraNutrient> = setOf(ExtraNutrient.Fibre),
    /** Which state is preselected for a food that hasn't been logged before. */
    val preferredState: StateKind = StateKind.Uncooked,
    /** Predict what goes with the food just added. */
    val suggestFoods: Boolean = true,
    val photoEngine: PhotoEngine = PhotoEngine.OnDevice,
    val claudeModel: ClaudeModel = ClaudeModel.Opus,
    val plateCm: Int = 27,
    val healthSync: Boolean = false,
    val checkUpdates: Boolean = true,
    val lastUpdateCheck: Long = 0,
) {
    val goals: Goals get() = Goals(goalKcal, goalProtein, goalCarbs, goalFat)

    fun withGoals(goals: Goals) =
        copy(goalKcal = goals.kcal, goalProtein = goals.protein, goalCarbs = goals.carbs, goalFat = goals.fat)
}

private val Context.settingsFile: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class SettingsStore(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.settingsFile)

    val settings: Flow<Settings> = store.data.map(::read)

    suspend fun current(): Settings = settings.first()

    suspend fun update(change: (Settings) -> Settings) {
        store.edit { preferences -> write(preferences, change(read(preferences))) }
    }

    private fun read(p: Preferences): Settings {
        val d = Settings()
        return Settings(
            setupDone = p[SETUP] ?: d.setupDone,
            goalKcal = p[KCAL] ?: d.goalKcal,
            goalProtein = p[PROTEIN] ?: d.goalProtein,
            goalCarbs = p[CARBS] ?: d.goalCarbs,
            goalFat = p[FAT] ?: d.goalFat,
            energyUnit = enumOf(p[ENERGY], d.energyUnit),
            theme = enumOf(p[THEME], d.theme),
            view = enumOf(p[VIEW], d.view),
            wallpaperColours = p[WALLPAPER] ?: d.wallpaperColours,
            showRemaining = p[REMAINING] ?: d.showRemaining,
            extraNutrients = p[EXTRAS]?.mapNotNull { name -> ExtraNutrient.entries.find { it.name == name } }?.toSet() ?: d.extraNutrients,
            preferredState = enumOf(p[STATE], d.preferredState),
            suggestFoods = p[SUGGEST] ?: d.suggestFoods,
            photoEngine = enumOf(p[ENGINE], d.photoEngine),
            claudeModel = enumOf(p[MODEL], d.claudeModel),
            plateCm = p[PLATE] ?: d.plateCm,
            healthSync = p[HEALTH] ?: d.healthSync,
            checkUpdates = p[UPDATES] ?: d.checkUpdates,
            lastUpdateCheck = p[LAST_UPDATE] ?: d.lastUpdateCheck,
        )
    }

    private fun write(p: MutablePreferences, s: Settings) {
        p[SETUP] = s.setupDone
        p[KCAL] = s.goalKcal
        p[PROTEIN] = s.goalProtein
        p[CARBS] = s.goalCarbs
        p[FAT] = s.goalFat
        p[ENERGY] = s.energyUnit.name
        p[THEME] = s.theme.name
        p[VIEW] = s.view.name
        p[WALLPAPER] = s.wallpaperColours
        p[REMAINING] = s.showRemaining
        p[EXTRAS] = s.extraNutrients.map { it.name }.toSet()
        p[STATE] = s.preferredState.name
        p[SUGGEST] = s.suggestFoods
        p[ENGINE] = s.photoEngine.name
        p[MODEL] = s.claudeModel.name
        p[PLATE] = s.plateCm
        p[HEALTH] = s.healthSync
        p[UPDATES] = s.checkUpdates
        p[LAST_UPDATE] = s.lastUpdateCheck
    }

    private inline fun <reified T : Enum<T>> enumOf(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default

    private companion object {
        val SETUP = booleanPreferencesKey("setup_done")
        val KCAL = intPreferencesKey("goal_kcal")
        val PROTEIN = intPreferencesKey("goal_protein")
        val CARBS = intPreferencesKey("goal_carbs")
        val FAT = intPreferencesKey("goal_fat")
        val ENERGY = stringPreferencesKey("energy_unit")
        val THEME = stringPreferencesKey("theme")
        val VIEW = stringPreferencesKey("view")
        val WALLPAPER = booleanPreferencesKey("wallpaper_colours")
        val REMAINING = booleanPreferencesKey("show_remaining")
        val EXTRAS = stringSetPreferencesKey("extra_nutrients")
        val STATE = stringPreferencesKey("preferred_state")
        val SUGGEST = booleanPreferencesKey("suggest_foods")
        val ENGINE = stringPreferencesKey("photo_engine")
        val MODEL = stringPreferencesKey("claude_model")
        val PLATE = intPreferencesKey("plate_cm")
        val HEALTH = booleanPreferencesKey("health_sync")
        val UPDATES = booleanPreferencesKey("check_updates")
        val LAST_UPDATE = longPreferencesKey("last_update_check")
    }
}
