package app.calcounter.ui.scan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCaptureException
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.data.ReadItem
import app.calcounter.data.db.MealSlotEntity
import app.calcounter.data.settings.ThemeMode
import app.calcounter.domain.Amounts
import app.calcounter.domain.Food
import app.calcounter.domain.LabelReading
import app.calcounter.domain.SaidFood
import app.calcounter.ui.Target
import app.calcounter.ui.TargetWriter
import app.calcounter.ui.add.LogMealButton
import app.calcounter.ui.add.MealDraft
import app.calcounter.ui.add.ReadActions
import app.calcounter.ui.add.ReadMeal
import app.calcounter.ui.add.ReadMealList
import app.calcounter.ui.add.TargetBar
import app.calcounter.ui.add.kcal
import app.calcounter.ui.amountText
import app.calcounter.ui.components.AppDialog
import app.calcounter.ui.components.Choice
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.PanelScreen
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.ToggleChip
import app.calcounter.ui.doubtText
import app.calcounter.ui.energy
import app.calcounter.ui.food.FoodDraft
import app.calcounter.ui.foods
import app.calcounter.ui.theme.CalCounterTheme
import app.calcounter.ui.theme.Figures
import app.calcounter.ui.title
import app.calcounter.voice.rememberSpeechInputOrNull
import com.google.mlkit.vision.barcode.common.Barcode
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

data class ScanState(
    val mode: ScanMode,
    val barcode: String? = null,
    val outcome: Outcome = Outcome.Looking,
    val label: LabelReading = LabelReading(),
    val isGathering: Boolean = false,
    val latest: ReadItem.Found? = null,
    val isRepeat: Boolean = false,
    val isReviewing: Boolean = false,
) {
    enum class Outcome { Looking, Searching, NotFound, Offline }
}

sealed interface ScanResult {
    data class Found(val foodKey: String) : ScanResult
    data class Label(val draft: FoodDraft) : ScanResult
}

class ScanViewModel(private val app: AppContainer, mode: ScanMode, private val draft: FoodDraft, initial: Target) : ViewModel(app.screenScope()) {
    private val _state = MutableStateFlow(ScanState(mode))
    val state: StateFlow<ScanState> = _state
    private val _result = MutableStateFlow<ScanResult?>(null)

    val result: StateFlow<ScanResult?> = _result
    val camera = CameraController(app.labelReader)

    private var candidate: String? = null
    private var steadyReadings = 0

    private val writer = TargetWriter(app)
    private val _target = MutableStateFlow(initial)

    val target: StateFlow<Target> = _target
    val meals: StateFlow<List<MealSlotEntity>> = app.diary.observeMeals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val basket = MealDraft(app, inRecipe = !initial.isDiary)
    var wordsForPhoto by mutableStateOf("")

    /** Tells a product that is still in view, or comes back, from a new one. */
    private val gathered = mutableMapOf<String, SaidFood>()
    private var inView: String? = null

    /** Keeps a second tap from logging everything twice. */
    private var isLogged = false
    private var lastSeen = 0L

    init {
        camera.mode = mode
        viewModelScope.launch { writer.meal(initial)?.let { meal -> _target.update { it.copy(mealId = meal.id) } } }
    }

    fun setMeal(meal: MealSlotEntity) = _target.update { it.copy(mealId = meal.id) }

    fun gather(on: Boolean) = _state.update { it.copy(isGathering = on) }

    fun review(on: Boolean) {
        scanAnother()
        _state.update { it.copy(isReviewing = on) }
    }

    private suspend fun gather(code: String, food: Food) {
        val same = basket.meal.items.maxOfOrNull { if (it.said.name == food.name) it.said.timesSaidBefore + 1 else 0 } ?: 0
        val said = SaidFood(food.name, timesSaidBefore = same)
        val item = ReadItem.Found(said, app.mealReader.portion(food, said, null), emptyList())
        gathered[code] = said
        basket.add(listOf(item))
        seen(code)
        candidate = null
        _state.update { it.copy(barcode = null, outcome = ScanState.Outcome.Looking, latest = item, isRepeat = false) }
    }

