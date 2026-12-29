package io.github.andreche42.solco

import io.github.andreche42.solco.data.Format
import io.github.andreche42.solco.data.Match
import io.github.andreche42.solco.data.MusicBrainz
import java.io.IOException
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MusicBrainzTest {
    private val server = MockWebServer()
    private lateinit var archive: MusicBrainz

    @Before fun start() {
        server.start()
        archive = MusicBrainz(OkHttpClient(), server.url("/ws/2/"), pauseMs = 1)
    }

    @After fun stop() = server.close()

    private fun answer(body: String, code: Int = 200) = server.enqueue(MockResponse(code = code, body = body))

    private fun release(id: String, group: String, format: String?, country: String = "IT", date: String = "2001") = """
        {"id":"$id","title":"Album $group","status":"Official","date":"$date","country":"$country",
         "artist-credit":[{"name":"Mina","joinphrase":" & "},{"name":"Celentano"}],
         "release-group":{"id":"$group"},"media":[{"format":${format?.let { "\"${it.replace("\"", "\\\"")}\"" }}}]}"""

    private fun find(vararg releases: String): Match {
        answer("""{"count":${releases.size},"releases":[${releases.joinToString()}]}""")
        return runBlocking { archive.byBarcode("5099902987613", "IT") }
    }

    @Test fun tellsVinylFromCd() {
        val names = mapOf(
            "12\" Vinyl" to Format.VINYL, "7\" Vinyl" to Format.VINYL, "Vinyl" to Format.VINYL, "10\" Shellac" to Format.VINYL,
            "CD" to Format.CD, "Hybrid SACD" to Format.CD, "Enhanced CD" to Format.CD, "8cm CD" to Format.CD,
            "Cassette" to null, "DVD-Video" to null, "Digital Media" to null, "VCD" to null, null to null,
        )
        names.forEach { (name, format) -> assertEquals(name, format, MusicBrainz.formatOf(name)) }
    }

    @Test fun oneRelease() {
        val match = find(release("r1", "g1", "12\" Vinyl")) as Match.One
        assertEquals(Format.VINYL, match.found.format)
        assertEquals("Mina & Celentano", match.found.artist)
        assertEquals("barcode:5099902987613", server.takeRequest().url.queryParameter("query"))
    }

    @Test fun reprintsAreOneDisc_fromHereIfPossible() {
        val match = find(release("us", "g1", "CD", "US", "1999"), release("it", "g1", "CD", "IT", "2005"))
        assertEquals("it", (match as Match.One).found.releaseId)
    }

    @Test fun differentFormatsOrAlbumsAreForTheOwnerToChoose() {
        assertEquals(2, (find(release("a", "g1", "CD"), release("b", "g1", "12\" Vinyl")) as Match.Many).found.size)
        assertEquals(2, (find(release("a", "g1", "CD"), release("b", "g2", "CD")) as Match.Many).found.size)
    }

    @Test fun unknownFormatIsAsked_otherKindsAreIgnored() {
        assertEquals(null, (find(release("a", "g1", null)) as Match.Many).found.single().format)
        assertEquals(Match.None, find(release("a", "g1", "Cassette")))
        assertEquals(Match.None, find())
    }

    @Test fun readsTheAlbum() {
        val found = (find(release("r1", "g1", "12\" Vinyl")) as Match.One).found
        answer(
            """{"id":"r1","title":"Album","date":"2016-05-01","country":"XE","barcode":"",
            "artist-credit":[{"name":"Mina","joinphrase":""}],
            "release-group":{"id":"g1","first-release-date":"1972-03-02"},
            "label-info":[{"catalog-number":"PDU 1","label":{"name":"PDU"}}],
            "media":[{"format":"12\" Vinyl","tracks":[
              {"number":"A1","position":1,"title":"Uno","length":180000},
              {"number":"B1","position":2,"title":"Due","length":null}]},
             {"format":"CD","tracks":[{"number":"1","position":1,"title":"Uno","length":1}]}]}""",
        )
        val album = runBlocking { archive.album(found, Format.VINYL, "5099902987613") }
        assertEquals(1972, album.disc.year)
        assertEquals("PDU 1", album.disc.catalogNumber)
        assertEquals("5099902987613", album.disc.barcode)
        assertEquals(listOf("A1", "B1"), album.tracks.map { it.number })
        assertEquals(null, album.tracks[1].lengthMs)
    }

    @Test fun waitsWhenTheArchiveIsBusy() {
        answer("", 503)
        assertTrue(find(release("r1", "g1", "CD")) is Match.One)
        repeat(7) { answer("", 503) }
        assertThrows(IOException::class.java) { runBlocking { archive.byBarcode("5099902987613") } }
    }

    @Test fun oddAnswersAreFailures_notCrashes() {
        answer("<html>")
        assertThrows(IOException::class.java) { runBlocking { archive.byBarcode("5099902987613") } }
    }

    @Test fun searchTextCantBreakTheQuery() {
        answer("""{"releases":[]}""")
        runBlocking { archive.byName("AC/DC \"back: (") }
        val query = server.takeRequest().url.queryParameter("query")!!
        assertEquals(
            "(release:\"AC DC\" OR artist:\"AC DC\") AND (release:\"back\" OR artist:\"back\") AND NOT format:\"Digital Media\"", query,
        )
    }
}
