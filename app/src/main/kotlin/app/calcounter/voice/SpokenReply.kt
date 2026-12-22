package app.calcounter.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.ui.inWords
import app.calcounter.ui.labelInside
import app.calcounter.ui.lowercaseFirst
import app.calcounter.ui.number
import app.calcounter.ui.shortName
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Speaks with the phone's own voice, for when nobody is looking at it. */
class SpokenReply(context: Context) {
    private val ready = CompletableDeferred<Boolean>()
    private val audio = context.getSystemService(AudioManager::class.java)
    private val voice = TextToSpeech(context.applicationContext) { ready.complete(it == TextToSpeech.SUCCESS) }

    /** Returns when it has been said. A phone on silent or vibrate stays quiet. */
    suspend fun say(text: String) {
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        withTimeoutOrNull(LONGEST_MS) {
            if (!ready.await()) return@withTimeoutOrNull
            voice.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            // The words are English, whatever language the phone is in.
            if (Locale.getDefault().language != Locale.ENGLISH.language) voice.setLanguage(Locale.UK)
            suspendCancellableCoroutine { waiting ->
                fun finish() {
                    if (waiting.isActive) waiting.resume(Unit)
                }
                voice.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String) = Unit
                    override fun onDone(id: String) = finish()
                    @Deprecated("Replaced by the one with a code, but still abstract") override fun onError(id: String) = finish()
                    override fun onError(id: String, code: Int) = finish()
                    override fun onStop(id: String, interrupted: Boolean) = finish()
                })
                waiting.invokeOnCancellation { voice.stop() }
                if (voice.speak(text, TextToSpeech.QUEUE_FLUSH, null, "reply") == TextToSpeech.ERROR) finish()
            }
        }
    }

    fun close() = voice.shutdown()

    private companion object {
        const val LONGEST_MS = 12_000L
    }
}

/** "Added sirloin steak and oven chips to dinner, 840 calories. 510 left for today." */
fun LoggedWords.inWords(unit: EnergyUnit): String {
    val names = entries.map { it.name.shortName() }
    val what = if (names.size <= MOST_NAMES) names.inWords() else "${names.size} foods"
    val day = day.labelInside()
    val energy = if (unit == EnergyUnit.Kj) "kilojoules" else "calories"
    return "Added $what to ${meal.name.lowercaseFirst()}, ${unit.number(kcal)} $energy. ${unit.number(abs(left))} ${if (left < 0) "over" else "left"} for $day."
}

/** More than this is quicker to read than to listen to. */
private const val MOST_NAMES = 4
