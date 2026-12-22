package app.calcounter.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.calcounter.domain.Activity
import app.calcounter.domain.Goals
import app.calcounter.domain.Pace
import app.calcounter.domain.Sex
import app.calcounter.domain.StateKind
import app.calcounter.domain.WeightUnit
import java.time.DayOfWeek
import java.time.LocalDate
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

/** What the diary keeps besides food. */
enum class Tracker(val label: String) { Water("Water"), Exercise("Exercise"), Weight("Weight") }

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
    /** Days of the week with an energy goal of their own, such as the weekend. */
    val otherDays: Set<DayOfWeek> = emptySet(),
    val otherDaysKcal: Int = Goals.Default.kcal,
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
    /** The meals to send a reminder about while nothing is logged for them. */
    val remindAbout: Set<Long> = emptySet(),
    /** Reminders have been seen to up to this moment. */
    val remindedUntil: Long = 0,
    /** Say aloud what was added by voice. */
    val voiceReply: Boolean = true,
    val photoEngine: PhotoEngine = PhotoEngine.OnDevice,
    val claudeModel: ClaudeModel = ClaudeModel.Opus,
    val plateCm: Int = 27,
    val trackers: Set<Tracker> = Tracker.entries.toSet(),
    val waterGoalMl: Int = 2000,
    /** What one tap adds. */
    val glassMl: Int = 250,
    val weightUnit: WeightUnit = WeightUnit.Kilograms,
    val goalWeightKg: Double? = null,
    /** Exercise makes room for more food that day. Off at first, because a goal that includes activity already counts it. */
    val exerciseCounts: Boolean = false,
    /** What the goal was last worked out from, to save typing it again. */
    val sex: Sex? = null,
    val birthYear: Int? = null,
    val heightCm: Double? = null,
    val activity: Activity = Activity.Light,
    val pace: Pace = Pace.Maintain,
    /** Share meals with Health Connect. */
    val healthSync: Boolean = false,
    /** Share weight and water, and take over weigh-ins from other apps. */
    val healthBody: Boolean = false,
    /** Take over exercise from other apps. */
    val healthExercise: Boolean = false,
    val lastHealthRead: Long = 0,
    val checkUpdates: Boolean = true,
    val lastUpdateCheck: Long = 0,
) {
    val goals: Goals get() = Goals(goalKcal, goalProtein, goalCarbs, goalFat)

    fun goalsOn(day: LocalDate): Goals = if (day.dayOfWeek in otherDays) goals.withEnergy(otherDaysKcal) else goals

    /** What there is to eat on a day, with room for the exercise if that is wanted. */
    fun goalKcalOn(day: LocalDate, exerciseKcal: Double): Double = goalsOn(day).kcal + if (exerciseCounts) exerciseKcal else 0.0

    /** Reminders start with what comes next, not with what has been missed today. */
    fun remindingAbout(meals: Set<Long>) = copy(remindAbout = meals, remindedUntil = System.currentTimeMillis())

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
            otherDays = p[OTHER_DAYS]?.mapNotNull { name -> DayOfWeek.entries.find { it.name == name } }?.toSet() ?: d.otherDays,
            otherDaysKcal = p[OTHER_DAYS_KCAL] ?: d.otherDaysKcal,
            energyUnit = enumOf(p[ENERGY], d.energyUnit),
            theme = enumOf(p[THEME], d.theme),
            view = enumOf(p[VIEW], d.view),
            wallpaperColours = p[WALLPAPER] ?: d.wallpaperColours,
            showRemaining = p[REMAINING] ?: d.showRemaining,
            extraNutrients = p[EXTRAS]?.mapNotNull { name -> ExtraNutrient.entries.find { it.name == name } }?.toSet() ?: d.extraNutrients,
            preferredState = enumOf(p[STATE], d.preferredState),
            suggestFoods = p[SUGGEST] ?: d.suggestFoods,
            remindAbout = p[REMIND]?.mapNotNull { it.toLongOrNull() }?.toSet() ?: d.remindAbout,
            remindedUntil = p[REMINDED] ?: d.remindedUntil,
            photoEngine = enumOf(p[ENGINE], d.photoEngine),
            claudeModel = enumOf(p[MODEL], d.claudeModel),
            plateCm = p[PLATE] ?: d.plateCm,
            trackers = p[TRACKERS]?.mapNotNull { name -> Tracker.entries.find { it.name == name } }?.toSet() ?: d.trackers,
            waterGoalMl = p[WATER_GOAL] ?: d.waterGoalMl,
            glassMl = p[GLASS] ?: d.glassMl,
            weightUnit = enumOf(p[WEIGHT_UNIT], d.weightUnit),
            goalWeightKg = p[GOAL_WEIGHT],
            exerciseCounts = p[EXERCISE_COUNTS] ?: d.exerciseCounts,
            sex = Sex.entries.find { it.name == p[SEX] },
            birthYear = p[BIRTH_YEAR],
            heightCm = p[HEIGHT],
            activity = enumOf(p[ACTIVITY], d.activity),
            pace = enumOf(p[PACE], d.pace),
            healthSync = p[HEALTH] ?: d.healthSync,
            healthBody = p[HEALTH_BODY] ?: d.healthBody,
            healthExercise = p[HEALTH_EXERCISE] ?: d.healthExercise,
            lastHealthRead = p[LAST_HEALTH_READ] ?: d.lastHealthRead,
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
        p[OTHER_DAYS] = s.otherDays.map { it.name }.toSet()
        p[OTHER_DAYS_KCAL] = s.otherDaysKcal
        p[ENERGY] = s.energyUnit.name
        p[THEME] = s.theme.name
        p[VIEW] = s.view.name
        p[WALLPAPER] = s.wallpaperColours
        p[REMAINING] = s.showRemaining
        p[EXTRAS] = s.extraNutrients.map { it.name }.toSet()
        p[STATE] = s.preferredState.name
        p[SUGGEST] = s.suggestFoods
        p[REMIND] = s.remindAbout.map { it.toString() }.toSet()
        p[REMINDED] = s.remindedUntil
        p[ENGINE] = s.photoEngine.name
        p[MODEL] = s.claudeModel.name
        p[PLATE] = s.plateCm
        p[TRACKERS] = s.trackers.map { it.name }.toSet()
        p[WATER_GOAL] = s.waterGoalMl
        p[GLASS] = s.glassMl
        p[WEIGHT_UNIT] = s.weightUnit.name
        p.setOrRemove(GOAL_WEIGHT, s.goalWeightKg)
        p[EXERCISE_COUNTS] = s.exerciseCounts
        p.setOrRemove(SEX, s.sex?.name)
        p.setOrRemove(BIRTH_YEAR, s.birthYear)
        p.setOrRemove(HEIGHT, s.heightCm)
        p[ACTIVITY] = s.activity.name
        p[PACE] = s.pace.name
        p[HEALTH] = s.healthSync
        p[HEALTH_BODY] = s.healthBody
        p[HEALTH_EXERCISE] = s.healthExercise
        p[LAST_HEALTH_READ] = s.lastHealthRead
        p[UPDATES] = s.checkUpdates
        p[LAST_UPDATE] = s.lastUpdateCheck
    }

    private fun <T : Any> MutablePreferences.setOrRemove(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else this[key] = value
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
        val REMIND = stringSetPreferencesKey("remind_about")
        val REMINDED = longPreferencesKey("reminded_until")
        val ENGINE = stringPreferencesKey("photo_engine")
        val MODEL = stringPreferencesKey("claude_model")
        val PLATE = intPreferencesKey("plate_cm")
        val OTHER_DAYS = stringSetPreferencesKey("other_days")
        val OTHER_DAYS_KCAL = intPreferencesKey("other_days_kcal")
        val TRACKERS = stringSetPreferencesKey("trackers")
        val WATER_GOAL = intPreferencesKey("water_goal_ml")
        val GLASS = intPreferencesKey("glass_ml")
        val WEIGHT_UNIT = stringPreferencesKey("weight_unit")
        val GOAL_WEIGHT = doublePreferencesKey("goal_weight_kg")
        val EXERCISE_COUNTS = booleanPreferencesKey("exercise_counts")
        val SEX = stringPreferencesKey("sex")
        val BIRTH_YEAR = intPreferencesKey("birth_year")
        val HEIGHT = doublePreferencesKey("height_cm")
        val ACTIVITY = stringPreferencesKey("activity")
        val PACE = stringPreferencesKey("pace")
        val HEALTH = booleanPreferencesKey("health_sync")
        val HEALTH_BODY = booleanPreferencesKey("health_body")
        val HEALTH_EXERCISE = booleanPreferencesKey("health_exercise")
        val LAST_HEALTH_READ = longPreferencesKey("last_health_read")
        val UPDATES = booleanPreferencesKey("check_updates")
        val LAST_UPDATE = longPreferencesKey("last_update_check")
    }
}
