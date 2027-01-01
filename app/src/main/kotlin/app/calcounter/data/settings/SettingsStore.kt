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
import app.calcounter.domain.Tare
import app.calcounter.domain.WeightUnit
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectIndexed
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class ThemeMode { System, Light, Dark }

enum class ViewStyle { Full, Minimal }

enum class EnergyUnit(val label: String) { Kcal("kcal"), Kj("kJ") }

enum class ExtraNutrient(val label: String) { Fibre("Fibre"), Sugar("Sugars"), Saturates("Saturates"), Salt("Salt") }

enum class Tracker(val label: String) { Water("Water"), Exercise("Exercise"), Weight("Weight") }

enum class PhotoEngine(val label: String) { OnDevice("This phone"), Claude("Claude, online") }

enum class ClaudeModel(val id: String, val label: String, val note: String) {
    Opus("claude-opus-5-6", "Opus 5.6", "Most accurate"),
    Sonnet("claude-sonnet-5-6", "Sonnet 5.6", "Half the price"),
    Haiku("claude-haiku-5-5", "Haiku 5.5", "Cheapest and quickest"),
}

/** What somebody aimed for up to and including the day [until], so that a new goal doesn't judge the days before it. */
@Serializable
data class EarlierGoal(val until: Long, val kcal: Int, val protein: Int, val carbs: Int, val fat: Int, val otherDays: Set<DayOfWeek>, val otherDaysKcal: Int) {
    fun on(day: LocalDate): Goals = Goals(kcal, protein, carbs, fat).let { if (day.dayOfWeek in otherDays) it.withEnergy(otherDaysKcal) else it }
}

