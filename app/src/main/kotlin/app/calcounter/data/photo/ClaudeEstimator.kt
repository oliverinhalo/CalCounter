package app.calcounter.data.photo

import android.graphics.Bitmap
import android.util.Base64
import app.calcounter.data.settings.ClaudeModel
import app.calcounter.domain.PhotoItem
import app.calcounter.domain.PhotoPrompt
import app.calcounter.domain.PhotoReplyParser
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Estimates with Claude, using the user's own API key.
 *
 * This is one request, so it goes over the app's existing HTTP client: the official Java SDK would add several
 * megabytes of reflection-based code to an app whose main feature is starting instantly.
 */
class ClaudeEstimator(
    client: OkHttpClient,
    private val apiKey: () -> String?,
    private val model: suspend () -> String,
) : PhotoEstimator {
    private val client = client.newBuilder().readTimeout(120, TimeUnit.SECONDS).callTimeout(150, TimeUnit.SECONDS).build()

    override suspend fun estimate(request: PhotoRequest, progress: (String) -> Unit): List<PhotoItem> {
        val key = apiKey() ?: throw EstimateException("Add your Claude API key in Settings first.")
        progress("Asking Claude")
        val body = requestBody(model(), PhotoPrompt.build(request.plateCm, request.note), encode(request.photo))
        val call = Request.Builder().url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", key)
            .header("anthropic-version", "2026-10-21")
            .apply { if ("fallbacks" in body) header("anthropic-beta", "server-side-fallback-2026-07-01") }
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        return try {
            readReply(send(call))
        } catch (_: SchemaMissedException) {
            // The model broke off because its answer didn't fit the schema; asking again usually works.
            readReply(send(call))
        }
    }

    private suspend fun send(call: Request): String = try {
        runInterruptible(Dispatchers.IO) {
            client.newCall(call).execute().use { response ->
                if (!response.isSuccessful) throw EstimateException(describe(response.code))
                response.body.string()
            }
        }
    } catch (e: IOException) {
        throw EstimateException("Couldn't reach Claude. Check your connection and try again.", e)
    }

    private class SchemaMissedException : EstimateException(UNREADABLE)

    private fun encode(photo: Bitmap): String {
        val jpeg = ByteArrayOutputStream().also { photo.scaledTo(MAX_SIDE).compress(Bitmap.CompressFormat.JPEG, 88, it) }
        return Base64.encodeToString(jpeg.toByteArray(), Base64.NO_WRAP)
    }

    companion object {
        private const val MAX_SIDE = 1568

        private fun describe(code: Int) = when (code) {
            401, 403 -> "Claude rejected the API key. Check it in Settings."
            400 -> "Claude couldn't accept this request. Your account may be out of credit."
            413 -> "The photo is too large to send."
            429 -> "Claude is limiting requests on your key. Wait a minute and try again."
            in 500..599 -> "Claude is busy right now. Try again in a moment."
            else -> "Claude replied with error $code."
        }

        internal fun requestBody(model: String, prompt: String, jpegBase64: String): JsonObject = buildJsonObject {
            put("model", model)
            put("max_tokens", 16000)
            // If the model's safety checks stop a harmless food photo, the API retries it on another model by itself.
            if (model != ClaudeModel.Haiku.id) put("fallbacks", "default")
            putJsonObject("output_config") {
                put("effort", "medium")
                putJsonObject("format") {
                    put("type", "json_schema")
                    put("schema", schema)
                }
            }
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("content") {
                        addJsonObject {
                            put("type", "image")
                            putJsonObject("source") {
                                put("type", "base64")
                                put("media_type", "image/jpeg")
                                put("data", jpegBase64)
                            }
                        }
                        addJsonObject {
                            put("type", "text")
                            put("text", prompt)
                        }
                    }
                }
            }
        }

        private val schema = buildJsonObject {
            put("type", "object")
            putJsonObject("properties") {
                putJsonObject("items") {
                    put("type", "array")
                    putJsonObject("items") {
                        put("type", "object")
                        putJsonObject("properties") {
                            listOf("name", "search_term").forEach { putJsonObject(it) { put("type", "string") } }
                            putJsonObject("cooked") { put("type", "boolean") }
                            numbers.forEach { putJsonObject(it) { put("type", "number") } }
                        }
                        putJsonArray("required") { (listOf("name", "search_term", "cooked") + numbers).forEach { add(it) } }
                        put("additionalProperties", false)
                    }
                }
            }
            putJsonArray("required") { add("items") }
            put("additionalProperties", false)
        }

        private val numbers: List<String>
            get() = listOf("grams_low", "grams", "grams_high", "kcal_per_100g", "protein_per_100g", "carbs_per_100g", "fat_per_100g")

        internal fun readReply(reply: String): List<PhotoItem> = try {
            val message = Json.parseToJsonElement(reply).jsonObject
            when (message["stop_reason"]?.jsonPrimitive?.contentOrNull) {
                "end_turn" -> Unit
                "schema_enforcement_failed" -> throw SchemaMissedException()
                "refusal" -> throw EstimateException("Claude declined to look at this photo.")
                else -> throw EstimateException("Claude's answer was cut short. Try again.")
            }
            val text = message.getValue("content").jsonArray.map { it.jsonObject }
                .last { it["type"]?.jsonPrimitive?.contentOrNull == "text" }.getValue("text").jsonPrimitive.content
            PhotoReplyParser.parse(text)
        } catch (e: SerializationException) {
            throw EstimateException(UNREADABLE, e)
        } catch (e: IllegalArgumentException) {
            throw EstimateException(UNREADABLE, e)
        } catch (e: NoSuchElementException) {
            throw EstimateException(UNREADABLE, e)
        }

        private const val UNREADABLE = "Claude's answer couldn't be read. Try again."
    }
}
