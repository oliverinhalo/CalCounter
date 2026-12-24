package app.calcounter.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.calcounter.AppContainer
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.ViewStyle
import kotlinx.coroutines.launch

class FirstRun(val view: ViewStyle, val restoreProblem: String? = null, val onRestore: () -> Unit = {}, val onView: (ViewStyle) -> Unit = {})

@Composable
fun FirstRunScreen(app: AppContainer, settings: Settings) {
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    val chooseBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) app.scope.launch {
            problem = problemWithFile { app.restore(file) }
            if (problem == null) app.messages.show("Everything is back. Turn on daily backups for this phone too, in Settings under Backup.")
        }
    }
    val firstRun = FirstRun(settings.view, problem, { chooseBackup.launch(BACKUP_TYPES) }) { view -> app.scope.launch { app.settings.update { it.copy(view = view) } } }
    Column(Modifier.background(MaterialTheme.colorScheme.background).navigationBarsPadding()) {
        GoalsScreen(GoalsStart(settings), onBack = null, firstRun) { chosen -> app.scope.launch { app.saveGoals(chosen) { it.copy(setupDone = true) } } }
    }
}
