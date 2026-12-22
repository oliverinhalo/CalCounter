package app.calcounter.ui.photo

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.data.ReadItem
import app.calcounter.data.photo.PhotoFoods
import app.calcounter.data.photo.loadPhotoOrNull
import app.calcounter.domain.Provenance
import app.calcounter.domain.TextBox
import app.calcounter.ui.Target
import app.calcounter.ui.TargetWriter
import app.calcounter.ui.add.LogMealButton
import app.calcounter.ui.add.MealDraft
import app.calcounter.ui.add.ReadActions
import app.calcounter.ui.add.ReadMeal
import app.calcounter.ui.add.ReadMealList
import app.calcounter.ui.components.AppField
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.FormCard
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.voice.rememberSpeechInputOrNull
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * @property step what is being done now, or null once it's finished.
 * @property lookedFor the words that the foods on the screen belong to.
 */
data class PhotoState(val photo: Bitmap? = null, val step: String? = "Opening the photo", val problem: String? = null, val lookedFor: String = "")

typealias PhotoLoader = suspend (uri: Uri, maxSide: Int) -> Bitmap?

class PhotoViewModel(
    private val app: AppContainer, uri: Uri, load: PhotoLoader, words: String, private val target: Target,
    private val finder: PhotoFoods = app.photoFoods, textOn: suspend (Bitmap) -> List<TextBox> = app.labelReader::textOn,
) : ViewModel(app.screenScope()) {
    private val _state = MutableStateFlow(PhotoState())
    val state: StateFlow<PhotoState> = _state

    /** Compose state, because a flow would reach the text field a frame late. */
    var words by mutableStateOf(words)
    val draft = MealDraft(app)

    private val printed: Deferred<List<TextBox>> = viewModelScope.async(start = CoroutineStart.LAZY) { load(uri, SIDE_FOR_SMALL_PRINT)?.let { textOn(it) }.orEmpty() }
    private var looking: Job? = null
    private var isLogged = false

    init {
        viewModelScope.launch {
            val photo = load(uri, SIDE_ON_SCREEN)
            if (photo == null) _state.value = PhotoState(step = null, problem = "That picture couldn't be opened.")
            else {
                _state.update { it.copy(photo = photo) }
                look()
            }
        }
    }

    fun look() {
        val photo = _state.value.photo ?: return
        val named = words.trim()
        looking?.cancel()
        draft.forgetWhatWasLeftOut()
        looking = viewModelScope.launch {
            finder.find(photo, printed::await, named, app.settings.current().plateCm).collect { found ->
                draft.showUnlessCorrected(found.items)
                _state.update { it.copy(step = found.step, problem = found.problem, lookedFor = named) }
            }
            if (named.isEmpty() && words.isBlank()) offerNamesForCorrection()
        }
    }

    fun look(spoken: String) {
        words = spoken
        look()
    }

    private fun offerNamesForCorrection() {
        words = draft.meal.items.joinToString(", ") { it.said.name }
        _state.update { it.copy(lookedFor = words) }
    }

    fun log(then: () -> Unit) {
        if (isLogged) return
        isLogged = true
        val now = System.currentTimeMillis()
        val entries = draft.meal.known.mapNotNull { it.markedIfGuessed().toEntry(target.day, target.mealId, now) }
        app.scope.launch { TargetWriter(app).addAll(entries, target) }
        then()
    }

    private fun ReadItem.markedIfGuessed(): ReadItem =
        if (this is ReadItem.Found && isAmountGuessed) copy(portion = portion.copy(state = portion.state.copy(provenance = Provenance.Estimated))) else this

    private companion object {
        const val SIDE_ON_SCREEN = 2048
        const val SIDE_FOR_SMALL_PRINT = 4096
    }
}

data class PhotoActions(
    val back: () -> Unit = {}, val type: (String) -> Unit = {}, val look: () -> Unit = {}, val hear: (String) -> Unit = {}, val log: () -> Unit = {}, val openSettings: () -> Unit = {},
)

