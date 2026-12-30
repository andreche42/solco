package io.github.andreche42.solco.data

import java.io.IOException
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The collection as a file, to keep or to take to another phone. The archive's covers aren't in it: they are fetched again. */
object Backup {
    private const val VERSION = 1
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = false }
    private val ID = Regex("[0-9a-fA-F-]{36}")

    class Entry(val album: Album, val photo: ByteArray?) {
        operator fun component1() = album
        operator fun component2() = photo
    }

    /** @param photo gives the owner's pictures, by name */
    fun write(albums: List<Album>, photo: (String) -> ByteArray?): String =
        json.encodeToString(Saved("solco", VERSION, albums.map { (disc, tracks) ->
            SavedDisc(
                disc.title, disc.artist, disc.format, disc.formatName, disc.year, disc.country, disc.label, disc.catalogNumber,
                disc.barcode, disc.releaseId, disc.groupId, disc.addedAt,
                disc.photo?.let(photo)?.let { Base64.getEncoder().encodeToString(it) },
                tracks.sortedWith(compareBy({ it.medium }, { it.position }))
                    .map { SavedTrack(it.medium, it.position, it.number, it.title, it.lengthMs) },
            )
        }))

    /** @throws IOException when it isn't a collection, or a newer Solco wrote it */
    fun read(text: String): List<Entry> {
        val saved = try {
            json.decodeFromString<Saved>(text)
        } catch (e: SerializationException) {
            throw IOException("Not a Solco file", e)
        }
        if (saved.app != "solco" || saved.version > VERSION) throw IOException("${saved.app} ${saved.version}")
        return saved.discs.map { disc ->
            val album = Album(
                Disc(
                    title = disc.title, artist = disc.artist, format = disc.format, formatName = disc.formatName, year = disc.year,
                    country = disc.country, label = disc.label, catalogNumber = disc.catalogNumber, barcode = disc.barcode,
                    // Files are named after these, and anyone could have written this text.
                    releaseId = disc.releaseId?.takeIf(ID::matches), groupId = disc.groupId?.takeIf(ID::matches),
                    addedAt = disc.addedAt,
                ),
                disc.tracks.map {
                    Track(medium = it.medium, position = it.position, number = it.number, title = it.title, lengthMs = it.lengthMs)
                },
            )
            Entry(album, disc.photo?.let(::jpeg))
        }
    }

    /** Only what is a picture, and a small one, as those that Solco writes. */
    private fun jpeg(text: String): ByteArray? {
        val bytes = try {
            Base64.getDecoder().decode(text)
        } catch (_: IllegalArgumentException) {
            return null
        }
        return bytes.takeIf { it.size in 4..2_000_000 && it[0] == 0xFF.toByte() && it[1] == 0xD8.toByte() }
    }

    @Serializable
    private data class Saved(val app: String, val version: Int, val discs: List<SavedDisc>)

    @Serializable
    private data class SavedDisc(
        val title: String,
        val artist: String,
        val format: Format,
        val formatName: String? = null,
        val year: Int? = null,
        val country: String? = null,
        val label: String? = null,
        val catalogNumber: String? = null,
        val barcode: String? = null,
        val releaseId: String? = null,
        val groupId: String? = null,
        val addedAt: Long = 0,
        val photo: String? = null,
        val tracks: List<SavedTrack> = emptyList(),
    )

    @Serializable
    private data class SavedTrack(val medium: Int, val position: Int, val number: String, val title: String, val lengthMs: Long? = null)
}
