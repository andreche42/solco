package io.github.andreche42.solco.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.andreche42.solco.R
import io.github.andreche42.solco.data.Format
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** The deck, measured in deck heights so that it scales with the screen. */
internal object Deck {
    const val WIDTH = 1.28f
    const val DISC = 0.44f
    val spindle = Offset(0.5f, 0.5f)
    val pivot = Offset(1.13f, 0.17f)
    const val ARM = 0.66f
    const val REST = 98f

    /** Degrees of the arm that put the needle on the disc at [radius], given as a fraction of the disc's. */
    fun armAt(radius: Float): Float {
        val toSpindle = spindle - pivot
        val distance = hypot(toSpindle.x, toSpindle.y)
        val r = radius * DISC
        val bend = acos((distance * distance + ARM * ARM - r * r) / (2 * distance * ARM))
        return ((atan2(toSpindle.y, toSpindle.x) - bend) * 180 / PI).toFloat()
    }

    fun needle(degrees: Float): Offset {
        val angle = degrees * PI.toFloat() / 180
        return pivot + Offset(cos(angle), sin(angle)) * ARM
    }
}

/**
 * The turntable with a disc on it.
 *
 * @param side counts the sides; an odd step flips a record over
 * @param grooves where the tracks of this side start, see [io.github.andreche42.solco.data.grooves]
 * @param track the one under the needle
 */
@Composable
fun Turntable(
    format: Format,
    cover: List<Any>,
    side: Int,
    grooves: List<Float>,
    track: Int,
    trackNumber: String,
    spinning: Boolean,
    onSpin: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Whoever turned animations off in Android doesn't want a disc that never stops.
    val still = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    var angle by remember { mutableFloatStateOf(0f) }
    var speed by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(spinning, format) {
        if (still) return@LaunchedEffect
        val full = if (format == Format.VINYL) 200f else 420f // a record makes 33 turns a minute
        val target = if (spinning) full else 0f
        var last = withFrameNanos { it }
        while (spinning || speed > 0f) {
            withFrameNanos { now ->
                val seconds = ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                val step = full * seconds / 1.1f
                speed = if (speed < target) minOf(speed + step, target) else maxOf(speed - step, target)
                angle = (angle + speed * seconds) % 360f
            }
        }
    }

    val landing = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { landing.animateTo(1f, tween(550, easing = FastOutSlowInEasing)) }

    val flip by animateFloatAsState(side * 180f, tween(700, easing = FastOutSlowInEasing), label = "flip")

    val arm = remember { Animatable(Deck.REST) }
    val place by rememberUpdatedState(DiscShape.radiusAt(grooves.getOrElse(track) { 0f }) - 0.012f)
    LaunchedEffect(spinning, track, side, format) {
        if (arm.value == Deck.REST && spinning) kotlinx.coroutines.delay(500) // the disc lands first
        arm.animateTo(if (spinning) Deck.armAt(place) else Deck.REST, tween(900, easing = FastOutSlowInEasing))
    }

    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.fillMaxWidth().aspectRatio(Deck.WIDTH),
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
    ) {
        BoxWithConstraints {
            val unit = maxHeight
            Canvas(Modifier.fillMaxSize()) {
                val h = size.height
                val center = Deck.spindle * h
                drawCircle(Color.Black.copy(alpha = 0.10f), h * 0.472f, center + Offset(0f, h * 0.012f))
                drawCircle(colors.primary, h * 0.462f, center)
                // The dots on the rim of the platter.
                for (i in 0 until 72) {
                    val a = 2 * PI.toFloat() * i / 72
                    drawCircle(colors.onPrimary.copy(alpha = 0.7f), h * 0.0035f, center + Offset(cos(a), sin(a)) * (h * 0.452f))
                }
            }
            Box(
                Modifier
                    .offset(unit * (Deck.spindle.x - Deck.DISC), unit * (Deck.spindle.y - Deck.DISC))
                    .size(unit * Deck.DISC * 2)
                    .graphicsLayer {
                        alpha = landing.value
                        val scale = 1.25f - 0.25f * landing.value + 0.10f * sin(flip * PI.toFloat() / 180).let { it * it }
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        rotationY = flip
                        cameraDistance = 16f * density
                    }.discLight(format),
                ) {
                    DiscFace(
                        format, cover,
                        Modifier.fillMaxSize().graphicsLayer {
                            // Seen from behind, the other side must not read as in a mirror.
                            if (cos(flip * PI.toFloat() / 180) < 0) scaleX = -1f
                            rotationZ = angle
                        },
                        grooves = grooves,
                    )
                }
            }
            if (format == Format.VINYL) {
                Canvas(Modifier.fillMaxSize()) {
                    val h = size.height
                    val pivot = Deck.pivot * h
                    val metal = colors.onPrimaryContainer
                    drawCircle(colors.surface.copy(alpha = 0.55f), h * 0.105f, pivot)
                    drawCircle(metal.copy(alpha = 0.25f), h * 0.105f, pivot, style = Stroke(h * 0.004f))
                    // Drawn pointing right, then turned.
                    rotate(arm.value, pivot) {
                        val shade = Color.Black.copy(alpha = 0.22f)
                        drawLine(shade, pivot + Offset(h * 0.01f, -h * 0.014f), pivot + Offset(h * 0.60f, -h * 0.014f), h * 0.02f, StrokeCap.Round)
                        drawRoundRect(metal, pivot + Offset(-h * 0.115f, -h * 0.032f), Size(h * 0.085f, h * 0.064f), CornerRadius(h * 0.018f))
                        drawLine(metal, pivot - Offset(h * 0.05f, 0f), pivot + Offset(h * 0.60f, 0f), h * 0.018f, StrokeCap.Round)
                        drawRoundRect(colors.tertiary, pivot + Offset(h * 0.575f, -h * 0.028f), Size(h * 0.105f, h * 0.056f), CornerRadius(h * 0.016f))
                    }
                    drawCircle(metal, h * 0.045f, pivot)
                    drawCircle(colors.primaryContainer, h * 0.018f, pivot)
                }
            } else {
                Surface(
                    Modifier.offset(unit * 1.0f, unit * 0.09f).size(unit * 0.21f, unit * 0.15f),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.inverseSurface,
                    contentColor = colors.inversePrimary,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            trackNumber.padStart(2, '0'),
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                        )
                    }
                }
            }
            FilledIconButton(
                { onSpin(!spinning) },
                Modifier.offset(unit * 1.145f - 24.dp, unit * 0.865f - 24.dp).size(48.dp),
            ) {
                Icon(
                    painterResource(if (spinning) R.drawable.ic_pause else R.drawable.ic_play),
                    stringResource(if (spinning) R.string.stop else R.string.spin),
                )
            }
        }
    }
}
