package io.github.andreche42.solco.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Album covers from the Cover Art Archive, or photographed by the owner. Those in the collection are kept, to be seen offline. */
class Covers(
    private val http: OkHttpClient,
    private val folder: File,
    private val photos: File = File(folder.parentFile, "photos"),
) {

    /** Where to look for a cover, best first. */
    fun of(disc: Disc): List<Any> {
        val photo = listOfNotNull(disc.photo?.let(::photoFile))
        val release = disc.releaseId ?: return photo
        return photo + file(release) + online(release, disc.groupId, 500)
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

    /**
     * Keeps a square of a picture as a cover.
     *
     * @return its name, for [Disc.photo]
     */
    suspend fun photo(picture: Bitmap, square: Rect): String = withContext(Dispatchers.IO) {
        val side = minOf(square.width(), PHOTO)
        val cover = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        Canvas(cover).apply {
            drawColor(Color.WHITE) // under what is transparent
            drawBitmap(picture, square, Rect(0, 0, side, side), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        val bytes = ByteArrayOutputStream().also { cover.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        savePhoto(bytes)
    }

    /** @return its name, for [Disc.photo] */
    fun savePhoto(jpeg: ByteArray): String {
        val name = UUID.randomUUID().toString()
        photos.mkdirs()
        val part = File(photos, "$name.part")
        part.writeBytes(jpeg)
        if (!part.renameTo(photoFile(name))) throw IOException("Can't save $name")
        return name
    }

    fun readPhoto(name: String): ByteArray? = photoFile(name).takeIf { it.exists() }?.readBytes()

    private fun photoFile(name: String) = File(photos, "$name.jpg")

    /** Removes the covers of discs that are gone. */
    suspend fun tidy(discs: List<Disc>) = withContext(Dispatchers.IO) {
        val wanted = discs.mapNotNull { it.releaseId }.toSet()
        folder.listFiles()?.filter { it.nameWithoutExtension !in wanted }?.forEach { it.delete() }
        // A recent photo may be of a disc still being written, or just removed and about to come back.
        val mine = discs.mapNotNull { it.photo }.toSet()
        val yesterday = System.currentTimeMillis() - 24 * 3_600_000L
        photos.listFiles()?.filter { it.nameWithoutExtension !in mine && it.lastModified() < yesterday }?.forEach { it.delete() }
    }

    private fun file(release: String) = File(folder, "$release.jpg")

    private companion object {
        /** Pixels: sharp on the disc's page, and light enough for a collection exported with hundreds of them. */
        const val PHOTO = 800
    }

    private fun online(release: String, group: String?, size: Int) = listOfNotNull(
        "https://coverartarchive.org/release/$release/front-$size",
        group?.let { "https://coverartarchive.org/release-group/$it/front-$size" },
    )
}
