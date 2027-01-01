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
import app.calcounter.data.settings.Settings
import app.calcounter.domain.Exercise
import app.calcounter.domain.SaidWorkout
import app.calcounter.domain.WeightUnit
import app.calcounter.ui.add.kcal
import app.calcounter.ui.amountText
import app.calcounter.ui.inWords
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
     * Use this when the user asks CalCounter, "Cal Add" or "cal add" to add, log or track food. The app looks up the foods, weights and calories itself. It also repeats meals, such as "my usual breakfast" or "the same lunch as yesterday", and takes foods out again, such as "remove the banana from breakfast".
     *
     * @param foods The foods in the user's own words, with everything that was said about amounts, sizes, how it was cooked, the meal and the day. For example "250 gram sirloin steak in frying pan with a large plate of chips" or "two eggs for yesterday's breakfast".
     * @param isConfirmed Whether the user has agreed to what an earlier reply said the foods were taken to be. False at first.
     * @return Whether it was logged, and what to tell the user.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun logFood(foods: String, isConfirmed: Boolean): FoodLogReply {
        require(foods.isNotBlank()) { "There are no foods in the request" }
        return withContext(Dispatchers.Default) { reply(foods, isConfirmed) }
    }

    private suspend fun reply(foods: String, isConfirmed: Boolean): FoodLogReply {
        val settings = app.settings.current()
        suspend fun nothing(message: String) = FoodLogReply(false, message, 0.0, app.whatFits.kcalLeft(LocalDate.now()))
        return when (val heard = app.voiceLog.understand(listOf(foods))) {
            null -> nothing("CalCounter found no food in “$foods”.")
            is Heard -> logFood(heard, isConfirmed, settings)
            is Asked -> {
                val change = heard.change
                when {
                    change is Change.Workout && change.needsMinutes -> nothing("Nothing is logged yet. How long was it?")
                    heard.isSafeUnasked || isConfirmed -> app.voiceLog.make(change).let { FoodLogReply(true, it.spoken(settings), (it as? LoggedFood)?.kcal ?: 0.0, it.kcalLeft) }
                    else -> nothing(listOfNotNull("Nothing is logged yet.", "CalCounter took it to be ${change.asWords(settings)}.", change.worthKnowingFirst(settings), "Is that right?").joinToString(" "))
                }
            }
            is DaySoFar -> nothing(heard.spoken(settings))
            is ToRemove -> nothing("${app.voiceLog.remove(heard).takenBack(settings)}.")
            is NotThere -> nothing("${heard.title()}. ${heard.reason()}")
            Understood.UndoLast -> nothing(undoLast())
            Understood.SaidByMistake -> nothing("Nothing was changed.")
        }
    }

    private suspend fun logFood(heard: Heard, isConfirmed: Boolean, settings: Settings): FoodLogReply {
        val unknown = heard.items.filterIsInstance<ReadItem.Unknown>().map { "“${it.said.name}”" }
        if (!heard.isSafeUnasked && (!isConfirmed || unknown.isNotEmpty())) {
            val known = heard.items.mapNotNull { it.asLine(settings.energyUnit) }
            val message = listOfNotNull(
                "Nothing is logged yet.", "CalCounter took it to be ${known.inWords()}.".takeIf { known.isNotEmpty() }, "It didn't find ${unknown.inWords()}.".takeIf { unknown.isNotEmpty() },
                if (unknown.isEmpty()) "Is that right?" else "Say it another way, or leave it out.",
            )
            return FoodLogReply(false, message.joinToString(" "), heard.items.sumOf { it.kcal }, app.whatFits.kcalLeft(heard.day))
        }
        val logged = app.voiceLog.log(heard.items, heard.meal, heard.day)
        return FoodLogReply(true, logged.spoken(settings), logged.kcal, logged.kcalLeft)
    }

    /**
     * Adds water the user drank today to their CalCounter diary. Other drinks go through logFood.
     *
     * @param millilitres How much water it was. A glass is 250, a pint 568.
     * @return What to tell the user.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun logWater(millilitres: Int): String {
        require(millilitres in 1..MOST_ML) { "The amount has to be between 1 and $MOST_ML millilitres" }
        return make(Change.Water(millilitres, LocalDate.now()))
    }

    /**
     * Logs what the user weighs today in their CalCounter diary.
     *
     * @param kilograms The user's body weight, converted when they said it in pounds or stones.
     * @return What to tell the user.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun logWeight(kilograms: Double): String {
        val possible = WeightUnit.KG_OF_A_GROWN_PERSON
        require(kilograms in possible) { "The weight has to be between ${possible.start} and ${possible.endInclusive} kilograms" }
        val today = LocalDate.now()
        return make(Change.Weight(kilograms, today, app.body.observeDay(today).first().latestWeight))
    }

    /**
     * Logs exercise the user did today in their CalCounter diary and works out what it burned.
     *
     * @param exercise The kind of exercise in a word or two, such as "running", "weights" or "brisk walk".
     * @param minutes How long it took. Ask the user when they didn't say.
     * @return What to tell the user.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun logExercise(exercise: String, minutes: Int): String {
        require(minutes in 1..MINUTES_PER_DAY) { "The time has to be between 1 and $MINUTES_PER_DAY minutes" }
        val today = LocalDate.now()
        return make(Change.Workout(SaidWorkout.kind(exercise) ?: Exercise.Other, minutes, saidKcal = null, today, app.body.observeDay(today).first().latestWeight?.kg))
    }

    private suspend fun make(change: Change): String = withContext(Dispatchers.Default) { app.voiceLog.make(change).spoken(app.settings.current()) }

    /** Not to be called inside withContext, where the exception can get lost on its way out. */
    private inline fun require(isRight: Boolean, message: () -> String) {
        if (!isRight) throw AppFunctionInvalidArgumentException(message())
    }

    /**
     * Takes whatever was last logged with these functions out of the CalCounter diary again.
     *
     * @return What to tell the user.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun undoLast(): String = withContext(Dispatchers.Default) { "${app.voiceLog.undoLast().takenBack(app.settings.current())}." }

    /**
     * Tells how many calories the user has left today, and what they have eaten.
     *
     * @return The day so far, from the CalCounter diary.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getToday(): DaySummary = withContext(Dispatchers.Default) {
        val today = LocalDate.now()
        val day = app.voiceLog.soFar(today)
        DaySummary(day.kcalLeft, day.eaten.kcal, day.eaten.protein, app.diary.observeDay(today).first().map { "${it.name}, ${it.amountText()}" })
    }

    private companion object {
        const val MOST_ML = 5_000
        const val MINUTES_PER_DAY = 1_440
    }
}
