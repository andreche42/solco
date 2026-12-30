package io.github.andreche42.solco.data

import kotlinx.serialization.Serializable

/** A disc being written by hand, until it's saved. */
@Serializable
data class Draft(
    val format: Format = Format.VINYL,
    val title: String = "",
    val artist: String = "",
    val year: String = "",
    /** Of a record, in inches. */
    val size: Int? = null,
    val label: String = "",
    val catalogNumber: String = "",
    val barcode: String = "",
    /** A picture of the owner's, see [Covers.photo]. */
    val photo: String? = null,
    /** The sides of the records or, for CDs, the discs. There's always one. */
    val sides: List<List<Line>> = listOf(emptyList()),
) {
    /** @param length digits only, as typed: 345 is 3:45 */
    @Serializable
    data class Line(val key: Int, val title: String = "", val length: String = "")

    private val nextKey get() = (sides.flatten().maxOfOrNull { it.key } ?: 0) + 1

    fun sideName(index: Int) = ('A' + index % 26).toString()

    fun number(side: Int, line: Int) = if (format == Format.VINYL) "${sideName(side)}${line + 1}" else "${line + 1}"

    /** A CD has one side: what was on A and B is on the same disc. */
    fun with(format: Format) = when (format) {
        this.format -> this
        Format.CD -> copy(format = format, size = null, sides = sides.chunked(2) { it.flatten() })
        Format.VINYL -> copy(format = format)
    }

    private fun side(index: Int, change: (List<Line>) -> List<Line>) =
        copy(sides = sides.mapIndexed { i, lines -> if (i == index) change(lines) else lines })

    fun change(side: Int, line: Line) = side(side) { lines -> lines.map { if (it.key == line.key) line else it } }

    fun remove(side: Int, key: Int) = side(side) { lines -> lines.filter { it.key != key } }

    /** @return the new line's key too, for the cursor to go there */
    fun addLine(side: Int, after: Int? = null): Pair<Draft, Int> {
        val key = nextKey
        return side(side) { lines ->
            val at = lines.indexOfFirst { it.key == after }.takeIf { it >= 0 }?.plus(1) ?: lines.size
            lines.take(at) + Line(key) + lines.drop(at)
        } to key
    }

    fun addSide() = copy(sides = sides + listOf(emptyList()))

    fun removeSide(index: Int) = copy(sides = sides.filterIndexed { i, _ -> i != index }.ifEmpty { listOf(emptyList()) })

    /** Several lines pasted in the place of one. If they are numbered like B2, each goes to its side. */
    fun paste(side: Int, key: Int, text: String): Draft {
        val pasted = text.lines().mapNotNull(::parse)
        if (pasted.isEmpty()) return this
        var free = nextKey
        val lines = pasted.map { it.copy(line = it.line.copy(key = free++)) }
        val here = sides[side]
        val at = here.indexOfFirst { it.key == key }.coerceAtLeast(0)
        if (format == Format.CD || lines.any { it.side == null }) {
            return side(side) { here.take(at) + lines.map { it.line } + here.drop(at + 1) }
        }
        val bySide = lines.groupBy({ it.side!! }, { it.line })
        val rest = side(side) { here.filter { it.key != key } }.sides
        return copy(sides = List(maxOf(rest.size, bySide.keys.max() + 1)) { rest.getOrNull(it).orEmpty() + bySide[it].orEmpty() })
    }

    /** @param old the album being changed, whose other facts are kept */
    fun album(old: Album? = null): Album {
        val names = if (format == old?.disc?.format && of(old).size == size) old.disc.formatName else size?.let { "$it\" Vinyl" }
        val disc = (old?.disc ?: Disc(title = "", artist = "", format = format)).copy(
            title = title.trim(), artist = artist.trim(), format = format, formatName = names, year = year.toIntOrNull(),
            label = label.trim().ifEmpty { null }, catalogNumber = catalogNumber.trim().ifEmpty { null },
            barcode = barcode.ifEmpty { null }, photo = photo,
        )
        // Untouched tracks stay as the archive numbers them, which isn't always A1, A2.
        if (old != null && format == old.disc.format && sides == of(old).sides) return Album(disc, old.tracks)
        var position = 0
        val tracks = sides.flatMapIndexed { side, lines ->
            lines.filter { it.title.isNotBlank() }.mapIndexed { i, line ->
                Track(
                    medium = if (format == Format.VINYL) side / 2 + 1 else side + 1,
                    position = ++position, number = number(side, i), title = line.title.trim(), lengthMs = milliseconds(line.length),
                )
            }
        }
        return Album(disc, tracks)
    }

    private data class Pasted(val side: Int?, val line: Line)

    companion object {
        private val NUMBER = Regex("^(?:([A-Za-z])(\\d{1,2})|\\d{1,2})(?:\\s*[.):–-]\\s*|\\s+)(?=\\S)")
        private val BARE_NUMBER = Regex("^\\d{1,2}\\s+(?=\\S)")
        private val LENGTH = Regex("[\\s(\\[–-]*\\b((?:\\d{1,2}:)?\\d{1,2}:\\d{2})[)\\]]?$")

        fun of(album: Album) = Draft(
            format = album.disc.format, title = album.disc.title, artist = album.disc.artist,
            year = album.disc.year?.toString().orEmpty(),
            size = album.disc.formatName?.let { Regex("^(\\d+)\"").find(it) }?.groupValues?.get(1)?.toIntOrNull(),
            label = album.disc.label.orEmpty(), catalogNumber = album.disc.catalogNumber.orEmpty(),
            barcode = album.disc.barcode.orEmpty(), photo = album.disc.photo,
            sides = run {
                var key = 0
                album.sides().map { side ->
                    side.tracks.map { Line(++key, it.title, it.lengthMs?.let(::formatLength).orEmpty().filter(Char::isDigit)) }
                }.ifEmpty { listOf(emptyList()) }
            },
        )

        fun milliseconds(digits: String): Long? {
            val number = digits.toLongOrNull()?.takeIf { it > 0 } ?: return null
            return (number / 10_000 * 3600 + number / 100 % 100 * 60 + number % 100) * 1000
        }

        /** A line of a track list copied from somewhere: "A1. Title (3:45)", "02 Title 3:45" or just the title. */
        private fun parse(text: String): Pasted? {
            val line = text.trim()
            val length = LENGTH.find(line)
            val rest = if (length == null) line else line.take(length.range.first)
            val number = NUMBER.find(rest)
            // "7 Seconds" and "99 Luftballons" are titles: a bare number counts only with something after it.
            val counted = number != null && BARE_NUMBER.find(rest)?.value != number.value || Regex("^0\\d\\s").containsMatchIn(rest)
            val title = (if (counted) rest.drop(number!!.value.length) else rest).trim()
            if (title.isEmpty()) return null
            val side = number?.takeIf { counted }?.groupValues?.get(1)?.takeIf { it.isNotEmpty() }?.let { it.uppercase()[0] - 'A' }
            return Pasted(side, Line(0, title, length?.groupValues?.get(1)?.filter(Char::isDigit).orEmpty()))
        }
    }
}