@Serializable
data class Settings(
    val setupDone: Boolean = false,
    val goalKcal: Int = Goals.UkReferenceIntake.kcal,
    val goalProtein: Int = Goals.UkReferenceIntake.protein,
    val goalCarbs: Int = Goals.UkReferenceIntake.carbs,
    val goalFat: Int = Goals.UkReferenceIntake.fat,
    /** Days with a goal of their own, [otherDaysKcal], such as the weekend. */
    val otherDays: Set<DayOfWeek> = emptySet(),
    val otherDaysKcal: Int = Goals.UkReferenceIntake.kcal,
    /** The oldest one first. */
    val earlierGoals: List<EarlierGoal> = emptyList(),
    /** False for a goal that was typed in, which is left alone. Null for one from before 1.15, when that wasn't kept. */
    val goalWorkedOut: Boolean? = null,
    /** The day a goal was last chosen or kept. */
    val goalDecidedOn: Long = 0,
    /** Offered instead of the goal, and turned down. */
    val refusedGoalKcal: Int? = null,
    val energyUnit: EnergyUnit = EnergyUnit.Kcal,
    val theme: ThemeMode = ThemeMode.System,
    val view: ViewStyle = ViewStyle.Full,
    val wallpaperColours: Boolean = false,
    val showRemaining: Boolean = true,
    val extraNutrients: Set<ExtraNutrient> = emptySet(),
    /** For food that hasn't been logged before. */
    val preferredState: StateKind = StateKind.Uncooked,
    val suggestFoods: Boolean = true,
    val remindAbout: Set<Long> = emptySet(),
    val remindedUntil: Long = 0,
    val voiceReply: Boolean = true,
    val photoEngine: PhotoEngine = PhotoEngine.OnDevice,
    val claudeModel: ClaudeModel = ClaudeModel.Opus,
    val plateCm: Int = 27,
    /** What food was weighed in, with the one used last first. */
    val tares: List<Tare> = emptyList(),
    val trackers: Set<Tracker> = Tracker.entries.toSet(),
    val waterGoalMl: Int = 2000,
    val glassMl: Int = 250,
    val weightUnit: WeightUnit = WeightUnit.Kilograms,
    val goalWeightKg: Double? = null,
    /** Off at first, because a goal that includes activity already counts exercise. */
    val exerciseCounts: Boolean = false,
    /** The goal was worked out with exercise in it, so [exerciseCounts] would count it twice. */
    val goalIncludesExercise: Boolean = false,
    /** From here to [pace]: what the goal was last worked out from. */
    val sex: Sex? = null,
    val birthYear: Int? = null,
    val heightCm: Double? = null,
    val activity: Activity = Activity.Light,
    val pace: Pace = Pace.Maintain,
    /** Whether each [app.calcounter.data.health.HealthLink] is on: meals, body and exercise. */
    val healthSync: Boolean = false,
    val healthBody: Boolean = false,
    val healthExercise: Boolean = false,
    val lastHealthRead: Long = 0,
    val checkUpdates: Boolean = true,
    val lastUpdateCheck: Long = 0,
    val installUpdates: Boolean = true,
    /** The version that Android was last asked to install. Still being offered that one means that it didn't work. */
    val triedToInstall: String? = null,
    /** The version that was last opened, to say so once after an update. */
    val openedVersion: String? = null,
    /** The address of the file that [app.calcounter.data.AutoBackup] keeps up to date. */
    val backupFile: String? = null,
    val lastBackup: Long = 0,
    val backupFailed: Boolean = false,
) {
    val goals: Goals get() = Goals(goalKcal, goalProtein, goalCarbs, goalFat)

    val installsUpdates: Boolean get() = installUpdates && checkUpdates

    fun goalsOn(day: LocalDate): Goals = (earlierGoals.firstOrNull { day.toEpochDay() <= it.until } ?: goalUntil(day.toEpochDay())).on(day)

    private fun goalUntil(day: Long) = EarlierGoal(day, goalKcal, goalProtein, goalCarbs, goalFat, otherDays, otherDaysKcal)

    /** The goal was worked out from the answers below, so it can be worked out again when something has changed. */
    val goalFollowsAnswers: Boolean get() = goalWorkedOut ?: (heightCm != null || goalIncludesExercise)

    /** Until 1.13.1 the form opened with [Activity.Light] already chosen. */
    val activityWasGuessed: Boolean get() = goalWorkedOut == null && activity == Activity.Light

    /** @param change gives the new goal, which counts from [today] on. */
    fun withNewGoal(today: LocalDate, change: Settings.() -> Settings): Settings {
        val changed = change().copy(goalDecidedOn = today.toEpochDay(), refusedGoalKcal = null)
        val yesterday = today.toEpochDay() - 1
        val isKept = earlierGoals.any { it.until >= yesterday }
        return if (!setupDone || isKept || goalUntil(yesterday) == changed.goalUntil(yesterday)) changed else changed.copy(earlierGoals = earlierGoals + goalUntil(yesterday))
    }

    fun workedOut(goals: Goals, activity: Activity, pace: Pace, isMeasured: Boolean) = withGoals(goals).copy(
        activity = activity, pace = pace, goalWorkedOut = true, goalIncludesExercise = !exerciseCounts && (isMeasured || activity >= Activity.Moderate),
    )

    fun withGoalOf(other: Settings) = withGoals(other.goals).copy(
        otherDays = other.otherDays, otherDaysKcal = other.otherDaysKcal, earlierGoals = other.earlierGoals, activity = other.activity, pace = other.pace,
        goalWorkedOut = other.goalWorkedOut, goalIncludesExercise = other.goalIncludesExercise, goalDecidedOn = other.goalDecidedOn, refusedGoalKcal = other.refusedGoalKcal,
    )

    fun goalKcalOn(day: LocalDate, exerciseKcal: Double): Double = goalsOn(day).kcal + if (exerciseCounts) exerciseKcal else 0.0

    fun remindingFromNowOn(meals: Set<Long>) = copy(remindAbout = meals, remindedUntil = System.currentTimeMillis())

    /** For settings out of a backup: permissions, and the file it is kept in, don't come along to another phone. */
    fun withWhatOnlyFits(thisPhone: Settings) = copy(
        healthSync = thisPhone.healthSync, healthBody = thisPhone.healthBody, healthExercise = thisPhone.healthExercise, lastHealthRead = 0,
        installUpdates = thisPhone.installUpdates, triedToInstall = thisPhone.triedToInstall, openedVersion = thisPhone.openedVersion,
        backupFile = thisPhone.backupFile, lastBackup = thisPhone.lastBackup, backupFailed = thisPhone.backupFailed,
    )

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
        store.edit { preferences ->
            val changed = change(read(preferences))
            stored.forEach { it.write(changed, preferences) }
        }
    }

    /** Acts on a switch now, and again whenever it's changed. One that was off all along needs no turning off. */
    suspend fun follow(isOn: (Settings) -> Boolean, turnOn: () -> Unit, turnOff: () -> Unit) =
        settings.map(isOn).distinctUntilChanged().collectIndexed { index, on -> if (on) turnOn() else if (index > 0) turnOff() }

    private fun read(preferences: Preferences): Settings = stored.fold(Settings()) { settings, one -> one.read(preferences, settings) }

    private class Stored<T : Any>(private val key: Preferences.Key<T>, private val get: (Settings) -> T?, private val set: Settings.(T) -> Settings) {
        fun read(from: Preferences, into: Settings): Settings = from[key]?.let { into.set(it) } ?: into

        fun write(from: Settings, into: MutablePreferences) {
            val value = get(from)
            if (value == null) into.remove(key) else into[key] = value
        }
    }

    private companion object {
        val stored: List<Stored<*>> = listOf(
            Stored(booleanPreferencesKey("setup_done"), { it.setupDone }) { copy(setupDone = it) },
            Stored(intPreferencesKey("goal_kcal"), { it.goalKcal }) { copy(goalKcal = it) },
            Stored(intPreferencesKey("goal_protein"), { it.goalProtein }) { copy(goalProtein = it) },
            Stored(intPreferencesKey("goal_carbs"), { it.goalCarbs }) { copy(goalCarbs = it) },
            Stored(intPreferencesKey("goal_fat"), { it.goalFat }) { copy(goalFat = it) },
            choices("other_days", { it.otherDays }) { copy(otherDays = it) },
            Stored(intPreferencesKey("other_days_kcal"), { it.otherDaysKcal }) { copy(otherDaysKcal = it) },
            Stored(stringPreferencesKey("earlier_goals"), { s -> s.earlierGoals.takeIf { it.isNotEmpty() }?.let { Json.encodeToString(it) } }) { copy(earlierGoals = Json.decodeFromString(it)) },
            Stored(booleanPreferencesKey("goal_worked_out"), { it.goalWorkedOut }) { copy(goalWorkedOut = it) },
            Stored(longPreferencesKey("goal_decided_on"), { it.goalDecidedOn }) { copy(goalDecidedOn = it) },
            Stored(intPreferencesKey("refused_goal_kcal"), { it.refusedGoalKcal }) { copy(refusedGoalKcal = it) },
            choice("energy_unit", { it.energyUnit }) { copy(energyUnit = it) },
            choice("theme", { it.theme }) { copy(theme = it) },
            choice("view", { it.view }) { copy(view = it) },
            Stored(booleanPreferencesKey("wallpaper_colours"), { it.wallpaperColours }) { copy(wallpaperColours = it) },
            Stored(booleanPreferencesKey("show_remaining"), { it.showRemaining }) { copy(showRemaining = it) },
            choices("extra_nutrients", { it.extraNutrients }) { copy(extraNutrients = it) },
            choice("preferred_state", { it.preferredState }) { copy(preferredState = it) },
            Stored(booleanPreferencesKey("suggest_foods"), { it.suggestFoods }) { copy(suggestFoods = it) },
            Stored(stringSetPreferencesKey("remind_about"), { s -> s.remindAbout.map(Long::toString).toSet() }) { ids -> copy(remindAbout = ids.mapNotNull(String::toLongOrNull).toSet()) },
            Stored(longPreferencesKey("reminded_until"), { it.remindedUntil }) { copy(remindedUntil = it) },
            Stored(booleanPreferencesKey("voice_reply"), { it.voiceReply }) { copy(voiceReply = it) },
            choice("photo_engine", { it.photoEngine }) { copy(photoEngine = it) },
            choice("claude_model", { it.claudeModel }) { copy(claudeModel = it) },
            Stored(intPreferencesKey("plate_cm"), { it.plateCm }) { copy(plateCm = it) },
            Stored(stringPreferencesKey("tares"), { s -> s.tares.takeIf { it.isNotEmpty() }?.let { Json.encodeToString(it) } }) { copy(tares = Json.decodeFromString(it)) },
            choices("trackers", { it.trackers }) { copy(trackers = it) },
            Stored(intPreferencesKey("water_goal_ml"), { it.waterGoalMl }) { copy(waterGoalMl = it) },
            Stored(intPreferencesKey("glass_ml"), { it.glassMl }) { copy(glassMl = it) },
            choice("weight_unit", { it.weightUnit }) { copy(weightUnit = it) },
            Stored(doublePreferencesKey("goal_weight_kg"), { it.goalWeightKg }) { copy(goalWeightKg = it) },
            Stored(booleanPreferencesKey("exercise_counts"), { it.exerciseCounts }) { copy(exerciseCounts = it) },
            Stored(booleanPreferencesKey("goal_includes_exercise"), { it.goalIncludesExercise }) { copy(goalIncludesExercise = it) },
            choice("sex", { it.sex }) { copy(sex = it) },
            Stored(intPreferencesKey("birth_year"), { it.birthYear }) { copy(birthYear = it) },
            Stored(doublePreferencesKey("height_cm"), { it.heightCm }) { copy(heightCm = it) },
            choice("activity", { it.activity }) { copy(activity = it) },
            choice("pace", { it.pace }) { copy(pace = it) },
            Stored(booleanPreferencesKey("health_sync"), { it.healthSync }) { copy(healthSync = it) },
            Stored(booleanPreferencesKey("health_body"), { it.healthBody }) { copy(healthBody = it) },
            Stored(booleanPreferencesKey("health_exercise"), { it.healthExercise }) { copy(healthExercise = it) },
            Stored(longPreferencesKey("last_health_read"), { it.lastHealthRead }) { copy(lastHealthRead = it) },
            Stored(booleanPreferencesKey("check_updates"), { it.checkUpdates }) { copy(checkUpdates = it) },
            Stored(longPreferencesKey("last_update_check"), { it.lastUpdateCheck }) { copy(lastUpdateCheck = it) },
            // Until 1.46.0 this was "install_updates", which was off unless somebody had found it, and is stored as off on every phone.
            Stored(booleanPreferencesKey("updates_by_themselves"), { it.installUpdates }) { copy(installUpdates = it) },
            Stored(stringPreferencesKey("tried_to_install"), { it.triedToInstall }) { copy(triedToInstall = it) },
            Stored(stringPreferencesKey("opened_version"), { it.openedVersion }) { copy(openedVersion = it) },
            Stored(stringPreferencesKey("backup_file"), { it.backupFile }) { copy(backupFile = it) },
            Stored(longPreferencesKey("last_backup"), { it.lastBackup }) { copy(lastBackup = it) },
            Stored(booleanPreferencesKey("backup_failed"), { it.backupFailed }) { copy(backupFailed = it) },
        )

        inline fun <reified E : Enum<E>> choice(name: String, noinline get: (Settings) -> E?, noinline set: Settings.(E) -> Settings) =
            Stored(stringPreferencesKey(name), { get(it)?.name }) { saved -> enumValues<E>().find { it.name == saved }?.let { set(it) } ?: this }

        inline fun <reified E : Enum<E>> choices(name: String, noinline get: (Settings) -> Set<E>, noinline set: Settings.(Set<E>) -> Settings) =
            Stored(stringSetPreferencesKey(name), { settings -> get(settings).map { it.name }.toSet() }) { saved -> set(enumValues<E>().filter { it.name in saved }.toSet()) }
    }
}
