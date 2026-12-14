package tiome.denismedia.com.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.math.ceil
import kotlin.math.roundToInt

/** CSS box shadows from 1.8.93, rasterized once per size rather than per animation frame. */
@Composable
internal fun Modifier.tiomeCssShadow(radius: Dp, blur: Dp, offsetY: Dp, color: Color, spread: Dp = 0.dp): Modifier = then(remember(radius, blur, offsetY, color, spread) { Modifier.drawWithCache {
    // A soft shadow needs logical-pixel detail, not a full xxhdpi-sized bitmap.
    // Preserve its on-screen geometry while avoiding 9x allocation at density 3.
    val rasterScale = 1f / density.coerceAtLeast(1f)
    val blurPx = blur.toPx() * rasterScale
    val offsetPx = offsetY.toPx() * rasterScale
    val spreadPx = spread.toPx() * rasterScale
    val widthPx = size.width * rasterScale
    val heightPx = size.height * rasterScale
    val margin = ceil(blurPx * 1.8f + kotlin.math.abs(offsetPx) + kotlin.math.abs(spreadPx)).toInt()
    val width = ceil(widthPx).toInt().coerceAtLeast(1)
    val height = ceil(heightPx).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width + margin * 2, height + margin * 2, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        // CSS blur uses half the declared blur radius as the Gaussian sigma.
        maskFilter = BlurMaskFilter((blurPx * .866f).coerceAtLeast(.1f), BlurMaskFilter.Blur.NORMAL)
    }
    val inset = margin.toFloat() - spreadPx
    Canvas(bitmap).drawRoundRect(inset, inset + offsetPx, margin + widthPx + spreadPx, margin + heightPx + spreadPx + offsetPx,
        (radius.toPx() * rasterScale + spreadPx).coerceAtLeast(0f), (radius.toPx() * rasterScale + spreadPx).coerceAtLeast(0f), paint)
    val image = bitmap.asImageBitmap()
    onDrawBehind { drawImage(image, srcSize = IntSize(bitmap.width, bitmap.height),
        dstOffset = IntOffset((-margin / rasterScale).roundToInt(), (-margin / rasterScale).roundToInt()),
        dstSize = IntSize((bitmap.width / rasterScale).roundToInt(), (bitmap.height / rasterScale).roundToInt()),
        filterQuality = FilterQuality.Medium) }
} })
