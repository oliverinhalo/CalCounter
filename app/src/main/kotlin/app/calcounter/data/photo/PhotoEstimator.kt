package app.calcounter.data.photo

import android.graphics.Bitmap
import app.calcounter.domain.PhotoQuestion
import app.calcounter.domain.SeenFood

/** A failure with a message that can be shown as it is. */
open class EstimateException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** @param progress a short status line such as "Downloading the on-device model, 40%". */
fun interface PhotoEstimator {
    suspend fun estimate(photo: Bitmap, question: PhotoQuestion, progress: (String) -> Unit): List<SeenFood>
}
