package app.calcounter.voice

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import app.calcounter.CalCounterApp
import app.calcounter.data.ReadItem
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.ui.add.kcal
import app.calcounter.ui.amountText
import app.calcounter.ui.inWords
import app.calcounter.ui.text
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** What became of the food that was to be logged. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class FoodLogReply(
    /** Whether the food is in the diary now. */
    val isLogged: Boolean,
    /** What to tell the user. When nothing was logged, it says what the food was taken to be or what wasn't understood. */
    val message: String,
    /** The energy of the food, in kcal. */
    val kcal: Double,
    /** The energy left for that day, in kcal. Less than zero when the user is over their goal. */
    val kcalLeft: Double,
)

/** The user's day in the food diary. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class DaySummary(
    /** The energy left for today, in kcal. Less than zero when the user is over their goal. */
    val kcalLeft: Double,
    /** The energy eaten today, in kcal. */
    val kcalEaten: Double,
    /** The protein eaten today, in grams. */
    val proteinGrams: Double,
    /** The foods in today's diary with their amounts, oldest first. */
    val foods: List<String>,
)

/**
 * The diary for assistants, which describe these functions to their language model.
 *
 * The comments on the functions are part of the app: the assistant decides by them when to call which.
 */
@RequiresApi(Build.VERSION_CODES.BAKLAVA)
@AppFunctionServiceEntryPoint(serviceName = "DiaryFunctionService", appFunctionXmlFileName = "diary_functions")
abstract class BaseDiaryFunctionService : AppFunctionService() {
    private val app get() = (application as CalCounterApp).container

    /**
     * Adds what the user ate or drank to their CalCounter food diary and counts its calories.
     *
     * Use this when the user asks CalCounter, "Cal Add" or "cal add" to add, log or track food. The app looks up the foods, weights and calories itself.
     *
     * @param foods The foods in the user's own words, with everything that was said about amounts, sizes, how it was cooked, the meal and the day. For example "250 gram sirloin steak in frying pan with a large plate of chips" or "two eggs for yesterday's breakfast".
     * @param isConfirmed Whether the user has agreed to what an earlier reply said the foods were taken to be. False at first.
     * @return Whether it was logged, and what to tell the user.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun logFood(foods: String, isConfirmed: Boolean): FoodLogReply = withContext(Dispatchers.Default) {
        if (foods.isBlank()) throw AppFunctionInvalidArgumentException("There are no foods in the request")
        val unit = app.settings.current().energyUnit
        val heard = app.voiceLog.understand(listOf(foods)) ?: return@withContext FoodLogReply(false, "CalCounter found no food in “$foods”.", 0.0, app.whatFits.left(LocalDate.now()))
        val unknown = heard.items.filterIsInstance<ReadItem.Unknown>().map { "“${it.said.name}”" }
        if (!heard.isSure && (!isConfirmed || unknown.isNotEmpty())) {
            val known = heard.items.mapNotNull { it.inWords() }
            val message = listOfNotNull(
                "Nothing is logged yet.", "CalCounter took it to be ${known.inWords()}.".takeIf { known.isNotEmpty() }, "It didn't find ${unknown.inWords()}.".takeIf { unknown.isNotEmpty() },
                if (unknown.isEmpty()) "Is that right?" else "Say it another way, or leave it out.",
            )
            return@withContext FoodLogReply(false, message.joinToString(" "), heard.items.sumOf { it.kcal }, app.whatFits.left(heard.day))
        }
        val logged = app.voiceLog.log(heard.items, heard.meal, heard.day)
        FoodLogReply(true, logged.inWords(unit), logged.kcal, logged.left)
    }

    /**
     * Takes the food that was last added with logFood out of the CalCounter diary again.
     *
     * @return What to tell the user.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun undoLastFood(): String = withContext(Dispatchers.Default) {
        val logged = app.voiceLog.undoLast() ?: return@withContext "There is nothing to take back."
        "Took ${logged.entries.map { it.name }.inWords()} out of the diary again."
    }

    /**
     * Tells how many calories the user has left today, and what they have eaten.
     *
     * @return The day so far, from the CalCounter diary.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getToday(): DaySummary = withContext(Dispatchers.Default) {
        val today = LocalDate.now()
        val entries = app.diary.observeDay(today).first()
        DaySummary(app.whatFits.left(today), entries.sumOf { it.nutrients.kcal }, entries.sumOf { it.nutrients.protein }, entries.map { "${it.name}, ${it.amountText()}" })
    }
}

private fun ReadItem.inWords(): String? = when (this) {
    is ReadItem.Found -> "${portion.food.name}, ${portion.amountText()}"
    is ReadItem.Calories -> "$name, ${EnergyUnit.Kcal.text(kcal)}"
    is ReadItem.Unknown -> null
}
