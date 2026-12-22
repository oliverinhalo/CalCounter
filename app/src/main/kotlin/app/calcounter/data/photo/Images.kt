package app.calcounter.data.photo

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun Bitmap.scaledDownTo(maxSide: Int): Bitmap {
    val longerSide = maxOf(width, height)
    if (longerSide <= maxSide) return this
    val scale = maxSide.toFloat() / longerSide
    return Bitmap.createScaledBitmap(this, (width * scale).roundToInt().coerceAtLeast(1), (height * scale).roundToInt().coerceAtLeast(1), true)
}

/** The decoder also turns the photo the right way up. */
suspend fun ContentResolver.loadPhotoOrNull(uri: Uri, maxSide: Int = 2048): Bitmap? = withContext(Dispatchers.IO) {
    try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(this@loadPhotoOrNull, uri)) { decoder, info, _ ->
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
