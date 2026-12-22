package app.calcounter.remind

import app.calcounter.AppContainer
import app.calcounter.data.MealOffer
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.ui.TargetWriter
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** @property ids of the new diary entries, to take them back. */
data class LoggedMeal(val meal: MealSlotEntity, val offer: MealOffer, val day: LocalDate, val ids: List<Long>)

/** Logs the meal on offer without opening the app, from a reminder or the widget. */
class OneTapMeals(private val app: AppContainer, private val onExpired: suspend () -> Unit) {
    private val turn = Mutex()
    private val lastLogged = MutableStateFlow<LoggedMeal?>(null)

    /** What was just logged, for as long as it's worth offering to undo it. */
    val last: StateFlow<LoggedMeal?> = lastLogged.asStateFlow()

    /** @return null when there is nothing to log, or when the meal has been logged in the meantime, such as by a second tap. */
    suspend fun log(mealId: Long, day: LocalDate): LoggedMeal? = turn.withLock {
        val meal = app.diary.meals().find { it.id == mealId } ?: return null
        if (app.diary.observeDay(day).first().any { it.mealId == mealId }) return null
        val offer = app.diary.offer(mealId, day) ?: return null
        LoggedMeal(meal, offer, day, TargetWriter(app).log(offer.entries, day, meal)).also(::remember)
    }

    suspend fun undo(ids: List<Long>, day: LocalDate) {
        lastLogged.value = null
        app.diary.deleteAll(ids, day)
    }

    private fun remember(logged: LoggedMeal) {
        lastLogged.value = logged
        app.scope.launch {
            delay(UNDO_MS)
            if (lastLogged.compareAndSet(logged, null)) onExpired()
        }
    }

    companion object {
        const val UNDO_MS = 60_000L
    }
}
