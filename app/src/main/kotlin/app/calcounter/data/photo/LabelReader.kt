package app.calcounter.data.photo

import android.graphics.Bitmap
import app.calcounter.domain.LabelParser
import app.calcounter.domain.LabelReading
import app.calcounter.domain.TextBox
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Reads nutrition labels with on-device text recognition. */
class LabelReader {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun read(photo: Bitmap): LabelReading = read(InputImage.fromBitmap(photo, 0))

    suspend fun read(image: InputImage): LabelReading = LabelParser.parseBoxes(recognizer.process(image).await().boxes())

    private fun Text.boxes(): List<TextBox> = textBlocks.flatMap { it.lines }.mapNotNull { line ->
        line.boundingBox?.let { TextBox(line.text, it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) }
    }
}

suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
