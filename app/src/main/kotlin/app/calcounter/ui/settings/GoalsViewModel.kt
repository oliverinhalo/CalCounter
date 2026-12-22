package app.calcounter.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.data.db.WeighInEntity
import app.calcounter.data.settings.Settings
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class GoalsViewModel(private val app: AppContainer) : ViewModel() {
    private val _start = MutableStateFlow<GoalsStart?>(null)

    /** Read once: a form shouldn't change under somebody's fingers. */
    val start: StateFlow<GoalsStart?> = _start.asStateFlow()

    init {
        viewModelScope.launch {
            val settings = app.settings.current()
            _start.value = GoalsStart(settings, app.body.latestWeight()?.kg, app.body.observeNeed(LocalDate.now()).first().forGoal(settings))
        }
    }

    fun save(chosen: ChosenGoals) {
        app.scope.launch { app.saveGoals(chosen) }
    }
}

/** Saves the goal, and the weight it was worked out from as today's. */
suspend fun AppContainer.saveGoals(chosen: ChosenGoals, alsoChange: (Settings) -> Settings = { it }) {
    val kg = chosen.weightKg
    if (kg != null) body.saveWeight(WeighInEntity(LocalDate.now().toEpochDay(), kg, System.currentTimeMillis()))
    settings.update { alsoChange(chosen.change(it)) }
}

@Composable
fun GoalsScreen(viewModel: GoalsViewModel, onBack: () -> Unit, workOut: Boolean) {
    val start by viewModel.start.collectAsStateWithLifecycle()
    start?.let { GoalsScreen(it, onBack, workOut = workOut) { chosen -> viewModel.save(chosen); onBack() } }
}
