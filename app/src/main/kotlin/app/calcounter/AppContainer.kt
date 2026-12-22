package app.calcounter

import android.content.Context
import app.calcounter.data.Backup
import app.calcounter.data.BodyRepository
import app.calcounter.data.DiaryRepository
import app.calcounter.data.FitFinder
import app.calcounter.data.FoodPredictor
import app.calcounter.data.FoodRepository
import app.calcounter.data.MealReader
import app.calcounter.data.SavedMealRepository
import app.calcounter.data.catalog.FoodCatalog
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.health.HealthConnection
import app.calcounter.data.health.HealthReader
import app.calcounter.data.health.HealthSync
import app.calcounter.data.photo.ClaudeEstimator
import app.calcounter.data.photo.LabelReader
import app.calcounter.data.photo.OnDeviceEstimator
import app.calcounter.data.photo.PhotoEstimator
import app.calcounter.data.photo.PhotoFoods
import app.calcounter.data.remote.OpenFoodFacts
import app.calcounter.data.remote.Updates
import app.calcounter.data.settings.PhotoEngine
import app.calcounter.data.settings.SecretStore
import app.calcounter.data.settings.SettingsStore
import app.calcounter.remind.MealReminders
import app.calcounter.remind.OneTapMeals
import app.calcounter.ui.Messages
import app.calcounter.voice.VoiceLog
import app.calcounter.widget.TodayWidget
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

/** Built by hand: there are few instances, and it keeps the start fast. */
class AppContainer(
    val context: Context,
    val database: DiaryDatabase = DiaryDatabase.create(context),
    val catalog: FoodCatalog = FoodCatalog.fromAssets(context, BuildConfig.VERSION_CODE),
) {
    /** For work that has to finish even when the screen that started it closes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS).build()
    }

    val messages = Messages()
    val settings = SettingsStore(context)
    val secrets by lazy { SecretStore(context) }
    val health = HealthConnection(context)
    val healthSync = HealthSync(context, database, settings, health)
    val healthReader by lazy { HealthReader(context, database, settings, onChanged = { TodayWidget.refresh(context) }, health) }
    val savedMeals = SavedMealRepository(database.savedMeals())
    val foods by lazy { FoodRepository(database, catalog, OpenFoodFacts(http), savedMeals) }
    val mealReader by lazy { MealReader(foods, settings) }
    val voiceLog by lazy { VoiceLog(this) }
    val predictor by lazy { FoodPredictor(database, foods, settings) }
    val whatFits by lazy { FitFinder(database, foods, savedMeals, settings) }
    val diary = DiaryRepository(database, healthSync, onChanged = {
        TodayWidget.refresh(context)
        reminders.removeThoseAboutLoggedMeals()
    })
    val body = BodyRepository(database, healthSync, onChanged = { TodayWidget.refresh(context) })
    val oneTapMeals by lazy { OneTapMeals(this, onExpired = { TodayWidget.refresh(context) }) }
    val reminders by lazy { MealReminders(this) }
    val backup by lazy { Backup(database, settings, context.contentResolver) }
    val labelReader by lazy { LabelReader() }
    val updates by lazy { Updates(http) }
    val photoFoods by lazy { PhotoFoods(mealReader, foods, ::photoEstimator) }

    private suspend fun photoEstimator(): PhotoEstimator = when (settings.current().photoEngine) {
        PhotoEngine.OnDevice -> OnDeviceEstimator()
        PhotoEngine.Claude -> ClaudeEstimator(http, secrets::claudeKeyOrNull) { settings.current().claudeModel.id }
    }
}