    private fun seen(code: String) {
        inView = code
        lastSeen = System.currentTimeMillis()
    }

    /** @return whether [code] is in the basket already. Nothing is said about it for as long as the product stays in view. */
    private fun isGathered(code: String): Boolean {
        val item = basket.meal.items.find { it.said == gathered[code] } as? ReadItem.Found ?: return false
        val hasComeBack = code != inView || System.currentTimeMillis() - lastSeen > OUT_OF_VIEW_MS
        seen(code)
        if (hasComeBack) _state.update { it.copy(latest = item, isRepeat = true) }
        return true
    }

    fun logBasket(then: () -> Unit) {
        if (isLogged) return
        isLogged = true
        val target = _target.value
        val now = System.currentTimeMillis()
        val entries = basket.meal.known.mapNotNull { it.toEntry(target.day, target.mealId, now) }
        // Outlives this screen, which closes at once.
        app.scope.launch { writer.addAll(entries, target) }
        then()
    }

    fun setMode(mode: ScanMode) {
        camera.mode = mode
        candidate = null
        steadyReadings = 0
        _state.update { it.copy(mode = mode, outcome = ScanState.Outcome.Looking, label = LabelReading()) }
    }

    /** Called from the camera thread. A code has to be read twice in a row, because single frames can misread a digit. */
    fun onBarcode(code: String) = onMain {
        if (_state.value.outcome != ScanState.Outcome.Looking || _state.value.mode != ScanMode.Barcode) return@onMain
        if (_state.value.isReviewing) return@onMain
        if (code != candidate) candidate = code
        else if (!_state.value.isGathering || !isGathered(code)) lookUp(code)
    }

    fun lookUp(code: String) {
        _state.update { it.copy(barcode = code, outcome = ScanState.Outcome.Searching) }
        viewModelScope.launch {
            val outcome = try {
                val food = app.foods.byBarcode(code)
                if (food != null && _state.value.isGathering) return@launch gather(code, food)
                if (food != null) _result.value = ScanResult.Found(food.key)
                ScanState.Outcome.NotFound
            } catch (_: IOException) {
                ScanState.Outcome.Offline
            } catch (_: SerializationException) {
                ScanState.Outcome.NotFound
            }
            if (_result.value == null) _state.update { it.copy(outcome = outcome) }
        }
    }

    fun scanAnother() {
        candidate = null
        _state.update { it.copy(barcode = null, outcome = ScanState.Outcome.Looking, label = LabelReading(), latest = null, isRepeat = false) }
    }

    /** Merges frames, because glare or a curved pack usually hides a different line in each one. */
    fun onLabel(reading: LabelReading) = onMain {
        if (_state.value.mode != ScanMode.Label || reading.valuesFound < 2 || _result.value != null) return@onMain
        val before = _state.value.label
        val merged = if (reading.isTrustworthy) reading.or(before) else before.takeIf { it.isTrustworthy } ?: reading.or(before)
        _state.update { it.copy(label = merged) }
        steadyReadings = if (reading.isTrustworthy) steadyReadings + 1 else 0
        if (steadyReadings >= 3) useLabel()
    }

    fun useLabel() {
        val code = _state.value.barcode.orEmpty()
        _result.value = ScanResult.Label(draft.copy(barcode = draft.barcode.ifEmpty { code }).filledInFrom(_state.value.label))
    }

    fun resultTaken() {
        _result.value = null
        steadyReadings = 0
        scanAnother()
    }

    private companion object {
        const val OUT_OF_VIEW_MS = 1_500L
    }

    private fun onMain(block: () -> Unit) {
        viewModelScope.launch { block() }
    }

    private fun LabelReading.or(other: LabelReading) = LabelReading(
        kcal ?: other.kcal, protein ?: other.protein, carbs ?: other.carbs, fat ?: other.fat, sugar ?: other.sugar,
        saturates ?: other.saturates, fibre ?: other.fibre, salt ?: other.salt, servingGrams ?: other.servingGrams, isLiquid || other.isLiquid,
    )
}

