package app.calcounter.ui.diary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.data.BodyDay
import app.calcounter.data.GoalOffer
import app.calcounter.data.KnownCalories
import app.calcounter.data.MealOffer
import app.calcounter.data.QuickCalories
import app.calcounter.data.Suggestions
import app.calcounter.data.db.DiaryEntryEntity
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.scaled
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.ViewStyle
import app.calcounter.domain.Goals
import app.calcounter.domain.Nutrients
import app.calcounter.domain.total
import app.calcounter.ui.Target
import app.calcounter.ui.TargetWriter
import app.calcounter.ui.body.BodyLog
import app.calcounter.ui.foods
import app.calcounter.ui.label
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.text
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DiaryMeal(val slot: MealSlotEntity, val entries: List<DiaryEntryEntity>) {
    val total: Nutrients = entries.map { it.nutrients.toDomain() }.total()
}

data class DiaryState(
    val date: LocalDate, val today: LocalDate, val meals: List<DiaryMeal>, val settings: Settings, val week: Map<LocalDate, DayEnergy> = emptyMap(), val body: BodyDay = BodyDay(),
    val goalOffer: GoalOffer? = null,
) {
    val total: Nutrients = meals.map { it.total }.total()
    val goals: Goals = settings.goalsOn(date)
    val goalKcal: Double = settings.goalKcalOn(date, body.exerciseKcal)
    val isEmpty: Boolean get() = meals.all { it.entries.isEmpty() }
}

const val DAYS_IN_STRIP = 7L

/** The strip around today ends with tomorrow, so that the days just past are always in it. Other days are in the seven before that, and so on. */
fun firstDayInStrip(shown: LocalDate, today: LocalDate): LocalDate {
    val tomorrow = today.plusDays(1)
    val stripsBack = Math.floorDiv(ChronoUnit.DAYS.between(shown, tomorrow), DAYS_IN_STRIP)
    return tomorrow.minusDays(stripsBack * DAYS_IN_STRIP + DAYS_IN_STRIP - 1)
}

data class DayEnergy(val eatenKcal: Double = 0.0, val exerciseKcal: Double = 0.0)

/** Without a [meal], each food stays in the meal it was in. */
data class Place(val day: LocalDate, val meal: MealSlotEntity?, val isCopy: Boolean)

@OptIn(ExperimentalCoroutinesApi::class)
class DiaryViewModel(private val app: AppContainer) : ViewModel(app.screenScope()) {
    private val diary = app.diary
    private val today = MutableStateFlow(LocalDate.now())
    private val date = MutableStateFlow(today.value)
    val body = BodyLog(app, viewModelScope)

