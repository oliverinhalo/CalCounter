package app.calcounter.data.remote

import app.calcounter.BuildConfig
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.HashingSink
import okio.buffer
import okio.sink

/** @property notes what's new, as written on GitHub: lines, lists with "- " and `**bold**`. */
data class AppUpdate(val version: String, val notes: String, val page: String, val apk: String, val bytes: Long, val sha256: String?)

class Updates(private val client: OkHttpClient, private val latest: String = BuildConfig.LATEST_RELEASE) {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class Release(@SerialName("tag_name") val tag: String, @SerialName("html_url") val page: String, val body: String? = null, val assets: List<Asset> = emptyList())

    @Serializable
    private data class Asset(val name: String, @SerialName("browser_download_url") val url: String, val size: Long, val digest: String? = null)

    /** @throws IOException when offline, or when GitHub's reply makes no sense. */
    suspend fun newerVersion(): AppUpdate? = runInterruptible(Dispatchers.IO) {
        get(latest) { response ->
            val hasNoReleaseYet = response.code == 404
            if (hasNoReleaseYet) return@get null
            val release = read(response.orThrow().body.string())
            val version = release.tag.removePrefix("v").takeIf { VERSION.matches(it) && isNewer(it, BuildConfig.VERSION_NAME) } ?: return@get null
            val apk = release.assets.firstOrNull { it.name.endsWith(".apk") } ?: return@get null
            AppUpdate(version, release.body.orEmpty().substringBefore(HOW_TO_INSTALL).trim(), release.page, apk.url, apk.size, apk.digest?.substringAfter("sha256:", "")?.ifEmpty { null })
        }
    }

    /** @throws IOException when the connection is lost or the file arrives damaged. */
    suspend fun download(update: AppUpdate, to: File, onBytes: (Long) -> Unit) = runInterruptible(Dispatchers.IO) {
        get(update.apk) { response ->
            val hashing = HashingSink.sha256(to.sink())
            val source = response.orThrow().body.source()
            var received = 0L
            hashing.buffer().use { file ->
                while (true) {
                    val read = source.read(file.buffer, PIECE)
                    if (read < 0) break
                    file.emitCompleteSegments()
                    received += read
                    onBytes(received)
                }
            }
            if (received != update.bytes || update.sha256 != null && hashing.hash.hex() != update.sha256) throw IOException("The download is damaged")
        }
    }

    private fun <T> get(url: String, read: (Response) -> T): T = client.newCall(Request.Builder().url(url).build()).execute().use(read)

    private fun Response.orThrow(): Response = if (isSuccessful) this else throw IOException("GitHub replied $code")

    private fun read(release: String): Release = try {
        json.decodeFromString(release)
    } catch (e: SerializationException) {
        throw IOException("GitHub's reply can't be read", e)
    }

    companion object {
        private val VERSION = Regex("""\d+(\.\d+)+""")

        /** `tools/publish_release.sh` puts this below what's new. */
        private const val HOW_TO_INSTALL = "**Install:**"
        private const val PIECE = 64 * 1024L

        internal fun isNewer(candidate: String, current: String): Boolean {
            val a = candidate.split('.').map { it.toIntOrNull() ?: 0 }
            val b = current.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(a.size, b.size)) {
                val difference = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
                if (difference != 0) return difference > 0
            }
            return false
        }
    }
}
