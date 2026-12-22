package app.calcounter.voice

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/** The phone's own speech input needs no permission. */
@Composable
fun rememberSpeechInputOrNull(onHeardOrClosed: (likeliestFirst: List<String>) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val heard by rememberUpdatedState(onHeardOrClosed)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        heard(result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty().filter { it.isNotBlank() })
    }
    val request = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, MOST_ALTERNATIVES)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say what you had, or ask “how much have I got left?”")
    }
    val works = remember { context.packageManager.resolveActivity(request, 0) != null }
    if (!works) return null
    return {
        try {
            launcher.launch(request)
        } catch (_: ActivityNotFoundException) {
            // It was removed just now.
            heard(emptyList())
        }
    }
}

private const val MOST_ALTERNATIVES = 5
