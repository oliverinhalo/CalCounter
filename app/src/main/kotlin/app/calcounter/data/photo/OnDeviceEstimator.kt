package app.calcounter.data.photo

import app.calcounter.domain.PhotoItem
import app.calcounter.domain.PhotoPrompt
import app.calcounter.domain.PhotoReplyParser
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.ImagePart
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest

/** Estimates with Gemini Nano on the phone. Free, private and works offline once the model is installed. */
class OnDeviceEstimator : PhotoEstimator {
    override suspend fun estimate(request: PhotoRequest, progress: (String) -> Unit): List<PhotoItem> {
        val model = Generation.getClient()
        try {
            prepare(model, progress)
            progress("Looking at your plate")
            val prompt = PhotoPrompt.build(request.plateCm, request.note) + "\n" + PhotoPrompt.JSON_FORMAT
            val content = generateContentRequest(ImagePart(request.photo.scaledTo(MAX_SIDE)), TextPart(prompt)) {
                temperature = 0.1f
                topK = 10
                candidateCount = 1
            }
            val reply = model.generateContent(content).candidates.firstOrNull()?.text.orEmpty()
            return PhotoReplyParser.parse(reply)
        } catch (e: GenAiException) {
            throw EstimateException("The on-device model couldn't read this photo. Try again, or switch to Claude in Settings.", e)
        } catch (e: IllegalArgumentException) {
            throw EstimateException("The on-device model gave an answer that made no sense. Try a clearer photo from above.", e)
        } finally {
            model.close()
        }
    }

    private suspend fun prepare(model: GenerativeModel, progress: (String) -> Unit) {
        when (model.checkStatus()) {
            FeatureStatus.AVAILABLE -> return
            FeatureStatus.UNAVAILABLE ->
                throw EstimateException("This phone has no on-device model. Add a Claude key in Settings to estimate from photos.")
        }
        var total = 0L
        model.download().collect { status ->
            when (status) {
                is DownloadStatus.DownloadStarted -> {
                    total = status.bytesToDownload
                    progress("Downloading the on-device model")
                }
                is DownloadStatus.DownloadProgress ->
                    if (total > 0) progress("Downloading the on-device model, ${status.totalBytesDownloaded * 100 / total}%")
                is DownloadStatus.DownloadFailed ->
                    throw EstimateException("The on-device model didn't download. Check your connection and try again.", status.e)
                else -> Unit
            }
        }
    }

    private companion object {
        const val MAX_SIDE = 1024
    }
}
