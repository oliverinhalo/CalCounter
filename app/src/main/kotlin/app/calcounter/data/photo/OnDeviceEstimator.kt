package app.calcounter.data.photo

import android.graphics.Bitmap
import app.calcounter.domain.PhotoQuestion
import app.calcounter.domain.SeenFood
import app.calcounter.domain.ShortPhotoReply
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.ImagePart
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.delay

class OnDeviceEstimator : PhotoEstimator {
    override suspend fun estimate(photo: Bitmap, question: PhotoQuestion, progress: (String) -> Unit): List<SeenFood> {
        val model = Generation.getClient()
        try {
            prepare(model, progress)
            progress("Looking at the photo")
            val content = generateContentRequest(ImagePart(photo.scaledDownTo(MAX_SIDE)), TextPart(question.inShort())) {
                temperature = 0.1f
                topK = 10
                candidateCount = 1
            }
            return ShortPhotoReply.parse(answer(model, content), question.named.size)
        } catch (e: GenAiException) {
            throw EstimateException(describe(e.errorCode), e)
        } finally {
            model.close()
        }
    }

    private suspend fun answer(model: GenerativeModel, content: GenerateContentRequest): String {
        repeat(TRIES_WHILE_BUSY) { tried ->
            try {
                return model.generateContent(content).candidates.firstOrNull()?.text.orEmpty()
            } catch (e: GenAiException) {
                if (e.errorCode != GenAiException.ErrorCode.BUSY || tried == TRIES_WHILE_BUSY - 1) throw e
                delay(e.retryDelay.toMillis().takeIf { it in 1..LONGEST_WAIT_MS } ?: (FIRST_WAIT_MS shl tried))
            }
        }
        error("The last try either answers or throws")
    }

    private fun describe(errorCode: Int): String = when (errorCode) {
        GenAiException.ErrorCode.BUSY -> "The phone's model is busy. Try again in a moment."
        GenAiException.ErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED -> "The phone's model has done all it may for now, to spare the battery."
        GenAiException.ErrorCode.NOT_ENOUGH_DISK_SPACE -> "The phone's model needs more free storage."
        GenAiException.ErrorCode.NEEDS_SYSTEM_UPDATE, GenAiException.ErrorCode.AICORE_INCOMPATIBLE -> "The phone's model needs a system update first."
        else -> "The phone's model couldn't read this photo."
    }

    private suspend fun prepare(model: GenerativeModel, progress: (String) -> Unit) {
        when (model.checkStatus()) {
            FeatureStatus.AVAILABLE -> return
            FeatureStatus.UNAVAILABLE ->
                throw EstimateException("This phone has no model that can look at photos. Settings has another one that can.")
        }
        var total = 0L
        model.download().collect { status ->
            when (status) {
                is DownloadStatus.DownloadStarted -> {
                    total = status.bytesToDownload
                    progress("Downloading the phone's model")
                }
                is DownloadStatus.DownloadProgress ->
                    if (total > 0) progress("Downloading the phone's model, ${status.totalBytesDownloaded * 100 / total}%")
                is DownloadStatus.DownloadFailed ->
                    throw EstimateException("The phone's model didn't download. Check your connection and try again.", status.e)
                else -> Unit
            }
        }
    }

    private companion object {
        const val MAX_SIDE = 1024
        const val TRIES_WHILE_BUSY = 4
        const val FIRST_WAIT_MS = 700L
        const val LONGEST_WAIT_MS = 10_000L
    }
}
