package io.github.andreche42.solco.data

import io.github.andreche42.solco.BuildConfig
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** An edition found on MusicBrainz. The format is null when the archive doesn't say. */
data class Found(
    val releaseId: String,
    val groupId: String?,
    val title: String,
    val artist: String,
    val format: Format?,
    val formatName: String?,
    val year: Int?,
    val country: String?,
    val label: String?,
)

/** What a barcode turned out to be. */
sealed interface Match {
    data class One(val found: Found) : Match
    data class Many(val found: List<Found>) : Match
    data object None : Match
}

/** Reads albums from MusicBrainz, which needs no key but asks for no more than one request a second. */
class MusicBrainz(
    private val http: OkHttpClient,
    private val base: HttpUrl = "https://musicbrainz.org/ws/2/".toHttpUrl(),
    private val pauseMs: Long = 1100,
) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val turn = Mutex()
    private var lastRequest = 0L

    suspend fun byBarcode(code: String, country: String = Locale.getDefault().country): Match {
        val query = Barcode.variants(code).joinToString(" OR ") { "barcode:$it" }
        return choose(search(query, 25), country)
    }

    suspend fun byName(text: String): List<Found> {
        val words = text.split(Regex("\\s+")).map(::escape).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val query = words.joinToString(" AND ") { "(release:$it OR artist:$it)" }
        return search("$query AND NOT format:\"Digital Media\"", 60).mapNotNull(::found).filter { it.format != null }
    }

    /** The whole edition, tracks included, ready for the collection. */
    suspend fun album(found: Found, format: Format, barcode: String?): Album {
        val url = base.newBuilder().addPathSegment("release").addPathSegment(found.releaseId)
            .addQueryParameter("inc", "recordings+artist-credits+labels+release-groups").build()
        val release = get<Release>(url)
        val label = release.labels.firstOrNull { it.label != null }
        // A box may hold a DVD next to the CD, or a CD next to the record: keep the discs of its format.
        val media = release.media.filter { formatOf(it.format) == format }.ifEmpty { release.media }
        return Album(
            Disc(
                title = release.title,
                artist = release.artist(),
                format = format,
                formatName = media.firstOrNull()?.format?.takeIf { formatOf(it) == format },
                // The year of the album says more than the year of a reprint.
                year = year(release.group?.firstReleased) ?: year(release.date),
                country = release.country,
                label = label?.label?.name,
                catalogNumber = release.labels.firstNotNullOfOrNull { it.catalogNumber?.ifBlank { null } },
                barcode = barcode ?: release.barcode?.ifBlank { null },
                releaseId = release.id,
                groupId = release.group?.id,
            ),
            media.flatMapIndexed { index, medium ->
                medium.tracks.map {
                    Track(
                        medium = index + 1,
                        position = it.position,
                        number = it.number.ifBlank { "${it.position}" },
                        title = it.title,
                        lengthMs = it.length,
                    )
                }
            },
        )
    }

    private suspend fun search(query: String, limit: Int): List<Release> = get<Results>(
        base.newBuilder().addPathSegment("release")
            .addQueryParameter("query", query)
            .addQueryParameter("limit", "$limit").build(),
    ).releases

    private suspend inline fun <reified T> get(url: HttpUrl): T {
        val body = fetch(url.newBuilder().addQueryParameter("fmt", "json").build())
        return try {
            json.decodeFromString<T>(body)
        } catch (e: SerializationException) {
            throw IOException("Unexpected answer from MusicBrainz", e)
        }
    }

    private suspend fun fetch(url: HttpUrl): String = turn.withLock {
        repeat(ATTEMPTS) { attempt ->
            delay(lastRequest + pauseMs * (attempt + 2) / 2 - now())
            val answer = withContext(Dispatchers.IO) {
                http.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).execute().use {
                    // 503 means too many requests: often everybody's, not ours, so it's worth insisting.
                    if (it.code == 503) null
                    else if (it.isSuccessful) it.body.string()
                    else throw IOException("MusicBrainz answered ${it.code}")
                }
            }
            lastRequest = now()
            if (answer != null) return@withLock answer
        }
        throw IOException("MusicBrainz is busy")
    }

    private fun now() = System.nanoTime() / 1_000_000

    companion object {
        /** MusicBrainz blocks apps that don't say who they are. */
        const val USER_AGENT = "Solco/${BuildConfig.VERSION_NAME} ( https://github.com/andreche42/solco )"
        private const val ATTEMPTS = 7

        fun formatOf(name: String?): Format? = when {
            name == null -> null
            name.contains("Vinyl") || name.contains("Shellac") || name.contains("Flexi") || name == "Acetate" -> Format.VINYL
            name == "VCD" || name == "SVCD" || name == "CDV" -> null // videos
            name.contains("CD") || name.startsWith("DualDisc") -> Format.CD
            else -> null
        }

        /** A box with a record in it is a vinyl, even if it has a CD too. */
        private fun formatOf(release: Release): Pair<Format?, String?> {
            val names = release.media.map { it.format to formatOf(it.format) }
            val best = names.firstOrNull { it.second == Format.VINYL } ?: names.firstOrNull { it.second == Format.CD }
            return best?.second to best?.first
        }

        private fun found(release: Release): Found? {
            val (format, name) = formatOf(release)
            val unnamed = release.media.isEmpty() || release.media.any { it.format == null }
            if (format == null && !unnamed) return null // a cassette, a DVD, a download
            return Found(
                releaseId = release.id,
                groupId = release.group?.id,
                title = release.title,
                artist = release.artist(),
                format = format,
                formatName = name,
                year = year(release.date),
                country = release.country,
                label = release.labels.firstNotNullOfOrNull { it.label?.name },
            )
        }

        /**
         * Reprints of the same album in the same format often share a barcode. Those are one disc to its owner,
         * so the likeliest is taken. Different albums or formats are not, and only the owner can tell.
         */
        internal fun choose(releases: List<Release>, country: String): Match {
            val ranked = releases.sortedWith(
                compareBy(
                    { it.status != null && it.status != "Official" },
                    { release -> listOf(country, "XE", "XW").indexOf(release.country).let { if (it < 0) 3 else it } },
                    { it.date?.ifBlank { null } ?: "9999" },
                ),
            ).mapNotNull(::found)
            val known = ranked.filter { it.format != null }.ifEmpty { ranked }
            val distinct = known.distinctBy { (it.groupId ?: it.releaseId) to it.format }
            return when {
                distinct.isEmpty() -> Match.None
                distinct.size == 1 && distinct[0].format != null -> Match.One(distinct[0])
                else -> Match.Many(distinct)
            }
        }

        private fun year(date: String?): Int? = date?.take(4)?.toIntOrNull()

        /** Keeps only what can't be mistaken for the search language of the archive. */
        private fun escape(word: String): String {
            val plain = word.map { if (it.isLetterOrDigit() || it == '\'') it else ' ' }.joinToString("").trim()
            return if (plain.isEmpty()) "" else "\"$plain\""
        }
    }

    @Serializable
    internal data class Results(val releases: List<Release> = emptyList())

    @Serializable
    internal data class Release(
        val id: String,
        val title: String = "",
        val status: String? = null,
        val date: String? = null,
        val country: String? = null,
        val barcode: String? = null,
        @SerialName("artist-credit") val credits: List<Credit> = emptyList(),
        @SerialName("release-group") val group: Group? = null,
        @SerialName("label-info") val labels: List<LabelInfo> = emptyList(),
        val media: List<Medium> = emptyList(),
    ) {
        fun artist() = credits.joinToString("") { it.name + (it.joinPhrase ?: "") }
    }

    @Serializable
    internal data class Credit(val name: String = "", @SerialName("joinphrase") val joinPhrase: String? = null)

    @Serializable
    internal data class Group(val id: String, @SerialName("first-release-date") val firstReleased: String? = null)

    @Serializable
    internal data class LabelInfo(
        @SerialName("catalog-number") val catalogNumber: String? = null,
        val label: Label? = null,
    )

    @Serializable
    internal data class Label(val name: String = "")

    @Serializable
    internal data class Medium(val format: String? = null, val tracks: List<Song> = emptyList())

    @Serializable
    internal data class Song(
        val number: String = "",
        val position: Int = 0,
        val title: String = "",
        val length: Long? = null,
    )
}
