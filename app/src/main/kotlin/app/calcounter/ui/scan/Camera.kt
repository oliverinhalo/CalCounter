package app.calcounter.ui.scan

import android.content.Context
import android.util.Size
import androidx.annotation.Keep
import androidx.annotation.OptIn
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.calcounter.data.photo.LabelReader
import app.calcounter.data.photo.await
import app.calcounter.domain.LabelReading
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.io.File
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

@Keep
enum class ScanMode(val label: String) { Barcode("Barcode"), Label("Label"), Photo("Photo") }

/** Owns the camera while the scan screen is open. */
class CameraController(private val labels: LabelReader) {
    var request by mutableStateOf<SurfaceRequest?>(null)
        private set
    var hasTorch by mutableStateOf(false)
        private set
    var torchOn by mutableStateOf(false)
        private set

    /** Which reading is wanted from the preview. Read on the analysis thread for every frame. */
    @Volatile var mode: ScanMode = ScanMode.Barcode

    private var camera: Camera? = null
    private val barcodes by lazy {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E).build(),
        )
    }
    private val preview = Preview.Builder().build().apply { setSurfaceProvider { request = it } }
    private val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
        .setResolutionSelector(resolution(2400, 1800)).build()

    /** Runs the camera until cancelled. */
    suspend fun run(context: Context, owner: LifecycleOwner, onBarcode: (String) -> Unit, onLabel: (LabelReading) -> Unit) {
        val executor = Executors.newSingleThreadExecutor()
        val screen = currentCoroutineContext()
        // 1080p is enough to read the small print of a nutrition table; older frames are dropped, never queued.
        val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(resolution(1920, 1080)).build()
        analysis.setAnalyzer(executor) { frame ->
            // Outlives the screen on purpose. ML Kit reads the frame's own memory, which is freed once the frame is closed:
            // closing it early, when the screen goes away in the middle of a reading, crashes the app.
            CoroutineScope(Dispatchers.Default).launch {
                frame.use { analyse(it, { code -> if (screen.isActive) onBarcode(code) }, { label -> if (screen.isActive) onLabel(label) }) }
            }
        }
        val provider = ProcessCameraProvider.awaitInstance(context)
        try {
            provider.unbindAll()
            camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis, capture).also {
                hasTorch = it.cameraInfo.hasFlashUnit()
            }
            awaitCancellation()
        } finally {
            provider.unbindAll()
            analysis.clearAnalyzer()
            executor.shutdown()
            camera = null
            torchOn = false
        }
    }

    @OptIn(ExperimentalGetImage::class)
    private suspend fun analyse(frame: ImageProxy, onBarcode: (String) -> Unit, onLabel: (LabelReading) -> Unit) {
        try {
            val image = InputImage.fromMediaImage(frame.image ?: return, frame.imageInfo.rotationDegrees)
            when (mode) {
                ScanMode.Barcode -> barcodes.process(image).await().firstNotNullOfOrNull { it.rawValue }?.let(onBarcode)
                ScanMode.Label -> onLabel(labels.read(image))
                ScanMode.Photo -> Unit
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A single unreadable frame doesn't matter; the next one arrives in a few milliseconds.
        }
    }

    fun toggleTorch() {
        torchOn = !torchOn
        camera?.cameraControl?.enableTorch(torchOn)
    }

    fun focus(x: Float, y: Float) {
        val point = SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(x, y)
        camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
    }

    /** @throws ImageCaptureException when the camera fails. */
    suspend fun takePhoto(context: Context): File {
        val folder = File(context.cacheDir, "photos").apply { mkdirs() }
        // Only the photo being worked on is kept.
        folder.listFiles()?.forEach { it.delete() }
        val file = File(folder, "${System.currentTimeMillis()}.jpg")
        suspendCancellableCoroutine { continuation ->
            capture.takePicture(
                ImageCapture.OutputFileOptions.Builder(file).build(), Runnable::run,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) = continuation.resume(Unit)
                    override fun onError(exception: ImageCaptureException) = continuation.resumeWithException(exception)
                },
            )
        }
        return file
    }

    private fun resolution(width: Int, height: Int) = ResolutionSelector.Builder()
        .setResolutionStrategy(ResolutionStrategy(Size(width, height), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()
}

@Composable
fun CameraPreview(controller: CameraController, onBarcode: (String) -> Unit, onLabel: (LabelReading) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(controller, owner) { controller.run(context, owner, onBarcode, onLabel) }
    var tapped by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(tapped) { tapped?.let { controller.focus(it.x, it.y) } }
    controller.request?.let { request ->
        CameraXViewfinder(
            request,
            modifier.fillMaxSize().pointerInput(Unit) {
                detectTapGestures { tap ->
                    // The sensor is mounted sideways: a portrait tap maps onto it turned by 90 degrees.
                    tapped = Offset(tap.y / size.height, 1 - tap.x / size.width)
                }
            },
        )
    }
}
