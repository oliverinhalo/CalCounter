package app.calcounter.ui.scan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.data.settings.ThemeMode
import app.calcounter.domain.Amounts
import app.calcounter.domain.LabelReading
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.IconAction
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.components.Choice
import app.calcounter.ui.food.FoodDraft
import app.calcounter.ui.theme.CalCounterTheme
import app.calcounter.ui.theme.Figures
import com.google.mlkit.vision.barcode.common.Barcode
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

data class ScanState(
    val mode: ScanMode,
    /** The barcode being looked up or not found. */
    val barcode: String? = null,
    val outcome: Outcome = Outcome.Looking,
    val label: LabelReading = LabelReading(),
) {
    enum class Outcome { Looking, Searching, NotFound, Offline }
}

sealed interface ScanResult {
    data class Found(val foodKey: String) : ScanResult
    data class Label(val draft: FoodDraft) : ScanResult
}

class ScanViewModel(private val app: AppContainer, mode: ScanMode, private val draft: FoodDraft) : ViewModel() {
    private val _state = MutableStateFlow(ScanState(mode))
    val state: StateFlow<ScanState> = _state
    private val _result = MutableStateFlow<ScanResult?>(null)

    /** Set once; the screen then moves on. */
    val result: StateFlow<ScanResult?> = _result
    val camera = CameraController(app.labelReader)

    private var candidate: String? = null
    private var steadyReadings = 0

    init {
        camera.mode = mode
    }

    fun setMode(mode: ScanMode) {
        camera.mode = mode
        candidate = null
        steadyReadings = 0
        _state.update { ScanState(mode, barcode = it.barcode) }
    }

    /** Called from the camera thread. A code has to be read twice in a row, because single frames can misread a digit. */
    fun onBarcode(code: String) = onMain {
        if (_state.value.outcome != ScanState.Outcome.Looking || _state.value.mode != ScanMode.Barcode) return@onMain
        if (code == candidate) lookUp(code) else candidate = code
    }

    fun lookUp(code: String) {
        _state.update { it.copy(barcode = code, outcome = ScanState.Outcome.Searching) }
        viewModelScope.launch {
            val outcome = try {
                val food = app.foods.byBarcode(code)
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
        _state.update { ScanState(it.mode) }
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
        _result.value = ScanResult.Label(draft.copy(barcode = draft.barcode.ifEmpty { code }).with(_state.value.label))
    }

    fun resultTaken() {
        _result.value = null
        steadyReadings = 0
        scanAnother()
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
    val back: () -> Unit, val found: (String) -> Unit, val label: (FoodDraft) -> Unit, val photo: (Uri) -> Unit, val search: () -> Unit,
)

@Composable
fun ScanScreen(viewModel: ScanViewModel, modes: List<ScanMode>, navigation: ScanNavigation) {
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
                CompositionLocalProvider(LocalContentColor provides Color.White) { Overlay(state, modes, viewModel, navigation) }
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
private fun Overlay(state: ScanState, modes: List<ScanMode>, viewModel: ScanViewModel, navigation: ScanNavigation) {
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(navigation.photo) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Shade).statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp)) {
            IconAction(R.drawable.ic_close, "Close", navigation.back)
            Box(Modifier.weight(1f))
            if (viewModel.camera.hasTorch) {
                IconAction(if (viewModel.camera.torchOn) R.drawable.ic_flash_on else R.drawable.ic_flash_off, if (viewModel.camera.torchOn) "Turn light off" else "Turn light on", viewModel.camera::toggleTorch)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            when (state.mode) {
                ScanMode.Barcode -> Frame(Modifier.fillMaxWidth(0.8f).aspectRatio(1.7f))
                ScanMode.Label -> Frame(Modifier.fillMaxWidth(0.86f).aspectRatio(0.8f))
                ScanMode.Photo -> Unit
            }
        }
        Column(
            Modifier.fillMaxWidth().background(Shade).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (state.mode) {
                ScanMode.Barcode -> BarcodePanel(state, viewModel, navigation)
                ScanMode.Label -> LabelPanel(state.label, viewModel::useLabel)
                ScanMode.Photo -> PhotoPanel(viewModel.camera, navigation.photo) {
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
            Choice(modes.map { it.label }, modes.indexOf(state.mode), onPanel = true) { viewModel.setMode(modes[it]) }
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

@Composable
private fun BarcodePanel(state: ScanState, viewModel: ScanViewModel, navigation: ScanNavigation) {
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (state.outcome) {
            ScanState.Outcome.Looking -> Text("Point at the barcode", style = MaterialTheme.typography.titleMedium)
            ScanState.Outcome.Searching -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp, color = Color.White)
                Text("Looking up ${state.barcode}")
            }
            ScanState.Outcome.NotFound -> {
                Text("${state.barcode} isn't in the database", style = MaterialTheme.typography.titleMedium)
                Text("Read its nutrition label once and it will be found every time after that.", style = MaterialTheme.typography.bodyMedium)
                PrimaryButton("Read the label", { viewModel.setMode(ScanMode.Label) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_document_scanner)
                Alternatives(viewModel, navigation)
            }
            ScanState.Outcome.Offline -> {
                Text("Not on this phone, and there's no connection to look online", style = MaterialTheme.typography.titleMedium)
                PrimaryButton("Try again", { state.barcode?.let(viewModel::lookUp) }, Modifier.fillMaxWidth())
                Alternatives(viewModel, navigation)
            }
        }
    }
}

@Composable
private fun Alternatives(viewModel: ScanViewModel, navigation: ScanNavigation) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SecondaryButton("Scan another", viewModel::scanAnother, Modifier.weight(1f))
        SecondaryButton("Search by name", navigation.search, Modifier.weight(1f))
    }
}

/** Ticks values off as they are read, so it's clear when to move closer or tilt the pack. */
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

@Composable
private fun PhotoPanel(camera: CameraController, onPhoto: (Uri) -> Unit, onGallery: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Text(
        if (failed) "The camera didn't take that. Try again." else "Hold the phone at an angle with the whole plate in view",
        style = MaterialTheme.typography.titleMedium,
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { IconAction(R.drawable.ic_photo_library, "Choose a photo", onGallery) }
        Box(
            Modifier.size(74.dp).border(4.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape)
                .background(if (busy) Color.Gray else Color.White)
                .clickable(enabled = !busy, role = Role.Button) {
                    busy = true
                    scope.launch {
                        try {
                            onPhoto(Uri.fromFile(camera.takePhoto(context)))
                        } catch (_: ImageCaptureException) {
                            failed = true
                        } finally {
                            busy = false
                        }
                    }
                }
                .semantics { contentDescription = "Take photo" },
        )
        Box(Modifier.weight(1f))
    }
}
