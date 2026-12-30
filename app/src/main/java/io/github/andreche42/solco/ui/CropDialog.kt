package io.github.andreche42.solco.ui

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.andreche42.solco.R
import kotlin.math.min
import kotlin.math.roundToInt

/** Which square of a picture is the cover: it's moved and pinched under a frame. */
@Composable
fun CropDialog(picture: Bitmap, onCancel: () -> Unit, onDone: (Rect) -> Unit) {
    Dialog(onCancel, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        CropContent(picture, onCancel, onDone)
    }
}

@Composable
fun CropContent(picture: Bitmap, onCancel: () -> Unit, onDone: (Rect) -> Unit) {
    val image = remember(picture) { picture.asImageBitmap() }
    val short = min(picture.width, picture.height).toFloat()
    var zoom by remember { mutableFloatStateOf(1f) }
    // The middle of the frame, in the picture's pixels.
    var middle by remember { mutableStateOf(Offset(picture.width / 2f, picture.height / 2f)) }

    fun moveTo(new: Offset, newZoom: Float) {
        zoom = newZoom
        val half = short / zoom / 2
        middle = Offset(new.x.coerceIn(half, picture.width - half), new.y.coerceIn(half, picture.height - half))
    }

    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.crop_hint), Modifier.padding(24.dp),
            color = Color.White, textAlign = TextAlign.Center,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Canvas(
                Modifier.fillMaxSize().clipToBounds().pointerInput(picture) {
                    detectTransformGestures { _, pan, pinch, _ ->
                        val frame = min(size.width, size.height) * FRAME
                        val new = (zoom * pinch).coerceIn(1f, 6f)
                        moveTo(middle - pan / (frame / short * new), new)
                    }
                },
            ) {
                val frame = size.minDimension * FRAME
                val scale = frame / short * zoom
                val corner = Offset(center.x - frame / 2, center.y - frame / 2)
                drawImage(
                    image,
                    dstOffset = IntOffset((center.x - middle.x * scale).roundToInt(), (center.y - middle.y * scale).roundToInt()),
                    dstSize = IntSize((image.width * scale).roundToInt(), (image.height * scale).roundToInt()),
                )
                clipRect(corner.x, corner.y, corner.x + frame, corner.y + frame, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.6f)) }
                drawRect(Color.White, corner, Size(frame, frame), style = Stroke(2.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), Arrangement.SpaceBetween) {
            TextButton(onCancel) { Text(stringResource(R.string.cancel), color = Color.White) }
            Button({
                val side = (short / zoom).toInt().coerceAtLeast(1)
                val left = (middle.x - side / 2f).toInt().coerceIn(0, picture.width - side)
                val top = (middle.y - side / 2f).toInt().coerceIn(0, picture.height - side)
                onDone(Rect(left, top, left + side, top + side))
            }) { Text(stringResource(R.string.crop_done)) }
        }
    }
}

private const val FRAME = 0.88f
