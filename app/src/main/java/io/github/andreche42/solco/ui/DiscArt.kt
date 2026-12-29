package io.github.andreche42.solco.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.andreche42.solco.data.Format

/** Parts of a disc, as fractions of its radius. */
object DiscShape {
    const val FIRST_GROOVE = 0.95f
    const val LAST_GROOVE = 0.42f
    const val LABEL = 0.35f
    const val CD_HUB = 0.30f
    const val CD_HOLE = 0.13f

    /** From a place between the first groove (0) and the last (1). */
    fun radiusAt(place: Float) = FIRST_GROOVE + (LAST_GROOVE - FIRST_GROOVE) * place
}

private val Wax = Color(0xFF17151A)
private val Silver = Color(0xFFD9DCE3)

/** The album cover, or its title on a plain sleeve when there is none. Tries each source in turn. */
@Composable
fun Cover(sources: List<Any>, title: String, artist: String, modifier: Modifier = Modifier, plain: Boolean = false) {
    var attempt by remember(sources) { mutableIntStateOf(0) }
    var shown by remember(sources) { mutableIntStateOf(-1) }
    val colors = MaterialTheme.colorScheme
    Box(modifier.drawBehind { drawRect(colors.secondaryContainer) }, Alignment.Center) {
        if (shown < 0) {
            Canvas(Modifier.fillMaxSize()) {
                for (i in 1..6) {
                    drawCircle(
                        colors.onSecondaryContainer.copy(alpha = 0.10f),
                        radius = size.width * 0.17f * i,
                        center = Offset(size.width, size.height),
                        style = Stroke(size.width * 0.012f),
                    )
                }
            }
            if (!plain) {
                Text(
                    if (artist.isBlank()) title else "$title\n$artist",
                    Modifier.padding(10.dp),
                    color = colors.onSecondaryContainer,
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        sources.getOrNull(attempt)?.let { source ->
            AsyncImage(
                model = source,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { shown = attempt },
                onError = { attempt++ },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** A record or a CD seen from above, without the light on it. The label or the print is the cover; a CD that is not [printed] shows its silver side. */
@Composable
fun DiscFace(
    format: Format,
    sources: List<Any>,
    modifier: Modifier = Modifier,
    grooves: List<Float> = listOf(0f, 0.22f, 0.4f, 0.61f, 0.8f, 1f),
    printed: Boolean = true,
) {
    Box(modifier, Alignment.Center) {
        when (format) {
            Format.VINYL -> {
                Canvas(Modifier.fillMaxSize()) { drawWax(grooves) }
                Cover(sources, "", "", Modifier.fillMaxSize(DiscShape.LABEL).clip(CircleShape), plain = true)
                Canvas(Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2
                    drawCircle(Color.Black.copy(alpha = 0.25f), r * DiscShape.LABEL, style = Stroke(r * 0.008f))
                    drawCircle(Color(0xFFE8E4DE), r * 0.026f)
                }
            }
            Format.CD -> Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithCache {
                        onDrawWithContent {
                            val r = size.minDimension / 2
                            drawCircle(Silver, r)
                            drawContent()
                            // The clear plastic around the hole.
                            drawCircle(Silver, r * DiscShape.CD_HUB)
                            drawCircle(Color.Black.copy(alpha = 0.18f), r * DiscShape.CD_HUB, style = Stroke(r * 0.012f))
                            drawCircle(Color.Black.copy(alpha = 0.10f), r * 0.21f, style = Stroke(r * 0.02f))
                            drawCircle(Color.Transparent, r * DiscShape.CD_HOLE, blendMode = BlendMode.Clear)
                        }
                    },
                Alignment.Center,
            ) {
                if (printed) Cover(sources, "", "", Modifier.fillMaxSize(0.96f).clip(CircleShape), plain = true)
            }
        }
    }
}

private fun DrawScope.drawWax(grooves: List<Float>) {
    val r = size.minDimension / 2
    drawCircle(Wax, r)
    drawCircle(Color.White.copy(alpha = 0.30f), r * 0.99f, style = Stroke(r * 0.012f))
    val rings = 46
    for (i in 0..rings) {
        val radius = r * DiscShape.radiusAt(i / rings.toFloat())
        drawCircle(Color.White.copy(alpha = if (i % 3 == 0) 0.075f else 0.035f), radius, style = Stroke(r * 0.004f))
    }
    // The smooth bands between a track and the next.
    grooves.forEach { place ->
        drawCircle(Color.Black, r * DiscShape.radiusAt(place), style = Stroke(r * 0.014f))
        drawCircle(Color.White.copy(alpha = 0.16f), r * DiscShape.radiusAt(place), style = Stroke(r * 0.004f))
    }
}

/** The light of the room on the disc. It stays put while the disc turns under it. */
fun Modifier.discLight(format: Format): Modifier = drawWithCache {
    val brush = when (format) {
        Format.VINYL -> {
            val (on, off) = Color.White.copy(alpha = 0.20f) to Color.Transparent
            Brush.sweepGradient(
                0f to off, 0.07f to off, 0.125f to on, 0.18f to off,
                0.57f to off, 0.625f to on, 0.68f to off, 1f to off,
            )
        }
        Format.CD -> {
            val off = Color.Transparent
            fun tint(hex: Long) = Color(hex).copy(alpha = 0.42f)
            Brush.sweepGradient(
                0f to off, 0.05f to tint(0xFF7DF9FF), 0.10f to tint(0xFFFFFFFF), 0.15f to tint(0xFFFF9DF0), 0.21f to off,
                0.55f to off, 0.60f to tint(0xFFFFF29A), 0.65f to tint(0xFFFFFFFF), 0.70f to tint(0xFF9DB8FF), 0.76f to off,
                1f to off,
            )
        }
    }
    onDrawWithContent {
        drawContent()
        val r = size.minDimension / 2
        val inner = if (format == Format.VINYL) DiscShape.LABEL else DiscShape.CD_HUB
        drawCircle(brush, r * (1 + inner) / 2, style = Stroke(r * (1 - inner)))
    }
}

/** A sleeve on the shelf, with its disc coming out: black for vinyls, silver for CDs. Best a little wider than tall. */
@Composable
fun Sleeve(
    format: Format,
    sources: List<Any>,
    title: String,
    artist: String,
    modifier: Modifier = Modifier,
    cover: Modifier = Modifier,
) {
    Box(modifier) {
        DiscFace(
            format,
            sources,
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(0.92f)
                .aspectRatio(1f)
                .discLight(format),
            printed = false,
        )
        Cover(
            sources, title, artist,
            Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .aspectRatio(1f)
                .then(cover)
                .clip(MaterialTheme.shapes.large),
        )
    }
}

/** Something to wait with: a record that turns. */
@Composable
fun TurningRecord(modifier: Modifier = Modifier) {
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { angle = (it - start) / 1e9f * 200f % 360f }
    }
    val label = MaterialTheme.colorScheme.primary
    Canvas(modifier.graphicsLayer { rotationZ = angle }) {
        val r = size.minDimension / 2
        drawWax(listOf(0f, 0.35f, 0.7f, 1f))
        for (side in listOf(-60f, 120f)) {
            drawArc(
                Color.White.copy(alpha = 0.35f), side, 40f, false,
                topLeft = Offset(center.x - r * 0.7f, center.y - r * 0.7f),
                size = Size(r * 1.4f, r * 1.4f),
                style = Stroke(r * 0.05f),
            )
        }
        drawCircle(label, r * DiscShape.LABEL)
        drawCircle(Color.White, r * 0.05f)
    }
}
