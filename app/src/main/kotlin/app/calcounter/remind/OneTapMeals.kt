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

data class LoggedMeal(val meal: MealSlotEntity, val offer: MealOffer, val day: LocalDate, val entryIds: List<Long>)

class OneTapMeals(private val app: AppContainer, private val onExpired: suspend () -> Unit) {
    private val turn = Mutex()
    private val justLogged = MutableStateFlow<LoggedMeal?>(null)

    val undoable: StateFlow<LoggedMeal?> = justLogged.asStateFlow()

    /** @return null when it has been logged in the meantime, such as by a second tap, and when there is nothing to log. */
    suspend fun logOnce(mealId: Long, day: LocalDate): LoggedMeal? = turn.withLock {
        val meal = app.diary.meals().find { it.id == mealId } ?: return null
        if (app.diary.observeDay(day).first().any { it.mealId == mealId }) return null
        val offer = app.mealOffers.forEmptyMeal(mealId, day).firstOrNull() ?: return null
        LoggedMeal(meal, offer, day, TargetWriter(app).logWithoutMessage(offer.entries, day, meal)).also(::offerUndoForAWhile)
    }

    suspend fun undo(ids: List<Long>, day: LocalDate) {
        justLogged.value = null
        app.diary.deleteAll(ids, day)
    }

    private fun offerUndoForAWhile(logged: LoggedMeal) {
        justLogged.value = logged
        app.scope.launch {
            delay(UNDO_MS)
            if (justLogged.compareAndSet(logged, null)) onExpired()
        }
    }

    companion object {
        const val UNDO_MS = 60_000L
    }
}
