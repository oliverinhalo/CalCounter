package app.calcounter.data.photo

import android.graphics.Bitmap
import app.calcounter.domain.PhotoItem

/** A failure with a message that can be shown as it is. */
open class EstimateException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class PhotoRequest(val photo: Bitmap, val plateCm: Int, val note: String)

/** @param progress a short status line such as "Downloading the on-device model, 40%". */
fun interface PhotoEstimator {
    suspend fun estimate(request: PhotoRequest, progress: (String) -> Unit): List<PhotoItem>
}
