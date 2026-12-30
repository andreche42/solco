package io.github.andreche42.solco.data

import java.io.IOException
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Half a minute of a song: where to stream it from, and its page on Apple Music. */
data class Preview(val audio: String, val page: String?)

/**
 * Finds the previews of songs in Apple's catalogue, which needs no key.
 *
 * Apple lends them to present the music, so they are streamed and never saved, next to a link to the song and to
 * the words that say whose they are.
 */
class Previews(
    private val http: OkHttpClient,
    private val base: HttpUrl = "https://itunes.apple.com/".toHttpUrl(),
    private val pauseMs: Long = 1500,
    private val country: () -> String = { Locale.getDefault().country.ifBlank { "US" } },
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val albums = mutableMapOf<List<String?>, List<Song>>()

    /** @return null when Apple doesn't have the song, or not surely the same one */
    suspend fun of(album: Album, track: Track): Preview? {
        val disc = album.disc
        val key = listOf(disc.barcode, disc.artist, disc.title) // which the owner can change
        val songs = albums[key] ?: songs(disc).also { albums[key] = it }
        val song = pick(track.title, songs, loose = true)
            ?: pick(track.title, search("${disc.artist} ${track.title}", 25).filter { sameArtist(it, disc) && sameKind(it, disc) })
        return song?.let { Preview(it.previewUrl!!, it.trackViewUrl) }
    }

    /** The barcode leads to the very same album. Editions Apple doesn't know are looked up by name. */
    private suspend fun songs(disc: Disc): List<Song> {
        for (code in disc.barcode?.let(Barcode::variants).orEmpty().sortedBy { it.length }) {
            val found = get(base.newBuilder().addPathSegment("lookup").addQueryParameter("upc", code))
            if (found.isNotEmpty()) return found
        }
        return search("${disc.artist} ${disc.title}", 200).filter {
            album(it.collectionName) == album(disc.title) && sameKind(it, disc) && (sameArtist(it, disc) || disc.artist.isBlank() || base(disc.artist) == "various artists")
        }
    }

    private suspend fun search(text: String, limit: Int) = get(
        base.newBuilder().addPathSegment("search")
            .addQueryParameter("term", text.trim()).addQueryParameter("media", "music").addQueryParameter("limit", "$limit"),
    )

    private suspend fun get(url: HttpUrl.Builder): List<Song> {
        url.addQueryParameter("entity", "song").addQueryParameter("country", country())
        repeat(ATTEMPTS) { attempt ->
            delay(pauseMs * attempt)
            val body = withContext(Dispatchers.IO) {
                http.newCall(Request.Builder().url(url.build()).header("User-Agent", MusicBrainz.USER_AGENT).build()).execute().use {
                    if (it.code == 400) url.setQueryParameter("country", "US") // Apple has no shop in some countries
                    if (it.isSuccessful) it.body.string()
                    else if (it.code in BUSY) null
                    else throw IOException("Apple answered ${it.code}")
                }
            }
            if (body != null) {
                return try {
                    json.decodeFromString<Results>(body).results.filter { it.previewUrl != null && it.kind == "song" }
                } catch (e: SerializationException) {
                    throw IOException("Unexpected answer from Apple", e)
                }
            }
        }
        throw IOException("Apple is busy")
    }

    @Serializable
    private data class Results(val results: List<Song> = emptyList())

    @Serializable
    internal data class Song(
        val kind: String? = null,
        val trackName: String = "",
        val artistName: String = "",
        val collectionName: String = "",
        val previewUrl: String? = null,
        val trackViewUrl: String? = null,
    )

    internal companion object {
        private const val ATTEMPTS = 4
        /** Apple says 403 to whoever asks too often. */
        private val BUSY = setOf(400, 403, 429, 503)
        private val OTHER = Regex("\\b(live|dal vivo|remix|mix|karaoke|instrumental|strumentale|acoustic|acustica|demo|tribute|sped up|slowed)\\b")

        /** These are the song itself, only polished. */
        private val SAME = Regex("\\b(\\d{4}|stereo|mono|original|album) mix\\b")

        /** @param loose when the songs are all of the right album, half a title is enough if only one has it */
        fun pick(title: String, songs: List<Song>, loose: Boolean = false): Song? {
            val wanted = plain(title)
            songs.firstOrNull { plain(it.trackName) == wanted }?.let { return it }
            // A concert or a remix isn't the song on the disc, unless the disc says so too.
            val same = songs.filter { song -> kinds(song.trackName) == kinds(title) }
            same.firstOrNull { base(it.trackName) == base(title) }?.let { return it }
            if (!loose || base(title).length < 5) return null
            return same.filter { song ->
                val (short, long) = listOf(base(song.trackName), base(title)).sortedBy { it.length }
                short.length >= 5 && long.startsWith("$short ")
            }.distinctBy { base(it.trackName) }.singleOrNull()
        }

        private fun kinds(name: String) = OTHER.findAll(plain(name).replace(SAME, "")).map { it.value }.toSet()

        /** The concert of an album has its same title, plus a "(Live at …)". */
        private fun sameKind(song: Song, disc: Disc) = kinds(song.collectionName) == kinds(disc.title)

        /** Archives don't agree on the article: (The) Dark Side of the Moon. */
        private fun album(title: String) = base(title).removePrefix("the ")

        fun sameArtist(song: Song, disc: Disc): Boolean {
            val (theirs, ours) = " ${plain(song.artistName)} " to " ${plain(disc.artist)} "
            return ours.isNotBlank() && theirs.isNotBlank() && (theirs in ours || ours in theirs)
        }

        /** Without accents, capitals and punctuation, which every archive writes in its own way. */
        fun plain(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "").lowercase()
            .replace("&", " and ").replace(Regex("['’]"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

        /** Without what is added to a title too: (Remastered 2009), - Single Version, feat. someone. */
        fun base(text: String): String {
            val short = text.replace(Regex("\\s*[(\\[].*?[)\\]]"), "").replace(Regex("\\s+-\\s+.*"), "")
                .replace(Regex("\\s+(feat|ft)\\.?\\s.*", RegexOption.IGNORE_CASE), "")
            return plain(short).ifEmpty { plain(text) }
        }
    }
}