@Composable
fun PhotoScreen(viewModel: PhotoViewModel, onBack: () -> Unit, onLogged: () -> Unit, onSettings: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions = PhotoActions(onBack, { viewModel.words = it }, viewModel::look, viewModel::look, { viewModel.log(onLogged) }, onSettings)
    PhotoContent(state, viewModel.words, viewModel.draft.meal, actions, viewModel.draft.actions)
}

@Composable
fun PhotoContent(state: PhotoState, words: String, meal: ReadMeal, actions: PhotoActions, corrections: ReadActions) = Screen(
    "What's in the photo", actions.back, Modifier.imePadding(), bottom = { if (meal.items.isNotEmpty()) LogMealButton(meal, actions.log) },
) {
    val spaced = Modifier.padding(bottom = 12.dp)
    ReadMealList(
        meal, corrections, Modifier.weight(1f),
        above = {
            if (state.photo != null) {
                item(key = "photo") { Picture(state.photo, spaced.heightIn(max = if (meal.items.isEmpty()) 260.dp else 180.dp)) }
                item(key = "words") { Words(words, isNew = words.isNotBlank() && words.trim() != state.lookedFor, actions, spaced) }
            }
            if (state.step != null) item(key = "step") { Working(state.step, spaced) }
            if (state.problem != null) item(key = "problem") { Problem(state.problem, meal, canRetry = state.photo != null, actions, spaced) }
        },
        below = {
            if (meal.items.isEmpty() && state.step == null && state.problem == null) item(key = "nothing") {
                EmptyState("No food found", "Say or type what's in the photo, and it's looked at again.")
            }
        },
    )
}

@Composable
private fun Picture(photo: Bitmap, modifier: Modifier) {
    val picture = remember(photo) { photo.asImageBitmap() }
    val shape = MaterialTheme.shapes.large
    Image(
        picture, "Your photo", contentScale = ContentScale.Crop,
        modifier = modifier.fillMaxWidth().padding(horizontal = CardMargin).clip(shape).border(1.dp, Color.Black.copy(alpha = 0.1f), shape),
    )
}

@Composable
private fun Words(words: String, isNew: Boolean, actions: PhotoActions, modifier: Modifier) = FormCard(modifier) {
    val keyboard = LocalSoftwareKeyboardController.current
    val listen = rememberSpeechInputOrNull("Say what's in the photo") { heard -> heard.firstOrNull()?.let(actions.hear) }
    val look = {
        keyboard?.hide()
        actions.look()
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        AppField(
            words, actions.type, "Name the foods", Modifier.weight(1f), lines = TextFieldLineLimits.MultiLine(1, 3),
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Search), onAction = { look() },
        )
        if (listen != null) IconAction(R.drawable.ic_mic, "Say what's in the photo", listen)
    }
    if (isNew) PrimaryButton("Find these in the photo", look, Modifier.fillMaxWidth())
    if (words.isBlank()) Text(
        "Like “crisps, chocolate, sausage roll”. The photo then only has to show their brand and size.",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Working(step: String, modifier: Modifier) = Card(modifier) {
    Row(Modifier.padding(Gutter), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
        Text(step, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Problem(problem: String, meal: ReadMeal, canRetry: Boolean, actions: PhotoActions, modifier: Modifier) = FormCard(modifier) {
    val advice = if (!canRetry) "" else if (meal.items.isEmpty()) " Name the foods above to add them with their usual amounts." else " Check the amounts below."
    Text(problem + advice, style = MaterialTheme.typography.bodyLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (canRetry) SecondaryButton("Try again", actions.look, Modifier.weight(1f))
        SecondaryButton("Photo settings", actions.openSettings, Modifier.weight(1f))
    }
}

@Composable
fun rememberPhotoLoader(): PhotoLoader {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) { { uri, maxSide -> resolver.loadPhotoOrNull(uri, maxSide) } }
}
