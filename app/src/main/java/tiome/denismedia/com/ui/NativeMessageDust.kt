package tiome.denismedia.com.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

internal data class NativeDustTile(
    val left: Int, val top: Int, val width: Int, val height: Int,
    val delay: Float, val dx: Float, val dy: Float,
) {
    fun phase(progress: Float): Float = ((progress - delay) / (1f - delay)).coerceIn(0f, 1f)
}

/** A fixed, bounded grid; never allocate/crop one bitmap per particle or animation frame. */
internal fun nativeDustTiles(width: Int, height: Int, seed: Int): List<NativeDustTile> {
    if (width <= 0 || height <= 0) return emptyList()
    val columns = minOf(18, width)
    val rows = minOf(8, height)
    return List(columns * rows) { index ->
        val x = index % columns; val y = index / columns
        val left = x * width / columns; val top = y * height / rows
        val noise = ((seed.toLong() + index * 1103515245L).ushr(8) and 1023L).toFloat() / 1023f
        NativeDustTile(left, top, (x + 1) * width / columns - left, (y + 1) * height / rows - top,
            (1f - x.toFloat() / columns) * .16f + noise * .08f,
            26f + noise * 76f, -8f - noise * 42f)
    }
}

internal data class NativeDustEvidence(val id: String, val progress: Float, val tiles: Int, val bitmap: Boolean, val opaqueSamples: Int = 0)
// Debug fixtures observe actual draw frames without adding production I/O or message-content logging.
internal val LocalNativeDustObserver = staticCompositionLocalOf<((NativeDustEvidence) -> Unit)?> { null }
internal val LocalNativeDustBitmapEnabled = staticCompositionLocalOf { true }

@Composable
internal fun NativeDissolvingMessage(
    id: String,
    dissolving: Boolean,
    onFinished: () -> Unit,
    content: @Composable () -> Unit,
) {
    val graphics = LocalGraphicsContext.current
    val layer = remember(graphics, id) { graphics.createGraphicsLayer() }
    DisposableEffect(layer) { onDispose { graphics.releaseGraphicsLayer(layer) } }
    val density = LocalDensity.current
    var measured by remember(id) { mutableStateOf(IntSize.Zero) }
    var snapshot by remember(id) { mutableStateOf<ImageBitmap?>(null) }
    var preparingSnapshot by remember(id) { mutableStateOf(true) }
    val progress = remember(id) { Animatable(0f) }
    val completed by rememberUpdatedState(onFinished)
    val observe = LocalNativeDustObserver.current
    val bitmapEnabled = LocalNativeDustBitmapEnabled.current
    val tiles = remember(id, measured) { nativeDustTiles(measured.width, measured.height, id.hashCode()) }
    var opaqueSamples by remember(id) { mutableStateOf(0) }
    LaunchedEffect(dissolving) {
        if (!dissolving) return@LaunchedEffect
        try {
            if (bitmapEnabled && measured != IntSize.Zero) {
                // Capture while the original child draw layers are still alive, not after disposal.
                withFrameNanos { }
                snapshot = withTimeoutOrNull(200L) { layer.toImageBitmap() }
                if (observe != null) {
                    val image = snapshot
                    if (image != null) {
                        val pixels = IntArray(image.width * image.height)
                        image.readPixels(pixels)
                        opaqueSamples = pixels.count { (it ushr 24) != 0 }
                    }
                }
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            // Older/low-memory renderers can use the lightweight particle fallback.
        }
        preparingSnapshot = false
        progress.animateTo(1f, tween(480, easing = LinearEasing))
        snapshot = null
        observe?.invoke(NativeDustEvidence(id, 1f, tiles.size, false, opaqueSamples))
        completed()
    }
    if (!dissolving || preparingSnapshot && bitmapEnabled) {
        Box(Modifier.fillMaxWidth().onSizeChanged { measured = it }.drawWithContent {
            // DrawScope.record redirects the content canvas; the raw layer member does not.
            layer.record {
                this@drawWithContent.drawContent()
            }
            drawLayer(layer)
        }) { content() }
    } else {
        // The paused original bubble is disposed as soon as its single snapshot is captured.
        Canvas(Modifier.fillMaxWidth().height(with(density) { measured.height.toDp() }).testTag("message-dust-$id")) {
            if (preparingSnapshot && bitmapEnabled) {
                drawLayer(layer)
                return@Canvas
            }
            val frame = progress.value
            val bitmap = snapshot
            tiles.forEach { tile ->
                val phase = tile.phase(frame)
                if (phase < 1f) {
                    val drift = phase * phase
                    val x = tile.left + tile.dx * this.density * drift
                    val y = tile.top + tile.dy * this.density * drift
                    val alpha = 1f - phase
                    if (bitmap != null) {
                        drawImage(bitmap, srcOffset = IntOffset(tile.left, tile.top), srcSize = IntSize(tile.width, tile.height),
                            dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
                            dstSize = IntSize((tile.width * (1f - phase * .7f)).roundToInt().coerceAtLeast(1),
                                (tile.height * (1f - phase * .7f)).roundToInt().coerceAtLeast(1)), alpha = alpha)
                    } else {
                        drawCircle(Color(0xFFA1A1AA).copy(alpha = alpha * .5f),
                            radius = (1.4f + 1.2f * (1f - phase)) * this.density,
                            center = Offset(x + tile.width / 2f, y + tile.height / 2f))
                    }
                }
            }
            observe?.invoke(NativeDustEvidence(id, frame, tiles.size, bitmap != null, opaqueSamples))
        }
    }
}
