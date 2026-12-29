package io.github.andreche42.solco.data

/** What can be on top of the turntable at once: a side of a record, or a CD. */
data class Side(val medium: Int, val letter: String?, val tracks: List<Track>)

/** Records number their tracks A1, A2, B1; CDs count from 1. */
fun Album.sides(): List<Side> = tracks
    .sortedWith(compareBy({ it.medium }, { it.position }))
    .groupBy { track ->
        val letter = track.number.takeWhile { it.isLetter() }.uppercase()
        track.medium to letter.takeIf { disc.format == Format.VINYL && it.isNotEmpty() }
    }
    .map { (key, tracks) -> Side(key.first, key.second, tracks) }

/**
 * Where each track starts between the edge (0) and the label (1), with the end of the last one.
 * Longer tracks take more room, as they do on a record.
 */
fun Side.grooves(): List<Float> {
    val known = tracks.mapNotNull { it.lengthMs?.takeIf { ms -> ms > 0 } }
    val usual = if (known.isEmpty()) 1.0 else known.average()
    val lengths = tracks.map { it.lengthMs?.takeIf { ms -> ms > 0 }?.toDouble() ?: usual }
    val total = lengths.sum()
    return lengths.runningFold(0.0) { sum, length -> sum + length }.map { (it / total).toFloat() }
}

fun formatLength(ms: Long): String {
    val seconds = (ms + 500) / 1000
    val (h, m, s) = Triple(seconds / 3600, seconds / 60 % 60, seconds % 60)
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
