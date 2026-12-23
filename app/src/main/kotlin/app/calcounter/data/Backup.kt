package app.calcounter.data

import android.content.ContentResolver
import android.net.Uri
import app.calcounter.data.db.CalibrationEntity
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.ExerciseEntity
import app.calcounter.data.db.FavouriteEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.db.OwnFoodEntity
import app.calcounter.data.db.SavedMealEntity
import app.calcounter.data.db.SavedMealItemEntity
import app.calcounter.data.db.SuggestionEntity
import app.calcounter.data.db.WaterEntity
import app.calcounter.data.db.WeighInEntity
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.SettingsStore
import app.calcounter.domain.Amounts
import app.calcounter.domain.Cooking
import app.calcounter.domain.Measure
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class Backup(private val database: DiaryDatabase, private val settings: SettingsStore, private val resolver: ContentResolver) {
    @Serializable
    internal data class Contents(
        val format: Int = FORMAT,
        val settings: Settings,
        val mealSlots: List<MealSlotEntity>,
        val diary: List<DiaryEntryEntity>,
        val ownFoods: List<OwnFoodEntity>,
        val calibrations: List<CalibrationEntity>,
        val favourites: List<FavouriteEntity>,
        val savedMeals: List<SavedMealEntity>,
        val savedMealItems: List<SavedMealItemEntity>,
        val suggestions: List<SuggestionEntity> = emptyList(),
        val weighIns: List<WeighInEntity> = emptyList(),
        val water: List<WaterEntity> = emptyList(),
        val exercise: List<ExerciseEntity> = emptyList(),
    )

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    /** @throws IOException when the file can't be written. */
    suspend fun exportTo(uri: Uri) = write(uri, export())

    internal suspend fun export(): String {
        val dao = database.backup()
        return json.encodeToString(
            Contents(
                settings = settings.current(), mealSlots = dao.mealSlots(), diary = dao.diary(), ownFoods = dao.ownFoods(),
                calibrations = dao.calibrations(), favourites = dao.favourites(), savedMeals = dao.savedMeals(), savedMealItems = dao.savedMealItems(),
                suggestions = dao.suggestions(), weighIns = dao.weighIns(), water = dao.water(), exercise = dao.exercise(),
            ),
        )
    }

    /**
     * @throws IOException when the file can't be read.
     * @throws IllegalArgumentException when it isn't a CalCounter backup.
     */
    suspend fun replaceEverythingFrom(uri: Uri) {
        import(withContext(Dispatchers.IO) { open { openInputStream(uri) }.use { it.readBytes().decodeToString() } })
    }

    internal suspend fun import(text: String) {
        val contents = json.decodeFromString<Contents>(text)
        require(contents.format <= FORMAT) { "Made by a newer version of CalCounter" }
        require(contents.mealSlots.isNotEmpty()) { "No meals in backup" }
        with(contents) {
            database.backup().replaceAll(mealSlots, diary, ownFoods, calibrations, favourites, savedMeals, savedMealItems, suggestions, weighIns, water, exercise)
        }
        settings.update { current -> contents.settings.withWhatOnlyFits(current) }
    }

    suspend fun exportSpreadsheet(uri: Uri) {
        val meals = database.mealSlots().all().associate { it.id to it.name }
        val rows = database.backup().diary().sortedWith(compareBy({ it.date }, { it.loggedAt }))
        write(uri, csv(rows, meals))
    }

    private suspend fun write(uri: Uri, text: String) = withContext(Dispatchers.IO) {
        open { openOutputStream(uri, "wt") }.use { it.write(text.toByteArray()) }
    }

    /** Files belong to other apps, such as Google Drive. Whatever goes wrong inside those arrives here as a runtime exception. */
    private fun <T : Any> open(file: ContentResolver.() -> T?): T = try {
        resolver.file()
    } catch (e: RuntimeException) {
        throw IOException("The app that keeps the file refused", e)
    } ?: throw IOException("The app that keeps the file has stopped")

    companion object {
        private const val FORMAT = 1

        internal fun csv(rows: List<DiaryEntryEntity>, meals: Map<Long, String>): String = buildString {
            appendLine("Date,Meal,Food,Brand,Weighed as,Grams,kcal,Protein g,Carbs g,Fat g,Fibre g,Sugars g,Saturates g,Salt g,Cooked,Counted as")
            rows.forEach { e ->
                val n = e.nutrients
                val numbers = listOf(e.knownGrams, n.kcal, n.protein, n.carbs, n.fat, n.fibre, n.sugar, n.saturates, n.salt)
                val cells = listOf(LocalDate.ofEpochDay(e.date).toString(), meals[e.mealId].orEmpty(), e.name, e.brand.orEmpty(), e.stateLabel.orEmpty())
                    .map(::quoted) + numbers.map { value -> value?.let { (Math.round(it * 100) / 100.0).toString() }.orEmpty() }
                val count = if (e.isQuick || e.measureId in setOf(Measure.GRAMS, Measure.MILLILITRES)) "" else "${Amounts.format(e.quantity)} × ${e.measureLabel}"
                appendLine((cells + quoted(e.cooking?.toPlan()?.cooking?.let(::describe).orEmpty()) + quoted(count)).joinToString(","))
            }
        }

        private fun describe(cooking: Cooking): String = listOfNotNull(
            cooking.method?.label, "Splash of water".takeIf { cooking.splash }, *cooking.additions.map { "${it.name} ${Amounts.format(it.grams)} g" }.toTypedArray(),
        ).joinToString("; ")

        private fun quoted(text: String): String {
            val wouldRunAsFormula = text.firstOrNull() in setOf('=', '+', '-', '@')
            val harmless = if (wouldRunAsFormula) "'$text" else text
            return "\"" + harmless.replace("\"", "\"\"") + "\""
        }
    }
}