data class ScanNavigation(
    val back: () -> Unit, val found: (String) -> Unit, val label: (FoodDraft) -> Unit, val photo: (photo: Uri, whatIsInIt: String) -> Unit, val search: () -> Unit,
)

@Composable
fun ScanScreen(viewModel: ScanViewModel, modes: List<ScanMode>, canGather: Boolean, navigation: ScanNavigation) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    LaunchedEffect(result) {
        val current = result ?: return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        viewModel.resultTaken()
        when (current) {
            is ScanResult.Found -> navigation.found(current.foodKey)
            is ScanResult.Label -> navigation.label(current.draft)
        }
    }

    LaunchedEffect(state.latest, state.isRepeat) { if (state.latest != null) haptics.performHapticFeedback(if (state.isRepeat) HapticFeedbackType.Reject else HapticFeedbackType.Confirm) }
    val basket = viewModel.basket.meal
    var leaving by remember { mutableStateOf(false) }
    val leave = { if (basket.items.isEmpty()) navigation.back() else leaving = true }
    BackHandler(enabled = state.isReviewing || basket.items.isNotEmpty()) { if (state.isReviewing) viewModel.review(false) else leave() }
    if (leaving) AppDialog("Leave without adding ${foods(basket.items.size)}?", "Leave", navigation.back, { leaving = false }) {}
    if (state.isReviewing) {
        val target by viewModel.target.collectAsStateWithLifecycle()
        val meals by viewModel.meals.collectAsStateWithLifecycle()
        LaunchedEffect(basket.items.isEmpty()) { if (basket.items.isEmpty()) viewModel.review(false) }
        BasketReview(target, meals, basket, viewModel.basket.actions, viewModel::setMeal, { viewModel.review(false) }) { viewModel.logBasket(navigation.back) }
        return
    }

    fun isAllowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(isAllowed()) }
    var asked by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        asked = true
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = isAllowed() }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(Manifest.permission.CAMERA) }

    if (allowed) {
        // Controls sit on the camera picture, so they use the dark theme in both modes.
        CalCounterTheme(mode = ThemeMode.Dark) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                CameraPreview(viewModel.camera, viewModel::onBarcode, viewModel::onLabel)
                CompositionLocalProvider(LocalContentColor provides Color.White) { Overlay(state, modes, canGather, viewModel, navigation, leave) }
            }
        }
    } else {
        Screen("Scan", navigation.back) {
            EmptyState("CalCounter needs the camera to scan", "Pictures stay on your phone unless you choose Claude for photo estimates.") {
                PrimaryButton(if (asked) "Open settings" else "Allow camera", {
                    if (asked) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    else ask.launch(Manifest.permission.CAMERA)
                })
            }
        }
    }
}

