package app.calcounter.data.remote

import app.calcounter.BuildConfig
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

data class AppUpdate(val version: String, val url: String)

/** Looks for a newer release on the project's GitHub page. */
class Updates(private val client: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class Release(@SerialName("tag_name") val tag: String, @SerialName("html_url") val page: String, val assets: List<Asset> = emptyList())

    @Serializable
    private data class Asset(val name: String, @SerialName("browser_download_url") val url: String)

    /** @return the newer version, or null when this is the latest. Throws IOException when offline. */
    suspend fun check(): AppUpdate? = runInterruptible(Dispatchers.IO) {
        client.newCall(Request.Builder().url(LATEST).build()).execute().use { response ->
            // Nothing has been released yet.
            if (response.code == 404) return@use null
            if (!response.isSuccessful) throw IOException("GitHub replied ${response.code}")
            val release = json.decodeFromString<Release>(response.body.string())
            val version = release.tag.removePrefix("v")
            if (!isNewer(version, BuildConfig.VERSION_NAME)) return@use null
            AppUpdate(version, release.assets.firstOrNull { it.name.endsWith(".apk") }?.url ?: release.page)
        }
    }

    companion object {
        private const val LATEST = "https://api.github.com/repos/oliverinhalo/CalCounter/releases/latest"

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
