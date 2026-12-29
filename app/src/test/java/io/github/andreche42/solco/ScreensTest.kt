package io.github.andreche42.solco

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.andreche42.solco.data.Album
import io.github.andreche42.solco.data.Disc
import io.github.andreche42.solco.data.Format
import io.github.andreche42.solco.data.Found
import io.github.andreche42.solco.data.Track
import io.github.andreche42.solco.ui.DiscContent
import io.github.andreche42.solco.ui.HomeContent
import io.github.andreche42.solco.ui.Scan
import io.github.andreche42.solco.ui.ScanContent
import io.github.andreche42.solco.ui.SettingsScreen
import io.github.andreche42.solco.ui.SolcoTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Draws the real screens with an invented collection, for the README, the website and whoever reviews a change.
 * Pictures are only written with -Pshots; without it the tests check that nothing breaks.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "it-w411dp-h891dp-420dpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private val discs = listOf(
        Triple("Luce di marzo", "Viola Sarti", "luce") to 1974,
        Triple("Nightshift Radio", "The Lanterns", "night") to 2003,
        Triple("Autostrada 9", "Neon Casello", "auto") to 1985,
        Triple("Paper Tides", "Halden", "tides") to 2016,
        Triple("Domenica lenta", "Trio Ferrante", "domenica") to 1968,
        Triple("Static Garden", "Moth Parade", "garden") to 1997,
        Triple("Low Orbit", "Ada Verne", "orbit") to 1979,
        Triple("Quattro stanze", "Quartetto Alba", "stanze") to 2011,
    ).mapIndexed { i, (names, year) ->
        val cd = i % 3 == 1
        Disc(
            id = i + 1L, title = names.first, artist = names.second, releaseId = names.third, year = year,
            format = if (cd) Format.CD else Format.VINYL, formatName = if (cd) "CD" else "12\" Vinyl",
            country = "IT", label = "Dischi del Faro", catalogNumber = "DDF ${1040 + i * 7}", barcode = "8001234567897",
        )
    }
    private val covers: (Disc) -> List<Any> = { disc -> disc.releaseId?.let(::cover).orEmpty() }

    private fun cover(name: String): List<Any> = listOf(File(javaClass.getResource("/covers/$name.jpg")!!.toURI()))

    private val album = Album(
        discs[0],
        listOf(
            "A1" to "Finestre a est" to 214, "A2" to "Il tram delle sette" to 187, "A3" to "Luce di marzo" to 326,
            "A4" to "Panni stesi" to 158, "B1" to "Una sedia in cortile" to 241, "B2" to "Mareggiata" to 398, "B3" to "Buonanotte, città" to 205,
        ).mapIndexed { i, (name, seconds) ->
            Track(id = i + 1L, medium = 1, position = i + 1, number = name.first, title = name.second, lengthMs = seconds * 1000L)
        },
    )

    @Before fun images() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(context).coroutineContext(Dispatchers.Unconfined).build(),
        )
        compose.mainClock.autoAdvance = false
    }

    private fun shoot(name: String, wait: Long = 3000, act: () -> Unit = {}, content: @Composable () -> Unit) {
        compose.setContent { SolcoTheme(content) }
        compose.mainClock.advanceTimeBy(wait)
        act()
        compose.onRoot().captureRoboImage("build/shots/$name.png")
    }

    private fun home(name: String, shown: List<Disc> = discs) = shoot(name) { HomeContent(shown, covers, {}, {}, {}, {}) }

    @Test fun home() = home("home")
    @Test @Config(qualifiers = "+night") fun homeDark() = home("home-dark")
    @Test fun homeEmpty() = home("home-empty", emptyList())
    @Test @Config(sdk = [30]) fun homeBeforeDynamicColor() = home("home-warm")
    @Test @Config(qualifiers = "+w891dp-h411dp-land") fun homeWide() = home("home-wide")

    private fun disc(name: String, shown: Album, act: () -> Unit = {}) =
        shoot(name, act = act) { DiscContent(shown, covers(shown.disc), {}, {}, {}) }

    @Test fun vinyl() = disc("vinyl", album)
    @Test @Config(qualifiers = "+night") fun vinylDark() = disc("vinyl-dark", album)
    @Test fun vinylOtherSide() = disc("vinyl-side-b", album) {
        compose.onNodeWithText("Lato B").performClick()
        compose.mainClock.advanceTimeBy(2000)
        compose.onNodeWithText("Mareggiata").performClick()
        compose.mainClock.advanceTimeBy(2000)
    }
    @Test fun cd() = disc(
        "cd",
        Album(discs[1], album.tracks.mapIndexed { i, it -> it.copy(number = "${i + 1}") }),
    )
    @Test fun discWithoutTracks() = disc("no-tracks", Album(Disc(id = 1, title = "Provino", artist = "", format = Format.VINYL), emptyList()))

    private fun scan(name: String, state: Scan, allowed: Boolean = true) = shoot(name) {
        ScanContent(
            state, allowed, false, {}, covers, { cover(it.releaseId) }, {}, {}, {}, {}, {}, { _, _, _ -> }, {}, {},
        ) { Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF6B5A4E), Color(0xFF2E2622))))) }
    }

    @Test fun scanReady() = scan("scan", Scan.Ready)
    @Test fun scanLooking() = scan("scan-looking", Scan.Looking("8001234567897"))
    @Test fun scanAdded() = scan("scan-added", Scan.Added(discs[2]))
    @Test fun scanChoose() = scan(
        "scan-choose",
        Scan.Choose(
            "8001234567897",
            listOf(
                Found("garden", "g", "Static Garden", "Moth Parade", Format.VINYL, "12\" Vinyl", 1997, "GB", "Dischi del Faro"),
                Found("orbit", "o", "Low Orbit", "Ada Verne", null, null, 1979, "IT", null),
            ),
        ),
    )
    @Test fun scanNotFound() = scan("scan-not-found", Scan.NotFound("8001234567897"))
    @Test fun scanWithoutCamera() = scan("scan-no-camera", Scan.Ready, allowed = false)

    @Test fun settings() = shoot("settings") { SettingsScreen {} }
}