@Composable
private fun Overlay(state: ScanState, modes: List<ScanMode>, canGather: Boolean, viewModel: ScanViewModel, navigation: ScanNavigation, onClose: () -> Unit) {
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { navigation.photo(it, viewModel.wordsForPhoto) } }
    val shutter = ShutterActions(viewModel.camera, { navigation.photo(it, viewModel.wordsForPhoto) }) { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Shade).statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp)) {
            IconAction(R.drawable.ic_close, "Close", onClose)
            Box(Modifier.weight(1f))
            if (viewModel.camera.hasTorch) {
                IconAction(if (viewModel.camera.torchOn) R.drawable.ic_flash_on else R.drawable.ic_flash_off, if (viewModel.camera.torchOn) "Turn light off" else "Turn light on", viewModel.camera::toggleTorch)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            when (state.mode) {
                ScanMode.Barcode -> Frame(Modifier.fillMaxWidth(0.8f).aspectRatio(1.7f))
                ScanMode.Label -> Frame(Modifier.fillMaxWidth(0.86f).aspectRatio(0.8f))
                ScanMode.Photo, ScanMode.Recipe -> Unit
            }
        }
        Column(
            Modifier.fillMaxWidth().background(Shade).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (state.mode) {
                ScanMode.Barcode -> BarcodePanel(
                    state, viewModel.basket.meal,
                    BarcodeActions(
                        readLabel = { viewModel.setMode(ScanMode.Label) }, tryAgain = { state.barcode?.let(viewModel::lookUp) }, another = viewModel::scanAnother, search = navigation.search,
                        gather = if (canGather) viewModel::gather else null, review = { viewModel.review(true) },
                    ),
                )
                ScanMode.Label -> LabelPanel(state.label, viewModel::useLabel)
                ScanMode.Photo -> PhotoPanel(viewModel.wordsForPhoto, { viewModel.wordsForPhoto = it }, shutter)
                ScanMode.Recipe -> {
                    PhotoAdvice("Get all the ingredients in view", "Hold the phone straight above the page, in good light.")
                    Shutter(shutter)
                }
            }
            // The other modes lead away from here, and what has been gathered would be lost.
            if (modes.size > 1 && viewModel.basket.meal.items.isEmpty()) Choice(modes.map { it.label }, modes.indexOf(state.mode), onPanel = true) { viewModel.setMode(modes[it]) }
        }
    }
}

private val Shade = Color.Black.copy(alpha = 0.72f)

@Composable
private fun Frame(modifier: Modifier) = Canvas(modifier) {
    val line = 4.dp.toPx()
    val arm = 34.dp.toPx()
    val corner = 22.dp.toPx()
    // Four corners rather than a box, so the code stays the clearest thing in the picture.
    for (x in listOf(0f, 1f)) for (y in listOf(0f, 1f)) {
        val path = Path().apply {
            moveTo(0f, arm + corner)
            lineTo(0f, corner)
            quadraticTo(0f, 0f, corner, 0f)
            lineTo(arm + corner, 0f)
        }
        withTransform({
            translate(x * size.width, y * size.height)
            scale(if (x == 0f) 1f else -1f, if (y == 0f) 1f else -1f, Offset.Zero)
        }) { drawPath(path, Color.White, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

data class BarcodeActions(
    val readLabel: () -> Unit = {}, val tryAgain: () -> Unit = {}, val another: () -> Unit = {}, val search: () -> Unit = {}, val review: () -> Unit = {},
    val gather: ((Boolean) -> Unit)? = null,
)

@Composable
fun BarcodePanel(state: ScanState, basket: ReadMeal, actions: BarcodeActions) {
    val alternatives = @Composable {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Scan another", actions.another, Modifier.weight(1f))
            if (basket.items.isEmpty()) SecondaryButton("Search by name", actions.search, Modifier.weight(1f))
        }
    }
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (state.outcome) {
            ScanState.Outcome.Looking -> Looking(state, basket, actions)
            ScanState.Outcome.Searching -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp, color = Color.White)
                Text("Looking up ${state.barcode}")
            }
            ScanState.Outcome.NotFound -> {
                Text("${state.barcode} isn't in the database", style = MaterialTheme.typography.titleMedium)
                if (basket.items.isEmpty()) {
                    Text("Read its nutrition label once and it will be found every time after that.", style = MaterialTheme.typography.bodyMedium)
                    PrimaryButton("Read the label", actions.readLabel, Modifier.fillMaxWidth(), icon = R.drawable.ic_document_scanner)
                } else {
                    Text("Leave it for now. Scanned by itself later, you can read its label.", style = MaterialTheme.typography.bodyMedium)
                }
                alternatives()
            }
            ScanState.Outcome.Offline -> {
                Text("Not on this phone, and there's no connection to look online", style = MaterialTheme.typography.titleMedium)
                PrimaryButton("Try again", actions.tryAgain, Modifier.fillMaxWidth())
                alternatives()
            }
        }
        if (basket.items.isNotEmpty() && state.outcome != ScanState.Outcome.Searching) PrimaryButton("Review ${foods(basket.items.size)}, ${energy(basket.kcal)}", actions.review, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Looking(state: ScanState, basket: ReadMeal, actions: BarcodeActions) {
    val latest = state.latest
    if (latest != null) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (state.isRepeat) "Already added" else "Added", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(latest.portion.food.title(), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${latest.portion.amountText()}, ${energy(latest.portion.nutrients.kcal)}", style = MaterialTheme.typography.bodyMedium)
            latest.portion.food.doubtText()?.let { Text("$it Check yours.", style = MaterialTheme.typography.bodyMedium) }
        }
        return
    }
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(if (basket.items.isEmpty()) "Point at the barcode" else "Point at the next barcode", style = MaterialTheme.typography.titleMedium)
        if (basket.items.isEmpty() && actions.gather != null) ToggleChip("Several in a row", state.isGathering, actions.gather)
    }
}

@Composable
fun BasketReview(
    target: Target, meals: List<MealSlotEntity>, basket: ReadMeal, actions: ReadActions, onMeal: (MealSlotEntity) -> Unit, onBack: () -> Unit, onLog: () -> Unit,
) = PanelScreen({ TargetBar(target, meals, onBack, onMeal) }, bottom = { LogMealButton(basket, onLog) }) { ReadMealList(basket, actions, Modifier.weight(1f)) }

@Composable
private fun LabelPanel(reading: LabelReading, onUse: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (reading.valuesFound == 0) "Fill the frame with the nutrition table" else "Hold steady", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            Value("kcal", reading.kcal, Modifier.weight(1f))
            Value("Fat", reading.fat, Modifier.weight(1f))
            Value("Carbs", reading.carbs, Modifier.weight(1f))
            Value("Protein", reading.protein, Modifier.weight(1f))
        }
        AnimatedVisibility(reading.valuesFound >= 2) {
            SecondaryButton(if (reading.per100 != null) "Use these values" else "Use these and type the rest", onUse, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Value(label: String, value: Double?, modifier: Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.small, color = if (value != null) MaterialTheme.colorScheme.primaryContainer else Color.White.copy(alpha = 0.12f), contentColor = Color.White) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(value?.let(Amounts::format) ?: "–", style = Figures.Small, maxLines = 1)
        }
    }
}

