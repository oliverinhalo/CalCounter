package app.calcounter.ui.photo

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.data.Portion
import app.calcounter.data.photo.EstimateException
import app.calcounter.data.photo.PhotoRequest
import app.calcounter.data.photo.loadPhoto
import app.calcounter.domain.Amounts
import app.calcounter.domain.Food
import app.calcounter.domain.FoodState
import app.calcounter.domain.Measure
import app.calcounter.domain.MeasurePrecision
import app.calcounter.domain.Nutrients
import app.calcounter.domain.PhotoItem
import app.calcounter.domain.Provenance
import app.calcounter.domain.StateKind
import app.calcounter.ui.Target
import app.calcounter.ui.TargetWriter
import app.calcounter.ui.components.AppBar
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.Gutter
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.StateTag
import app.calcounter.ui.components.ValueSlider
import app.calcounter.ui.energy
import app.calcounter.ui.theme.Figures
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A food seen in the photo, with the weight the user has settled on. */
data class Guess(
    val item: PhotoItem,
    /** The matching food from the database, whose nutrition is more reliable than a model's memory. */
    val match: Pair<Food, FoodState>?,
    val grams: Double = item.grams,
    val included: Boolean = true,
    val useMatch: Boolean = match != null,
) {
    val per100: Nutrients get() = if (useMatch && match != null) match.second.per100 else item.per100
    val nutrients: Nutrients get() = per100.forGrams(grams)

    fun toPortion(): Portion {
        val measure = Measure(Measure.GRAMS, "g", 1.0, MeasurePrecision.Rough)
        if (useMatch && match != null) return Portion(match.first, match.second.copy(provenance = Provenance.Estimated), measure, grams)
        val state = FoodState(if (item.cooked) "Cooked" else null, if (item.cooked) StateKind.Cooked else StateKind.AsEaten, item.per100, provenance = Provenance.Estimated)
        return Portion(Food(key = "photo:" + item.name.lowercase(), name = item.name, states = listOf(state)), state, measure, grams)
    }
}

data class PhotoState(
    val photo: Bitmap? = null,
    val progress: String? = null,
    val problem: String? = null,
    /** Null until the first estimate has come back. */
    val guesses: List<Guess>? = null,
)

class PhotoViewModel(private val app: AppContainer, uri: Uri, load: suspend (Uri) -> Bitmap?, private val target: Target) : ViewModel() {
    private val _state = MutableStateFlow(PhotoState())
    val state: StateFlow<PhotoState> = _state

    /** What the photo doesn't show. Compose state, because a flow would reach the text field a frame late. */
    var note by mutableStateOf("")
    private var running: Job? = null
    private var saved = false

    init {
        viewModelScope.launch {
            val photo = load(uri)
            _state.update { it.copy(photo = photo, problem = if (photo == null) "That picture couldn't be opened." else null) }
            if (photo != null) estimate()
        }
    }

    fun estimate() {
        val current = _state.value
        val photo = current.photo ?: return
        running?.cancel()
        running = viewModelScope.launch {
            _state.update { it.copy(progress = "Getting ready", problem = null) }
            try {
                val request = PhotoRequest(photo, app.settings.current().plateCm, note)
                val items = app.photoEstimator().estimate(request) { step -> _state.update { it.copy(progress = step) } }
                _state.update { state -> state.copy(guesses = items.map { Guess(it, match(it)) }, progress = null) }
            } catch (e: EstimateException) {
                _state.update { it.copy(progress = null, problem = e.message) }
            }
        }
    }

    /** Uses a staple food's measured values when the name matches and the energy is in the same region. */
    private suspend fun match(item: PhotoItem): Pair<Food, FoodState>? {
        val food = app.foods.search(item.searchTerm).foods.firstOrNull { it.key.startsWith("cofid:") } ?: return null
        val wanted = if (item.cooked) StateKind.Cooked else StateKind.Uncooked
        val states = food.states.filter { it.kind == wanted }.ifEmpty { food.states.filter { it.kind == StateKind.AsEaten } }
        val state = states.minByOrNull { abs(it.per100.kcal - item.kcalPer100) } ?: return null
        val near = abs(state.per100.kcal - item.kcalPer100) <= maxOf(25.0, 0.35 * item.kcalPer100)
        return if (near) food to state else null
    }

    fun change(index: Int, guess: Guess) = _state.update { state ->
        state.copy(guesses = state.guesses?.mapIndexed { i, old -> if (i == index) guess else old })
    }

    fun save(then: () -> Unit) {
        val chosen = _state.value.guesses.orEmpty().filter { it.included }
        if (saved) return
        saved = true
        app.scope.launch {
            val meal = TargetWriter(app).meal(target) ?: return@launch
            val now = System.currentTimeMillis()
            app.diary.addAll(chosen.mapIndexed { index, guess -> guess.toPortion().toEntry(target.day, meal.id, now + index) })
            app.messages.show("Added ${chosen.size} ${if (chosen.size == 1) "food" else "foods"} to ${meal.name}")
        }
        then()
    }
}

