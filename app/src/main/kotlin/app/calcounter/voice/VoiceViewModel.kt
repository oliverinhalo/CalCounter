package app.calcounter.voice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.data.ReadItem
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.ui.add.MealDraft
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface VoiceState {
    /** The phone's speech input is in front, or about to be. */
    data object Listening : VoiceState

    data object Working : VoiceState

    /** There is nothing left to show. */
    data object Over : VoiceState

    /**
     * Nothing is in the diary until it's added.
     *
     * @property said what was heard; null for foods that were added before and are being changed.
     * @property isQuestion whether it was only asked what's in them.
     */
    data class Checking(val draft: MealDraft, val meal: MealSlotEntity, val day: LocalDate, val said: String?, val isQuestion: Boolean = false) : VoiceState

    /** The same for a [change] other than food. Exercise may still lack its minutes. */
    data class Asking(val change: Change, val said: String) : VoiceState

    data class Added(val logged: Logged) : VoiceState

    /** @property logged null when there was nothing to take back. */
    data class TookBack(val logged: Logged?) : VoiceState

    data class SoFar(val day: DaySoFar) : VoiceState

    data class NoRepeat(val nothing: NothingToRepeat) : VoiceState

    /** There was nothing for a diary in what was [said]. */
    data class NoFood(val said: String) : VoiceState

    /** Whether it answers all that was asked, so that it can close by itself. */
    val isDone: Boolean get() = this is Added || this is TookBack || this is SoFar
}

/** Takes one spoken sentence to the diary, and stops on the way only when it isn't clear. */
class VoiceViewModel(private val app: AppContainer) : ViewModel() {
    var state by mutableStateOf<VoiceState>(VoiceState.Listening)
        private set

    val meals: StateFlow<List<MealSlotEntity>> = app.diary.observeMeals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The day that things go to when none is said. */
    var day: LocalDate = LocalDate.now()

    private var answered: VoiceState? = null

    fun listen() {
        state = VoiceState.Listening
    }

    /** Whether [state] is still to be said out loud. True once, so that turning the phone doesn't say it again. */
    fun isNews(state: VoiceState): Boolean = (answered !== state).also { answered = state }

    /** @param isUser false for words that came from another app, which change nothing by themselves and aren't answered out loud. */
    fun hear(said: List<String>, isUser: Boolean) = work {
        val first = said.firstOrNull().orEmpty()
        when (val heard = app.voiceLog.understand(said, day)) {
            null -> VoiceState.NoFood(first)
            is Heard -> if (isUser && heard.isSure) VoiceState.Added(app.voiceLog.log(heard.items, heard.meal, heard.day)) else check(heard.items, heard.meal, heard.day, heard.said, heard.isQuestion)
            is Asked -> if (isUser && heard.isSure) VoiceState.Added(app.voiceLog.make(heard.change)) else VoiceState.Asking(heard.change, heard.said)
            is DaySoFar -> VoiceState.SoFar(heard)
            is NothingToRepeat -> VoiceState.NoRepeat(heard)
            Understood.Undo -> if (isUser) VoiceState.TookBack(app.voiceLog.undoLast()) else VoiceState.NoFood(first)
            Understood.Nothing -> VoiceState.Over
        }.also { if (!isUser) answered = it }
    }

    fun setMeal(meal: MealSlotEntity) {
        state = (state as? VoiceState.Checking ?: return).copy(meal = meal)
    }

    /** @param minutes how long the exercise was, when that was still missing. */
    fun add(minutes: Int? = null) {
        when (val shown = state) {
            is VoiceState.Checking -> shown.draft.meal.known.takeIf { it.isNotEmpty() }?.let { items -> work { VoiceState.Added(app.voiceLog.log(items, shown.meal, shown.day)) } }
            is VoiceState.Asking -> {
                val change = shown.change.let { if (it is Change.Workout && minutes != null) it.copy(minutes = minutes) else it }
                if (change !is Change.Workout || change.minutes != null) work { VoiceState.Added(app.voiceLog.make(change)) }
            }
            else -> Unit
        }
    }

    fun undo() = takeBack { VoiceState.Over }

    /** Takes foods out of the diary to put something right. */
    fun change() = takeBack { logged -> if (logged is LoggedWords) check(logged.items, logged.meal, logged.day, said = null) else VoiceState.Over }

    /** Puts back what was taken out by mistake. */
    fun redo() {
        val logged = (state as? VoiceState.TookBack)?.logged ?: return
        work { VoiceState.Added(app.voiceLog.redo(logged)) }
    }

    private fun takeBack(then: (Logged) -> VoiceState) {
        val logged = (state as? VoiceState.Added)?.logged ?: return
        work {
            app.voiceLog.undo(logged)
            then(logged)
        }
    }

    /** Working as soon as something is tapped, so a second tap finds nothing to do. */
    private fun work(next: suspend () -> VoiceState) {
        state = VoiceState.Working
        viewModelScope.launch { state = next() }
    }

    private fun check(items: List<ReadItem>, meal: MealSlotEntity, day: LocalDate, said: String?, isQuestion: Boolean = false) =
        VoiceState.Checking(MealDraft(app).apply { add(items) }, meal, day, said, isQuestion)
}
