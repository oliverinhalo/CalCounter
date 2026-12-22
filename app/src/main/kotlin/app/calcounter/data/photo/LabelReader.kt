package app.calcounter.data.photo

import android.graphics.Bitmap
import app.calcounter.domain.LabelParser
import app.calcounter.domain.LabelReading
import app.calcounter.domain.TextBox
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

class LabelReader {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun read(photo: Bitmap): LabelReading = read(InputImage.fromBitmap(photo, 0))

    suspend fun read(image: InputImage): LabelReading = LabelParser.parseBoxes(recognizer.process(image).await().boxes())

    /** Nothing when the text can't be read, because it is only one of several clues. */
    suspend fun textOn(photo: Bitmap): List<TextBox> = try {
        recognizer.process(InputImage.fromBitmap(photo, 0)).await().boxes()
    } catch (_: MlKitException) {
        emptyList()
    }

    private fun Text.boxes(): List<TextBox> = textBlocks.flatMap { it.lines }.mapNotNull { line ->
        line.boundingBox?.let { TextBox(line.text, it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) }
    }
}

suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