private class ShutterActions(val camera: CameraController, val photo: (Uri) -> Unit, val gallery: () -> Unit)

@Composable
private fun PhotoPanel(words: String, onWords: (String) -> Unit, shutter: ShutterActions) {
    val listen = rememberSpeechInputOrNull("Say what's in the photo") { heard -> heard.firstOrNull()?.let(onWords) }
    PhotoAdvice(
        words.ifEmpty { "Get all of it in view, packs from the front" },
        when {
            words.isNotEmpty() -> "Now take the photo, to find their brand and size."
            listen != null -> "For the best result, tap the microphone first and say what it is."
            else -> "For the best result, name the foods on the next screen."
        },
    )
    Shutter(shutter) { if (listen != null) IconAction(R.drawable.ic_mic, "Say what's in the photo", listen) }
}

@Composable
private fun PhotoAdvice(title: String, body: String) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(body, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
}

@Composable
private fun Shutter(actions: ShutterActions, end: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    if (failed) Text("The camera didn't take that. Try again.", style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { IconAction(R.drawable.ic_photo_library, "Choose a photo", actions.gallery) }
        Box(
            Modifier.size(74.dp).border(4.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape)
                .background(if (busy) Color.Gray else Color.White)
                .clickable(enabled = !busy, role = Role.Button) {
                    busy = true
                    failed = false
                    scope.launch {
                        try {
                            actions.photo(Uri.fromFile(actions.camera.takePhoto(context)))
                        } catch (_: ImageCaptureException) {
                            failed = true
                        } finally {
                            busy = false
                        }
                    }
                }
                .semantics { contentDescription = "Take photo" },
        )
        Box(Modifier.weight(1f), Alignment.CenterEnd) { end() }
    }
}