    val state: StateFlow<DiaryState?> = combine(
        date.flatMapLatest { day -> combine(diary.observeDay(day), diary.observeMeals(), today.flatMapLatest { strip(day, it) }, app.body.observeDay(day), ::Day) },
        app.settings.settings,
        today,
        today.flatMapLatest { app.goalCheck.observe(it) },
    ) { day, settings, now, goalOffer ->
        val byMeal = day.entries.groupBy { it.mealId }
        DiaryState(day.date, now, day.meals.map { DiaryMeal(it, byMeal[it.id].orEmpty()) }, settings, day.week, day.body, goalOffer)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private data class Day(val entries: List<DiaryEntryEntity>, val meals: List<MealSlotEntity>, val totals: Pair<LocalDate, Map<LocalDate, DayEnergy>>, val body: BodyDay) {
        val date get() = totals.first
        val week get() = totals.second
    }

    private fun strip(day: LocalDate, today: LocalDate) =
        firstDayInStrip(day, today).let { first -> energyOf(first, first.plusDays(DAYS_IN_STRIP - 1)) }.map { day to it }

    fun month(month: YearMonth): Flow<Map<LocalDate, DayEnergy>> = energyOf(month.atDay(1), month.atEndOfMonth())

    private fun energyOf(first: LocalDate, last: LocalDate) = combine(diary.observeTotals(first, last), app.body.observeExercise(first, last)) { days, exercise ->
        val eaten = days.associate { it.date to it.kcal }
        val burned = exercise.groupBy { it.date }.mapValues { (_, day) -> day.sumOf { it.kcal } }
        (eaten.keys + burned.keys).associate { LocalDate.ofEpochDay(it) to DayEnergy(eaten[it] ?: 0.0, burned[it] ?: 0.0) }
    }

    val offersForEmptyMeals: StateFlow<Map<Long, MealOffer>> = state.filterNotNull()
        .map { state -> state.date to state.meals.filter { it.entries.isEmpty() }.map { it.slot.id } }.distinctUntilChanged()
        .mapLatest { (day, meals) -> meals.mapNotNull { app.mealOffers.forEmptyMeal(it, day).firstOrNull() }.associateBy { it.mealId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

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

    /** The offer taken last, so that a double tap doesn't log the meal twice. After an undo it is offered anew. */
    private var taken: MealOffer? = null

    fun take(offer: MealOffer) {
        if (offer === taken) return
        taken = offer
        viewModelScope.launch { TargetWriter(app).addAll(offer.entries, Target(date.value.toEpochDay(), offer.mealId)) }
    }

    private var answered: GoalOffer? = null

    /** @param option null keeps the goal as it is. */
    fun answer(offer: GoalOffer, option: GoalOffer.Option?) {
        if (offer === answered) return
        answered = offer
        viewModelScope.launch {
            val before = app.settings.current().goalKcal
            val undo = if (option == null) app.goalCheck.keep(offer) else app.goalCheck.accept(offer, option)
            val settings = app.settings.current()
            app.messages.show("Your goal ${if (settings.goalKcal == before) "stays" else "is now"} ${settings.energyUnit.text(settings.goalKcal.toDouble())} a day", "Undo", undo)
        }
    }

    fun changeCalories(entry: DiaryEntryEntity, known: KnownCalories) {
        viewModelScope.launch {
            val changed = QuickCalories.entry(known, LocalDate.ofEpochDay(entry.date), entry.mealId, entry.loggedAt)
            diary.update(changed.copy(id = entry.id))
        }
    }

    fun setView(view: ViewStyle) {
        viewModelScope.launch { app.settings.update { it.copy(view = view) } }
    }

    /** Moves on to the new day when the app is reopened after midnight, unless another day was being looked at. */
    fun onResume() {
        viewModelScope.launch { app.healthReader.read() }
        val now = LocalDate.now()
        if (now == today.value) return
        if (date.value == today.value) date.value = now
        today.value = now
        // What was planned for today can be shared now.
        app.healthSync.schedule()
    }

    fun show(day: LocalDate) {
        date.value = day
    }

    fun delete(entry: DiaryEntryEntity) {
        viewModelScope.launch {
            diary.delete(entry)
            app.messages.show("Removed ${entry.name}", "Undo") { diary.undoDelete(entry) }
        }
    }

    fun repeatToday(entry: DiaryEntryEntity) {
        viewModelScope.launch {
            val id = diary.logAgain(entry, LocalDate.now(), entry.mealId)
            app.messages.show("Added ${entry.name} to today", "Undo") { diary.entry(id)?.let { diary.delete(it) } }
        }
    }

    fun move(entry: DiaryEntryEntity, meal: MealSlotEntity) {
        viewModelScope.launch { diary.update(entry.copy(mealId = meal.id)) }
    }

    fun deleteAll(entries: List<DiaryEntryEntity>) {
        val day = LocalDate.ofEpochDay(entries.firstOrNull()?.date ?: return)
        viewModelScope.launch {
            diary.deleteAll(entries.map { it.id }, day)
            app.messages.show("Removed ${foods(entries.size)}", "Undo") { diary.addAll(entries.map { it.copy(id = 0) }) }
        }
    }

    fun scale(entries: List<DiaryEntryEntity>, factor: Double) {
        viewModelScope.launch {
            diary.updateAll(entries.map { it.scaled(factor) })
            app.messages.show("Changed ${foods(entries.size)}", "Undo") { diary.updateAll(entries) }
        }
    }

    fun place(entries: List<DiaryEntryEntity>, place: Place) {
        if (entries.isEmpty()) return
        val placed = entries.map { it.copy(date = place.day.toEpochDay(), mealId = place.meal?.id ?: it.mealId) }
        val where = listOfNotNull(place.meal?.name, place.day.label().lowercaseFirst()).joinToString(", ")
        viewModelScope.launch {
            if (place.isCopy) {
                val copies = diary.copy(placed)
                app.messages.show("Copied ${foods(entries.size)} to $where", "Undo") { diary.deleteAll(copies, place.day) }
            } else {
                diary.updateAll(placed)
                app.messages.show("Moved ${foods(entries.size)} to $where", "Undo") { diary.updateAll(entries) }
            }
        }
    }

    fun copyFrom(day: LocalDate, mealId: Long?) {
        val to = date.value
        viewModelScope.launch {
            val copies = diary.copyDay(day, to, mealId)
            val from = day.label().lowercaseFirst()
            if (copies.isEmpty()) app.messages.show("Nothing was logged there $from")
            else app.messages.show("Copied ${foods(copies.size)} from $from", "Undo") { diary.deleteAll(copies, to) }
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
