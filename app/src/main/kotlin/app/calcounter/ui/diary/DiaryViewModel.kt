package app.calcounter.ui.diary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.data.Suggestions
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.settings.Settings
import app.calcounter.domain.Nutrients
import app.calcounter.domain.total
import app.calcounter.ui.Target
import app.calcounter.ui.TargetWriter
import app.calcounter.ui.label
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DiaryMeal(val slot: MealSlotEntity, val entries: List<DiaryEntryEntity>) {
    val total: Nutrients = entries.map { it.nutrients.toDomain() }.total()
}

data class DiaryState(val date: LocalDate, val today: LocalDate, val meals: List<DiaryMeal>, val settings: Settings) {
    val total: Nutrients = meals.map { it.total }.total()
    val isEmpty: Boolean get() = meals.all { it.entries.isEmpty() }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DiaryViewModel(private val app: AppContainer) : ViewModel() {
    private val diary = app.diary
    private val today = MutableStateFlow(LocalDate.now())
    private val date = MutableStateFlow(today.value)

    val state: StateFlow<DiaryState?> = combine(
        date.flatMapLatest { day -> combine(diary.observeDay(day), diary.observeMeals()) { entries, meals -> Triple(day, entries, meals) } },
        app.settings.settings,
        today,
    ) { (day, entries, meals), settings, now ->
        val byMeal = entries.groupBy { it.mealId }
        DiaryState(day, now, meals.map { DiaryMeal(it, byMeal[it.id].orEmpty()) }, settings)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** What goes with the food just added, for as long as the meal is likely to be going on. */
    val suggestions: StateFlow<Suggestions?> = state.map { it?.takeIf { state -> state.date == state.today }?.mealInProgress() }.distinctUntilChanged()
        .mapLatest { meal -> meal?.let { app.predictor.suggest(today.value, it.slot.id, it.entries) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun DiaryState.mealInProgress(): DiaryMeal? {
        val latest = meals.filter { it.entries.isNotEmpty() }.maxByOrNull { it.entries.last().loggedAt } ?: return null
        return latest.takeIf { System.currentTimeMillis() - it.entries.last().loggedAt < MEAL_LASTS_MS }
    }

    fun add(suggested: DiaryEntryEntity, mealId: Long) {
        viewModelScope.launch { TargetWriter(app).add(suggested, Target(date.value.toEpochDay(), mealId)) }
    }

    /** Moves on to the new day when the app is reopened after midnight, unless another day was being looked at. */
    fun onResume() {
        val now = LocalDate.now()
        if (now == today.value) return
        if (date.value == today.value) date.value = now
        today.value = now
        // Meals planned for today can be shared now that the day has come.
        app.healthSync.schedule()
    }

    fun show(day: LocalDate) {
        date.value = day
    }

    fun delete(entry: DiaryEntryEntity) {
        viewModelScope.launch {
            diary.delete(entry)
            app.messages.show("Removed ${entry.name}", "Undo") { diary.restore(entry) }
        }
    }

    fun repeatToday(entry: DiaryEntryEntity) {
        viewModelScope.launch {
            val id = diary.repeat(entry, LocalDate.now(), entry.mealId)
            app.messages.show("Added ${entry.name} to today", "Undo") { diary.entry(id)?.let { diary.delete(it) } }
        }
    }

    fun move(entry: DiaryEntryEntity, meal: MealSlotEntity) {
        viewModelScope.launch { diary.update(entry.copy(mealId = meal.id)) }
    }

    fun copyFrom(day: LocalDate, mealId: Long?) {
        val to = date.value
        viewModelScope.launch {
            val count = diary.copy(day, to, mealId)
            app.messages.show(if (count == 0) "Nothing was logged there on ${day.label()}" else "Copied $count ${if (count == 1) "food" else "foods"} from ${day.label()}")
        }
    }

    fun saveAsMeal(name: String, entries: List<DiaryEntryEntity>) {
        viewModelScope.launch {
            app.savedMeals.saveFromDiary(name, entries)
            app.messages.show("Saved “$name”. Find it when you add food.")
        }
    }

    fun toggleRemaining() {
        viewModelScope.launch { app.settings.update { it.copy(showRemaining = !it.showRemaining) } }
    }

    private companion object {
        const val MEAL_LASTS_MS = 90 * 60_000L
    }
}
