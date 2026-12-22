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

    /**
     * Nothing is in the diary until it's added.
     *
     * @property said what was heard; null for foods that were added before and are being changed.
     */
    data class Checking(val draft: MealDraft, val meal: MealSlotEntity, val day: LocalDate, val said: String?) : VoiceState

    data class Added(val logged: LoggedWords) : VoiceState

    /** There was no food in what was [said]. */
    data class NoFood(val said: String) : VoiceState
}

/** Takes one spoken sentence to the diary, and stops on the way only when it isn't clear. */
class VoiceViewModel(private val app: AppContainer) : ViewModel() {
    var state by mutableStateOf<VoiceState>(VoiceState.Listening)
        private set

    val meals: StateFlow<List<MealSlotEntity>> = app.diary.observeMeals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var answered: LoggedWords? = null

    fun listen() {
        state = VoiceState.Listening
    }

    /** Whether [logged] is still to be said out loud. True once, so that turning the phone doesn't say it again. */
    fun isNews(logged: LoggedWords): Boolean = (answered !== logged).also { answered = logged }

    /** @param canLog false for words that came from another app, which are always shown first. */
    fun hear(said: List<String>, canLog: Boolean) {
        state = VoiceState.Working
        viewModelScope.launch {
            val heard = app.voiceLog.understand(said)
            state = when {
                heard == null -> VoiceState.NoFood(said.firstOrNull().orEmpty())
                canLog && heard.isSure -> VoiceState.Added(app.voiceLog.log(heard.items, heard.meal, heard.day))
                else -> check(heard.items, heard.meal, heard.day, heard.said)
            }
        }
    }

    fun setMeal(meal: MealSlotEntity) {
        state = (state as? VoiceState.Checking ?: return).copy(meal = meal)
    }

    fun add() {
        // Working as soon as it is tapped, so a second tap finds nothing to add.
        val checked = state as? VoiceState.Checking ?: return
        val items = checked.draft.meal.known
        if (items.isEmpty()) return
        state = VoiceState.Working
        viewModelScope.launch { state = VoiceState.Added(app.voiceLog.log(items, checked.meal, checked.day)) }
    }

    /** @param then what to do once it's out of the diary again. */
    fun undo(then: () -> Unit) = takeBack { then() }

    /** Takes it out of the diary to put something right. */
    fun change() = takeBack { state = check(it.items, it.meal, it.day, said = null) }

    private fun takeBack(then: (LoggedWords) -> Unit) {
        val added = state as? VoiceState.Added ?: return
        state = VoiceState.Working
        viewModelScope.launch {
            app.voiceLog.undo(added.logged)
            then(added.logged)
        }
    }

    private fun check(items: List<ReadItem>, meal: MealSlotEntity, day: LocalDate, said: String?) = VoiceState.Checking(MealDraft(app).apply { add(items) }, meal, day, said)
}
