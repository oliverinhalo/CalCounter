package app.calcounter.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.calcounter.AppContainer
import app.calcounter.data.remote.AppUpdate
import app.calcounter.ui.components.BottomSheet
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.TextAction
import app.calcounter.ui.components.TextInset
import app.calcounter.update.UpdateStep
import kotlinx.coroutines.launch

@Composable
fun UpdateSheet(app: AppContainer) {
    val isShown by app.updater.isShown.collectAsStateWithLifecycle()
    val offer by app.updater.offer.collectAsStateWithLifecycle()
    val step by app.updater.step.collectAsStateWithLifecycle()
    val update = offer?.takeIf { isShown } ?: return
    BottomSheet({ app.updater.isShown.value = false }, scrolls = false) {
        UpdateContent(update, step, mayInstall = app.updater.mayInstall) { app.scope.launch { app.updater.installAskingFirst() } }
    }
}

@Composable
fun UpdateContent(update: AppUpdate, step: UpdateStep, mayInstall: Boolean, onInstall: () -> Unit) = Column(Modifier.fillMaxWidth().padding(horizontal = Gutter), Arrangement.spacedBy(14.dp)) {
    val browser = LocalUriHandler.current
    var isInFull by rememberSaveable { mutableStateOf(false) }
    Text("Version ${update.version} is ready", style = MaterialTheme.typography.titleLarge)
    Notes(update.notes, isInFull, Modifier.weight(1f, fill = false))
    if ("**" in update.notes) TextAction(if (isInFull) "Show less" else "Read more", { isInFull = !isInFull }, Modifier.offset(x = -TextInset))
    if (step is UpdateStep.Downloading) {
        LinearProgressIndicator({ step.bytes.toFloat() / update.bytes }, Modifier.fillMaxWidth())
        Text("Downloading, ${megabytes(step.bytes)} of ${megabytes(update.bytes)} MB", style = MaterialTheme.typography.bodyLarge)
        return@Column
    }
    Text(
        when (step) {
            UpdateStep.HandedToAndroid -> "Android asks you to confirm. If it says that CalCounter can't install apps, tap Settings there and allow it."
            UpdateStep.Failed -> "That didn't work. Check that you're online and try again, or download it in your browser."
            else -> "Your diary, foods and settings stay as they are." + if (mayInstall) "" else " Android asks once whether CalCounter may install apps. After that, updates can install by themselves."
        },
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        if (step == UpdateStep.Failed) TextAction("Open browser", { browser.openUri(update.page) })
        PrimaryButton(if (step == UpdateStep.Failed) "Try again" else "Update now", onInstall, Modifier.weight(1f))
    }
}

@Composable
private fun Notes(markdown: String, isInFull: Boolean, modifier: Modifier) {
    val lines = remember(markdown, isInFull) { markdown.lines().filter { it.isNotBlank() }.map { if (isInFull) it else inShort(it) } }
    Column(modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        lines.forEach { line ->
            val point = line.removePrefix("- ")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (point != line) Text("•", style = MaterialTheme.typography.bodyLarge)
                Text(remember(point) { withBold(point) }, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** "- **Faster.** The list appears sooner." is "- Faster" in short. */
internal fun inShort(line: String): String = line.split("**").getOrNull(1)?.let { "- " + it.trimEnd('.', ':', ',') } ?: line

/** Every second piece between the markers is bold. */
internal fun withBold(markdown: String): AnnotatedString = buildAnnotatedString {
    markdown.split("**").forEachIndexed { index, piece ->
        if (index % 2 == 0) append(piece) else withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(piece) }
    }
}

private fun megabytes(bytes: Long) = bytes / 1_000_000
