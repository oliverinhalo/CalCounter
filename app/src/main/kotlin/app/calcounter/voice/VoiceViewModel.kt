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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface VoiceState {
    data object Listening : VoiceState

    data object Working : VoiceState

    data object Over : VoiceState

    /** @property said null for foods that were added before and are being changed. */
    data class Checking(val draft: MealDraft, val meal: MealSlotEntity, val day: LocalDate, val said: String?, val onlyAsksWhatIsInIt: Boolean = false) : VoiceState

    data class Asking(val change: Change, val said: String) : VoiceState

    data class Added(val logged: Logged) : VoiceState

    /** @property logged null when there was nothing to take back. */
    data class TookBack(val logged: Logged?) : VoiceState

    data class SoFar(val day: DaySoFar) : VoiceState

    data class NotInDiary(val what: NotThere) : VoiceState

    data class NotUnderstood(val said: String) : VoiceState

    data object Failed : VoiceState

    val canCloseByItself: Boolean get() = this is Added || this is TookBack || this is SoFar
}

class VoiceViewModel(private val app: AppContainer) : ViewModel(app.screenScope()) {
    var state by mutableStateOf<VoiceState>(VoiceState.Listening)
        private set

    val meals: StateFlow<List<MealSlotEntity>> = app.diary.observeMeals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var dayUnlessSaid: LocalDate = LocalDate.now()

    private var answeredQuery: VoiceState? = null

    fun listen() {
        state = VoiceState.Listening
    }

    /** True once, so that turning the phone doesn't say it again. */
    fun isStillToBeSaid(state: VoiceState): Boolean = (answeredQuery !== state).also { answeredQuery = state }

    /** Words from another app change nothing by themselves and aren't answeredQuery out loud. */
    fun hear(said: List<String>, isFromAnotherApp: Boolean) = work {
        val first = said.firstOrNull().orEmpty()
        when (val heard = app.voiceLog.understand(said, dayUnlessSaid)) {
            null -> VoiceState.NotUnderstood(first)
            is Heard -> if (!isFromAnotherApp && heard.isSafeUnasked) VoiceState.Added(app.voiceLog.log(heard.items, heard.meal, heard.day)) else check(heard.items, heard.meal, heard.day, heard.said, heard.onlyAsksWhatIsInIt)
            is Asked -> if (!isFromAnotherApp && heard.isSafeUnasked) VoiceState.Added(app.voiceLog.make(heard.change)) else VoiceState.Asking(heard.change, heard.said)
            is DaySoFar -> VoiceState.SoFar(heard)
            is NotThere -> VoiceState.NotInDiary(heard)
            is ToRemove -> if (!isFromAnotherApp) VoiceState.TookBack(app.voiceLog.remove(heard)) else VoiceState.NotUnderstood(first)
            Understood.UndoLast -> if (!isFromAnotherApp) VoiceState.TookBack(app.voiceLog.undoLast()) else VoiceState.NotUnderstood(first)
            Understood.SaidByMistake -> VoiceState.Over
        }.also { if (isFromAnotherApp) answeredQuery = it }
    }

    fun setMeal(meal: MealSlotEntity) {
        state = (state as? VoiceState.Checking ?: return).copy(meal = meal)
    }

    fun add(missingMinutes: Int? = null) {
        when (val shown = state) {
            is VoiceState.Checking -> shown.draft.meal.known.takeIf { it.isNotEmpty() }?.let { items -> work { VoiceState.Added(app.voiceLog.log(items, shown.meal, shown.day)) } }
            is VoiceState.Asking -> {
                val change = shown.change.let { if (it is Change.Workout && missingMinutes != null) it.copy(minutes = missingMinutes) else it }
                if (change !is Change.Workout || !change.needsMinutes) work { VoiceState.Added(app.voiceLog.make(change)) }
            }
            else -> Unit
        }
    }

    fun undo() = takeBack { VoiceState.Over }

    fun takeOutToChange() = takeBack { logged -> if (logged is LoggedFood) check(logged.items, logged.meal, logged.day, said = null) else VoiceState.Over }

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

    /** Set to working at once, so that a second tap finds nothing to do. */
    private fun work(next: suspend () -> VoiceState) {
        state = VoiceState.Working
        viewModelScope.launch { state = next() }.invokeOnCompletion { error -> if (error != null && error !is CancellationException) state = VoiceState.Failed }
    }

    private fun check(items: List<ReadItem>, meal: MealSlotEntity, day: LocalDate, said: String?, onlyAsksWhatIsInIt: Boolean = false) =
        VoiceState.Checking(MealDraft(app).apply { add(items) }, meal, day, said, onlyAsksWhatIsInIt)
}
