package app.calcounter.data.photo

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Returns this bitmap, or a copy whose longer side is [maxSide] pixels. */
fun Bitmap.scaledTo(maxSide: Int): Bitmap {
    val longest = maxOf(width, height)
    if (longest <= maxSide) return this
    val scale = maxSide.toFloat() / longest
    return Bitmap.createScaledBitmap(this, (width * scale).roundToInt().coerceAtLeast(1), (height * scale).roundToInt().coerceAtLeast(1), true)
}

/** Decodes at reduced size, already turned the right way up. Returns null for files that aren't readable images. */
suspend fun ContentResolver.loadPhoto(uri: Uri, maxSide: Int = 2048): Bitmap? = withContext(Dispatchers.IO) {
    try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(this@loadPhoto, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > maxSide) decoder.setTargetSampleSize((longest + maxSide - 1) / maxSide)
        }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
}
