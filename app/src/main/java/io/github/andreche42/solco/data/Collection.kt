package io.github.andreche42.solco.data

import android.util.Log
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The discs the owner has, kept on the phone. */
class Collection(
    private val dao: DiscDao,
    private val covers: Covers,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val discs: Flow<List<Disc>> = dao.all()

    fun album(id: Long): Flow<Album?> = dao.album(id)

    suspend fun withBarcode(code: String): Disc? = dao.byBarcode(Barcode.variants(code))

    suspend fun withRelease(releaseId: String): Disc? = dao.byRelease(releaseId)

    suspend fun add(album: Album): Disc {
        val disc = album.disc.copy(addedAt = clock())
        val id = dao.add(album.copy(disc = disc))
        return disc.copy(id = id).also(::fetchCover)
    }

    /** Changes a disc and its tracks. */
    suspend fun update(album: Album) = dao.update(album)

    /** The whole collection, tracks included. */
    suspend fun albums(): List<Album> = dao.albums()

    /**
     * Adds the discs that aren't here yet, each with the day it was first added.
     *
     * @return how many were added, and how many were already here
     */
    suspend fun addAll(albums: List<Backup.Entry>): Pair<Int, Int> {
        val known = dao.albums().map { key(it.disc) }.toMutableSet()
        val new = albums.filter { known.add(key(it.album.disc)) }
        dao.addAll(new.map { (album, photo) ->
            val added = album.disc.addedAt.takeIf { it > 0 } ?: clock()
            album.copy(disc = album.disc.copy(addedAt = added, photo = photo?.let(covers::savePhoto)))
        })
        scope.launch { tidyCovers() }
        return new.size to albums.size - new.size
    }

    private fun key(disc: Disc): Any = disc.releaseId ?: listOf(disc.title, disc.artist, disc.format, disc.barcode)

    /** @return what was removed, for [restore] */
    suspend fun remove(id: Long): Album? = dao.album(id).first().also { dao.delete(id) }

    suspend fun restore(album: Album) {
        dao.add(album)
    }

    suspend fun setFormat(id: Long, format: Format) = dao.setFormat(id, format)

    /** Gets the covers that are missing: after a restored backup, or an add with a bad connection. */
    suspend fun tidyCovers() {
        val discs = discs.first()
        covers.tidy(discs)
        try {
            discs.forEach { covers.keep(it) }
        } catch (e: IOException) {
            Log.i(TAG, "Covers will wait: ${e.message}")
        }
    }

    private fun fetchCover(disc: Disc) {
        scope.launch {
            try {
                covers.keep(disc)
            } catch (e: IOException) {
                Log.i(TAG, "No cover for now: ${e.message}")
            }
        }
    }

    private companion object {
        const val TAG = "Solco"
    }
}
