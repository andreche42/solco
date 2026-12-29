package io.github.andreche42.solco

import io.github.andreche42.solco.data.Album
import io.github.andreche42.solco.data.Disc
import io.github.andreche42.solco.data.Format
import io.github.andreche42.solco.data.Track
import io.github.andreche42.solco.data.formatLength
import io.github.andreche42.solco.data.grooves
import io.github.andreche42.solco.data.sides
import io.github.andreche42.solco.ui.Deck
import io.github.andreche42.solco.ui.DiscShape
import io.github.andreche42.solco.ui.Order
import io.github.andreche42.solco.ui.arrange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SidesTest {
    private fun album(format: Format, vararg numbers: String) = Album(
        Disc(title = "", artist = "", format = format),
        numbers.mapIndexed { i, number -> Track(medium = 1, position = i + 1, number = number, title = number, lengthMs = 1000L * (i + 1)) },
    )

    @Test fun recordsHaveSides_cdsDont() {
        assertEquals(listOf("A", "B"), album(Format.VINYL, "A1", "A2", "B1").sides().map { it.letter })
        assertEquals(listOf(null), album(Format.VINYL, "1", "2").sides().map { it.letter })
        assertEquals(1, album(Format.CD, "1", "2", "3").sides().size)
        assertEquals(0, album(Format.CD).sides().size)
    }

    @Test fun longerTracksTakeMoreRoom() {
        val grooves = album(Format.CD, "1", "2", "3").sides().single().grooves()
        assertEquals(listOf(0f, 1 / 6f, 3 / 6f, 1f), grooves)
    }

    @Test fun lengths() {
        assertEquals("3:05", formatLength(185_000))
        assertEquals("1:00:00", formatLength(3_600_000))
    }

    @Test fun theNeedleLandsWhereItShould() {
        listOf(DiscShape.FIRST_GROOVE, 0.7f, DiscShape.LAST_GROOVE).forEach { radius ->
            val distance = (Deck.needle(Deck.armAt(radius)) - Deck.spindle).getDistance()
            assertEquals(radius * Deck.DISC, distance, 0.001f)
        }
        assertTrue((Deck.needle(Deck.REST) - Deck.spindle).getDistance() > Deck.DISC)
    }

    @Test fun shelfOrder() {
        val discs = listOf("The Beatles" to 1969, "Battiato" to 1981, "Élan" to null)
            .mapIndexed { i, (artist, year) -> Disc(id = i + 1L, title = "T$i", artist = artist, format = Format.CD, year = year) }
        fun ids(text: String, order: Order) = arrange(discs, null, text, order).map { it.id }
        assertEquals(listOf(2L, 1L, 3L), ids("", Order.ARTIST))
        assertEquals(listOf(1L, 2L, 3L), ids("", Order.YEAR))
        assertEquals(listOf(3L), ids("elan t2", Order.ADDED))
        assertEquals(emptyList<Disc>(), arrange(discs, Format.VINYL, "", Order.ADDED))
    }
}