@Composable
fun PhotoScreen(viewModel: PhotoViewModel, onBack: () -> Unit, onSaved: () -> Unit, onSettings: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    PhotoContent(state, viewModel.note, onBack, { viewModel.note = it }, viewModel::estimate, viewModel::change, { viewModel.save(onSaved) }, onSettings)
}

@Composable
fun PhotoContent(
    state: PhotoState, note: String, onBack: () -> Unit, onNote: (String) -> Unit, onEstimate: () -> Unit, onChange: (Int, Guess) -> Unit,
    onSave: () -> Unit, onSettings: () -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding()) {
        AppBar("Photo estimate", onBack)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
            state.photo?.let { photo ->
                item {
                    val picture = remember(photo) { photo.asImageBitmap() }
                    Image(
                        picture, "Your meal", contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).heightIn(max = 260.dp).clip(MaterialTheme.shapes.large)
                            .border(1.dp, Color.Black.copy(alpha = 0.1f), MaterialTheme.shapes.large),
                    )
                }
            }
            if (state.progress != null) {
                item {
                    Row(Modifier.padding(horizontal = Gutter, vertical = 20.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        Text(state.progress, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            } else {
                if (state.problem != null) item { Problem(state, onEstimate, onSettings) }
                state.guesses?.let { guesses ->
                    if (guesses.isEmpty()) item { EmptyState("No food found", "Try a photo from an angle, in good light, with the whole plate in view.") }
                    itemsIndexed(guesses) { index, guess ->
                        if (index > 0) HorizontalDivider(Modifier.padding(horizontal = Gutter), color = MaterialTheme.colorScheme.outlineVariant)
                        GuessRow(guess) { onChange(index, it) }
                    }
                }
                if (state.photo != null) item { Hint(note, onNote, onEstimate) }
            }
        }
        val chosen = state.guesses.orEmpty().filter { it.included }
        if (state.progress == null && chosen.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PrimaryButton(
                "Add ${chosen.size} ${if (chosen.size == 1) "food" else "foods"}, ${energy(chosen.sumOf { it.nutrients.kcal })}", onSave,
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun Problem(state: PhotoState, onEstimate: () -> Unit, onSettings: () -> Unit) {
    Column(Modifier.padding(horizontal = Gutter, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(state.problem.orEmpty(), style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.photo != null) SecondaryButton("Try again", onEstimate)
            SecondaryButton("Photo settings", onSettings)
        }
    }
}

/** Asks for what a camera can't see, which improves an estimate more than a better picture. */
@Composable
private fun Hint(note: String, onNote: (String) -> Unit, onEstimate: () -> Unit) {
    Column(Modifier.padding(horizontal = Gutter, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            note, onNote, Modifier.fillMaxWidth(), label = { Text("Anything the photo doesn't show?") },
            supportingText = { Text("For example: fried in a tablespoon of oil, skimmed milk") }, shape = MaterialTheme.shapes.small,
        )
        if (note.isNotBlank()) SecondaryButton("Estimate again", onEstimate)
    }
}

@Composable
private fun GuessRow(guess: Guess, onChange: (Guess) -> Unit) {
    val item = guess.item
    Column(Modifier.padding(start = 8.dp, end = Gutter, top = 10.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(guess.included, { onChange(guess.copy(included = it)) }, Modifier.semantics { contentDescription = "Include ${item.name}" })
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(item.name, style = MaterialTheme.typography.bodyLarge)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(
                        "Likely ${Amounts.grams(item.gramsLow)} to ${Amounts.grams(item.gramsHigh)} g",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (item.cooked) StateTag("Cooked weight", StateKind.Cooked)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${Amounts.grams(guess.grams)} g", style = Figures.Small)
                Text(energy(guess.nutrients.kcal), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (guess.included) {
            val top = (item.gramsHigh * 1.6).coerceAtLeast(20.0).toFloat()
            ValueSlider(
                guess.grams.toFloat(), { onChange(guess.copy(grams = snap(it))) }, 1f..top,
                modifier = Modifier.padding(start = 12.dp).semantics {
                    contentDescription = "Weight of ${item.name}"
                    stateDescription = "${guess.grams.roundToInt()} grams"
                },
            )
            guess.match?.let { (food, state) ->
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { onChange(guess.copy(useMatch = !guess.useMatch)) }.heightIn(min = 44.dp).padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val name = listOfNotNull(food.name, state.label?.lowercase()).joinToString(", ")
                    Text(
                        if (guess.useMatch) "Using measured values for $name. Tap to use the estimate instead." else "Using estimated values. Tap to use measured values for $name.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun snap(grams: Float): Double = if (grams < 20) grams.roundToInt().coerceAtLeast(1).toDouble() else ((grams / 5).roundToInt() * 5).toDouble()

@Composable
fun rememberPhotoLoader(): suspend (Uri) -> Bitmap? {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) { { uri -> resolver.loadPhoto(uri) } }
}
