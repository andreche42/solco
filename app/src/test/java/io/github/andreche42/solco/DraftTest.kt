package io.github.andreche42.solco

import io.github.andreche42.solco.data.Draft
import io.github.andreche42.solco.data.Format
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DraftTest {
    private fun paste(text: String, format: Format = Format.VINYL) =
        Draft(format = format, title = "T").addLine(0).let { (draft, key) -> draft.paste(0, key, text) }
            .album().tracks.map { "${it.number} ${it.title}" + (it.lengthMs?.let { ms -> " ${ms / 1000}" } ?: "") }

    @Test fun numberedLines_goToTheirSides() {
        assertEquals(listOf("A1 One 62", "A2 Two", "B1 Three 600", "C1 Four"), paste("A1. One (1:02)\nA2 Two\n\nB1 - Three 10:00\nc1) Four"))
    }

    @Test fun plainLines_stayTogether() {
        assertEquals(listOf("1 One 125", "2 Two 3750", "3 Three"), paste("1. One 2:05\n02 Two - 1:02:30\n3) Three", Format.CD))
        assertEquals(listOf("A1 7 Seconds", "A2 99 Luftballons 233", "A3 1979"), paste("7 Seconds\n99 Luftballons 3:53\n1979"))
    }

    @Test fun lengths() {
        assertEquals(225_000L, Draft.milliseconds("345"))
        assertEquals(45_000L, Draft.milliseconds("45"))
        assertEquals(3_723_000L, Draft.milliseconds("10203"))
        assertNull(Draft.milliseconds(""))
    }

    @Test fun aRecordTurnedIntoACd_hasNoSides() {
        val draft = Draft(title = "T", size = 7).addLine(0).first.addSide().let { it.addLine(1).first }
        val filled = draft.copy(sides = draft.sides.map { side -> side.map { it.copy(title = "x") } })
        assertEquals(listOf("A1", "B1"), filled.album().tracks.map { it.number })
        assertEquals("7\" Vinyl", filled.album().disc.formatName)
        assertEquals(listOf("1", "2"), filled.with(Format.CD).album().tracks.map { it.number })
        assertNull(filled.with(Format.CD).album().disc.formatName)
    }
}
