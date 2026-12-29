package io.github.andreche42.solco.data

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Asks GitHub if there is a newer Solco.
 *
 * That's all: the app never downloads or installs anything. Whoever wants the new version gets it with the browser.
 * An app that installs its own updates looks harmful to Google Play Protect, and rightly so.
 */
class Updates(
    private val http: OkHttpClient,
    private val latest: HttpUrl = "https://api.github.com/repos/andreche42/solco/releases/latest".toHttpUrl(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** @return the newer version there is, such as 1.2.0, or null when [current] is the latest */
    suspend fun newerThan(current: String): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(latest).header("User-Agent", MusicBrainz.USER_AGENT).build()
        http.newCall(request).execute().use { answer ->
            if (answer.code == 404) return@withContext null // nothing has been released yet
            if (!answer.isSuccessful) throw IOException("GitHub answered ${answer.code}")
            val release = try {
                json.decodeFromString<Release>(answer.body.string())
            } catch (e: SerializationException) {
                throw IOException("Unexpected answer from GitHub", e)
            }
            release.tag.removePrefix("v").takeIf { isNewer(it, current) }
        }
    }

    @Serializable
    private data class Release(@SerialName("tag_name") val tag: String)

    companion object {
        /** The page with the notes and the APK, for the browser. */
        const val PAGE = "https://github.com/andreche42/solco/releases/latest"

        fun isNewer(version: String, current: String): Boolean {
            val new = version.split('.').map { it.toIntOrNull() ?: return false }
            val old = current.split('.').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(new.size, old.size)) {
                val difference = new.getOrElse(i) { 0 } - old.getOrElse(i) { 0 }
                if (difference != 0) return difference > 0
            }
            return false
        }
    }
}
