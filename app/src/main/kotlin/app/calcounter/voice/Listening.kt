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

/**
 * Opens the phone's own speech input, which needs no permission. Null when it has none.
 *
 * @param onHeard gets every way in which the words could be heard, likeliest first, or nothing when it was closed.
 */
@Composable
fun rememberListening(onHeard: (List<String>) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val heard by rememberUpdatedState(onHeard)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        heard(result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty().filter { it.isNotBlank() })
    }
    val request = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, WAYS)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say what you had, such as “two eggs and toast with butter”")
    }
    val works = remember { context.packageManager.resolveActivity(request, 0) != null }
    if (!works) return null
    return {
        try {
            launcher.launch(request)
        } catch (_: ActivityNotFoundException) {
            // Removed since the check above.
            heard(emptyList())
        }
    }
}

private const val WAYS = 5
