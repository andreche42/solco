package io.github.andreche42.solco

import io.github.andreche42.solco.data.Album
import io.github.andreche42.solco.data.Disc
import io.github.andreche42.solco.data.Format
import io.github.andreche42.solco.data.Previews
import io.github.andreche42.solco.data.Track
import java.io.IOException
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class PreviewsTest {
    private val server = MockWebServer()
    private lateinit var previews: Previews

    @Before fun start() {
        server.start()
        previews = Previews(OkHttpClient(), server.url("/"), pauseMs = 0) { "IT" }
    }

    @After fun stop() = server.close()

    private fun track(title: String) = Track(medium = 1, position = 1, number = "A1", title = title)
    private fun album(barcode: String?) = Album(Disc(1, "Abbey Road", "The Beatles", Format.VINYL, barcode = barcode), emptyList())

    private fun answer(vararg songs: String, artist: String = "The Beatles", album: String = "Abbey Road (Remastered)", code: Int = 200) =
        server.enqueue(MockResponse(code = code, body = songs.joinToString(",", """{"results":[{"wrapperType":"collection"},""", "]}") {
            """{"kind":"song","trackName":"$it","artistName":"$artist","collectionName":"$album","previewUrl":"$it.m4a","trackViewUrl":"page"}"""
        }))

    private fun song(name: String) = Previews.Song("song", name, "x", "y", "$name.m4a")
    private fun pick(title: String, vararg names: String, loose: Boolean = false) =
        Previews.pick(title, names.map(::song), loose)?.trackName

    @Test fun byBarcode_askingOncePerAlbum() = runBlocking {
        answer("Come Together", "Something")
        assertEquals("Something.m4a", previews.of(album("0602537154234"), track("Something"))?.audio)
        assertEquals("Come Together.m4a", previews.of(album("0602537154234"), track("Come together"))?.audio)
        assertEquals(1, server.requestCount)
        assertEquals("602537154234", server.takeRequest().url.queryParameter("upc"))
    }

    @Test fun byName_whenAppleDoesNotKnowTheBarcode() = runBlocking {
        server.enqueue(MockResponse(body = """{"resultCount":0,"results":[]}"""))
        answer("Something (Remastered 2009)")
        assertEquals("Something (Remastered 2009).m4a", previews.of(album("5099969945922"), track("Something"))?.audio)
    }

    @Test fun notSomeoneElsesSong() = runBlocking {
        answer("Something", artist = "Karaoke Stars")
        answer("Something", artist = "Karaoke Stars")
        assertNull(previews.of(album(null), track("Something")))
    }

    @Test fun notTheConcertOfTheSameName() = runBlocking {
        answer("Something", album = "Abbey Road (Live at Wembley)")
        answer("Something", album = "Abbey Road (Live at Wembley)")
        assertNull(previews.of(album(null), track("Something")))
    }

    @Test fun articlesAndYearsDoNotMatter() = runBlocking {
        answer("Something (2019 Mix)", album = "The Abbey Road (2019 Mix)")
        assertEquals("Something (2019 Mix).m4a", previews.of(album(null), track("Something"))?.audio)
        assertEquals(1, server.requestCount)
    }

    @Test fun insistsWhenAppleIsBusy_butNotForever() = runBlocking {
        answer(code = 403)
        answer("Something")
        assertEquals("Something.m4a", previews.of(album(null), track("Something"))?.audio)
        repeat(4) { answer(code = 403) }
        assertThrows(IOException::class.java) { runBlocking { previews.of(album(null).let { it.copy(disc = it.disc.copy(title = "Help!")) }, track("Something")) } }
        Unit
    }

    @Test fun titles() {
        assertEquals("Cuccurucucù", pick("Cuccurucucu", "Bandiera bianca", "Cuccurucucù"))
        assertEquals("Get Lucky (feat. Pharrell Williams)", pick("Get Lucky", "Get Lucky (feat. Pharrell Williams)"))
        assertEquals("Don't Stop", pick("Don’t Stop", "Don't Stop"))
        assertNull(pick("Creep", "Creep (Live)", "Creep (Acoustic)", "Creeping"))
        assertEquals("Creep (Live)", pick("Creep (live)", "Creep", "Creep (Live)"))
        assertEquals(
            "Shine On You Crazy Diamond (Pts. 1-5)",
            pick("Shine On You Crazy Diamond, Parts I–V", "Wish You Were Here", "Shine On You Crazy Diamond (Pts. 1-5)", loose = true),
        )
        assertNull(pick("Another Brick", "Another Brick in the Wall Part 1", "Another Brick in the Wall Part 2", loose = true))
    }
}
