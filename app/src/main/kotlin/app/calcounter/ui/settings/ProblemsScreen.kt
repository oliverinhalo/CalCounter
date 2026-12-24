package app.calcounter.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.data.remote.AppUpdate
import app.calcounter.problems.Problem
import app.calcounter.ui.components.ActionRow
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.CardPiece
import app.calcounter.ui.components.FoldedRow
import app.calcounter.ui.components.FormCard
import app.calcounter.ui.components.Note
import app.calcounter.ui.components.PageGutter
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.asTallAsPrimary
import java.io.IOException

/** Comes before anything else, so that it can still be read when the app closes again right after its start. */
@Composable
fun AfterAProblemScreen(app: AppContainer, problem: Problem, onCarryOn: () -> Unit) {
    val update by app.updater.offer.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        try {
            app.updater.look()
        } catch (_: IOException) {
            // It can also be looked for in Settings.
        }
    }
    AfterAProblem(problem, update, onUpdate = { app.updater.isShown.value = true }, onCarryOn)
    UpdateSheet(app)
}

@Composable
fun AfterAProblem(problem: Problem, update: AppUpdate?, onUpdate: () -> Unit, onCarryOn: () -> Unit) {
    val context = LocalContext.current
    Screen(
        problem.kind.words,
        bottom = {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(CardMargin), Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Share report", { context.share(problem) }, Modifier.weight(1f).asTallAsPrimary(), icon = R.drawable.ic_ios_share)
                PrimaryButton("Carry on", onCarryOn, Modifier.weight(1f))
            }
        },
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
            FormCard {
                Text("Sorry about that. Your diary is still here.", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Share the report with whoever makes CalCounter, so that it can be fixed. Nothing is sent by itself.",
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (update != null) Card { ActionRow("Version ${update.version} is ready", onUpdate, body = "It may have fixed this already.", icon = R.drawable.ic_download) }
            Card { FoldedRow("What the report says", body = "What the app was doing, which screens you had open and what you last searched for.") { Report(problem) } }
        }
    }
}

@Composable
fun ProblemsScreen(app: AppContainer, onBack: () -> Unit) {
    val problems by produceState<List<Problem>?>(null) { value = app.problems.all() }
    problems?.let { ProblemsContent(it, onBack) }
}

@Composable
fun ProblemsContent(problems: List<Problem>, onBack: () -> Unit) = Screen("Problem reports", onBack) {
    val context = LocalContext.current
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)) {
        item(key = "note") {
            Note(
                if (problems.isEmpty()) "Nothing has gone wrong. If something does, what happened is written down here." else "They stay on this phone until you share them.",
                Modifier.padding(horizontal = PageGutter).padding(bottom = 12.dp),
            )
        }
        itemsIndexed(problems, key = { _, problem -> "${problem.at}-${problem.kind}" }) { index, problem ->
            CardPiece(index, problems.size) {
                FoldedRow(problem.kind.words, body = momentText(problem.at).replaceFirstChar(Char::uppercase)) {
                    SecondaryButton("Share report", { context.share(problem) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_ios_share)
                    Report(problem)
                }
            }
        }
    }
}

@Composable
private fun Report(problem: Problem) = SelectionContainer { Text(problem.report, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)) }

private fun Context.share(problem: Problem) {
    val text = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, problem.kind.words).putExtra(Intent.EXTRA_TEXT, problem.report)
    startActivity(Intent.createChooser(text, "Share report"))
}
