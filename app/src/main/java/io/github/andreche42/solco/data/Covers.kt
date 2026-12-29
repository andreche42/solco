package io.github.andreche42.solco.data

import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Album covers from the Cover Art Archive. Those in the collection are kept, to be seen offline. */
class Covers(private val http: OkHttpClient, private val folder: File) {

    /** Where to look for a cover, best first. */
    fun of(disc: Disc): List<Any> {
        val release = disc.releaseId ?: return emptyList()
        return listOf(file(release)) + online(release, disc.groupId, 500)
    }

    /** A small one, for search results. */
    fun of(found: Found): List<Any> = online(found.releaseId, found.groupId, 250)

    /** Downloads the cover unless it's already here, or is known not to exist. */
    suspend fun keep(disc: Disc) = withContext(Dispatchers.IO) {
        val release = disc.releaseId ?: return@withContext
        val file = file(release)
        val missing = File(folder, "$release.none")
        if (file.exists() || missing.exists()) return@withContext
        folder.mkdirs()
        for (url in online(release, disc.groupId, 500)) {
            val request = Request.Builder().url(url).header("User-Agent", MusicBrainz.USER_AGENT).build()
            http.newCall(request).execute().use { answer ->
                if (answer.isSuccessful) {
                    val part = File(folder, "$release.part")
                    part.outputStream().use { answer.body.byteStream().copyTo(it) }
                    if (!part.renameTo(file)) throw IOException("Can't save $file")
                    return@withContext
                }
                if (answer.code != 404) throw IOException("Cover Art Archive answered ${answer.code}")
            }
        }
        missing.createNewFile()
    }

    /** Removes the covers of discs that are gone. */
    suspend fun tidy(discs: List<Disc>) = withContext(Dispatchers.IO) {
        val wanted = discs.mapNotNull { it.releaseId }.toSet()
        folder.listFiles()?.filter { it.nameWithoutExtension !in wanted }?.forEach { it.delete() }
    }

    private fun file(release: String) = File(folder, "$release.jpg")

    private fun online(release: String, group: String?, size: Int) = listOfNotNull(
        "https://coverartarchive.org/release/$release/front-$size",
        group?.let { "https://coverartarchive.org/release-group/$it/front-$size" },
    )
}
