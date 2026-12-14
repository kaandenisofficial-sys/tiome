package tiome.denismedia.com.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.StartOffsetType
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import tiome.denismedia.com.R

@Composable
internal fun TiomeFlameMark(
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onBackground,
) {
    // The web BrandMark masks the supplied JPG: alpha = green * 1.16 - .16.
    // Use the same source/crop/matrix, not a hand-traced approximation.
    val resources = LocalContext.current.resources
    val source = remember { TiomeBrandMask.get(resources) }
    val paint = remember(tint) { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = android.graphics.PorterDuffColorFilter(tint.toArgb(), android.graphics.PorterDuff.Mode.SRC_IN)
    } }
    Canvas(modifier) {
        val scale = minOf(size.width / 272f, size.height / 343f)
        val width = 272f * scale
        val height = 343f * scale
        val x = (size.width - width) / 2f
        val y = (size.height - height) / 2f
        drawIntoCanvas { it.nativeCanvas.drawBitmap(source, null, android.graphics.RectF(x, y, x + width, y + height), paint) }
    }
}

/** Filter before downsampling, and never density-scale the source crop coordinates. */
private object TiomeBrandMask {
    private var cached: android.graphics.Bitmap? = null
    @Synchronized fun get(resources: android.content.res.Resources): android.graphics.Bitmap {
        cached?.let { return it }
        val source = android.graphics.BitmapFactory.decodeResource(resources, R.drawable.tiome_brand_source, android.graphics.BitmapFactory.Options().apply { inScaled = false })
        check(source.width == 512 && source.height == 512) { "Unexpected brand source dimensions" }
        source.density = android.graphics.Bitmap.DENSITY_NONE
        val result = android.graphics.Bitmap.createBitmap(272, 343, android.graphics.Bitmap.Config.ARGB_8888)
        result.density = android.graphics.Bitmap.DENSITY_NONE
        val paint = android.graphics.Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(floatArrayOf(
            0f, 0f, 0f, 0f, 255f,
            0f, 0f, 0f, 0f, 255f,
            0f, 0f, 0f, 0f, 255f,
            0f, 1.16f, 0f, 0f, -40.8f,
        )) }
        // The point overload auto-scales between resource and canvas densities.
        // An explicit crop/destination also prevents a high-dpi all-transparent crop.
        android.graphics.Canvas(result).drawBitmap(source, android.graphics.Rect(120, 88, 392, 431), android.graphics.Rect(0, 0, 272, 343), paint)
        result.setHasMipMap(true)
        source.recycle()
        cached = result
        return result
    }
}

/** Matches the web flame: only transform and opacity animate, so it remains GPU-cheap. */
@Composable
internal fun TiomeAnimatedFlame(
    size: Dp = 40.dp,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "tiome-flame")
    val stretch by transition.animateFloat(
        initialValue = .985f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(tween(625, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "tiome-flame-stretch",
    )
    val sway by transition.animateFloat(
        initialValue = -1f,
        targetValue = .8f,
        animationSpec = infiniteRepeatable(tween(625, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "tiome-flame-sway",
    )
    val glow by transition.animateFloat(
        initialValue = .07f,
        targetValue = .14f,
        animationSpec = infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "tiome-flame-glow",
    )
    val ember by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "tiome-flame-ember",
    )
    Box(modifier = modifier.size(width = size * .79f, height = size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().scale(1.35f)) {
            drawCircle(brush = Brush.radialGradient(listOf(tint.copy(alpha = glow), Color.Transparent)))
        }
        TiomeFlameMark(
            tint = tint,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = 2f - stretch
                scaleY = stretch
                rotationZ = sway
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, .88f)
            },
        )
        Box(
            Modifier.align(Alignment.TopCenter)
                .offset(x = 5.dp, y = (-18).dp * ember)
                .size((size.value * .035f).coerceAtLeast(2f).dp)
                .alpha(kotlin.math.sin(Math.PI.toFloat() * ember).coerceAtLeast(0f))
                .background(tint, CircleShape),
        )
    }
}

private val TiomeCssEaseInOut = CubicBezierEasing(.42f, 0f, .58f, 1f)

@Composable
internal fun TiomeQuickVideoSearchRings(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "quick-video-css-radar")
    val ping by transition.animateFloat(0f, 0f, infiniteRepeatable(keyframes {
        durationMillis = 1_000
        0f at 0 using CubicBezierEasing(0f, 0f, .2f, 1f)
        1f at 750
        1f at 1_000
    }), label = "radar-ping")
    val pulse by transition.animateFloat(1f, 1f, infiniteRepeatable(keyframes {
        durationMillis = 2_000
        1f at 0 using CubicBezierEasing(.4f, 0f, .6f, 1f)
        .5f at 1_000 using CubicBezierEasing(.4f, 0f, .6f, 1f)
        1f at 2_000
    }), label = "radar-pulse")
    Box(modifier.size(160.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = 1f + ping; scaleY = 1f + ping; alpha = 1f - ping }.border(1.dp, Color.Black.copy(alpha = .35f), CircleShape))
        Box(Modifier.size(120.dp).alpha(pulse).border(1.dp, Color.Black.copy(alpha = .45f), CircleShape))
    }
}

/** Exact native counterpart of the 1.8.93 104x132 noir splash mark. */
@Composable
internal fun TiomeSplashFlame(
    size: Dp = 132.dp,
    tint: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    val width = size * (104f / 132f)
    val transition = rememberInfiniteTransition(label = "tiome-splash-flame")
    val scaleX by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(keyframes {
            durationMillis = 1_250
            1f at 0 using TiomeCssEaseInOut
            .96f at 350 using TiomeCssEaseInOut
            1.025f at 663 using TiomeCssEaseInOut
            .985f at 963 using TiomeCssEaseInOut
            1f at 1_250
        }),
        label = "tiome-splash-flame-x",
    )
    val scaleY by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(keyframes {
            durationMillis = 1_250
            1f at 0 using TiomeCssEaseInOut
            1.045f at 350 using TiomeCssEaseInOut
            .985f at 663 using TiomeCssEaseInOut
            1.03f at 963 using TiomeCssEaseInOut
            1f at 1_250
        }),
        label = "tiome-splash-flame-y",
    )
    val rotation by transition.animateFloat(
        initialValue = -1f,
        targetValue = -1f,
        animationSpec = infiniteRepeatable(keyframes {
            durationMillis = 1_250
            -1f at 0 using TiomeCssEaseInOut
            1f at 350 using TiomeCssEaseInOut
            -.7f at 663 using TiomeCssEaseInOut
            .6f at 963 using TiomeCssEaseInOut
            -1f at 1_250
        }),
        label = "tiome-splash-flame-rotation",
    )
    val bodyAlpha by transition.animateFloat(
        initialValue = .94f,
        targetValue = .94f,
        animationSpec = infiniteRepeatable(keyframes {
            durationMillis = 1_250
            .94f at 0 using TiomeCssEaseInOut
            1f at 350 using TiomeCssEaseInOut
            .9f at 663 using TiomeCssEaseInOut
            1f at 963 using TiomeCssEaseInOut
            .94f at 1_250
        }),
        label = "tiome-splash-flame-alpha",
    )
    val glowAlpha by transition.animateFloat(
        initialValue = .08f,
        targetValue = .15f,
        animationSpec = infiniteRepeatable(tween(1_700, easing = TiomeCssEaseInOut), RepeatMode.Reverse),
        label = "tiome-splash-glow-alpha",
    )
    val glowScale by transition.animateFloat(
        initialValue = .9f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(1_700, easing = TiomeCssEaseInOut), RepeatMode.Reverse),
        label = "tiome-splash-glow-scale",
    )

    Box(modifier = modifier.size(width = width, height = size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(width = width * 1.6f, height = size * 1.6f).scale(glowScale)) {
            drawOval(
                brush = Brush.radialGradient(listOf(tint.copy(alpha = glowAlpha), Color.Transparent)),
            )
        }
        TiomeFlameMark(
            tint = tint,
            modifier = Modifier
                .size(width = width * .8f, height = size)
                .graphicsLayer {
                    this.scaleX = scaleX
                    this.scaleY = scaleY
                    rotationZ = rotation
                    alpha = bodyAlpha
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, .88f)
                },
        )
        TiomeSplashEmber(size, width, .42f, 0, tint)
        TiomeSplashEmber(size, width, .62f, 850, tint)
    }
}

@Composable
private fun BoxScope.TiomeSplashEmber(size: Dp, width: Dp, left: Float, offsetMillis: Int, tint: Color) {
    val transition = rememberInfiniteTransition(label = "tiome-splash-ember-$offsetMillis")
    val spec = infiniteRepeatable(
        animation = keyframes {
            durationMillis = 1_900
            0f at 0
            0f at 285
            1f at 1_615
            1f at 1_900
        },
        repeatMode = RepeatMode.Restart,
        initialStartOffset = StartOffset(offsetMillis, StartOffsetType.FastForward),
    )
    val travel by transition.animateFloat(0f, 1f, spec, label = "tiome-splash-ember-travel-$offsetMillis")
    val emberAlpha by transition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1_900
                0f at 0
                .65f at 285
                0f at 1_615
                0f at 1_900
            },
            repeatMode = RepeatMode.Restart,
            initialStartOffset = StartOffset(offsetMillis, StartOffsetType.FastForward),
        ),
        label = "tiome-splash-ember-alpha-$offsetMillis",
    )
    Box(
        Modifier
            .align(Alignment.TopStart)
            .offset(x = width * left + 4.dp * travel, y = size * .2f - 24.dp * travel)
            .size(width = width * .05f, height = size * .07f)
            .graphicsLayer {
                scaleX = 1f - .8f * travel
                scaleY = 1f - .8f * travel
                alpha = emberAlpha
            }
            .background(color = tint, shape = CircleShape),
    )
}

internal fun Modifier.tiomeHairline(color: Color): Modifier = border(1.dp, color, CircleShape)

@Composable
internal fun tiomeIsDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < .2f

@Composable
internal fun tiomeGlassColor(strong: Boolean = false): Color = if (tiomeIsDark()) {
    Color(0xFF171717)
} else {
    Color.White
}

@Composable
internal fun tiomeGlassLine(): Color = MaterialTheme.colorScheme.outline

/** monochrome.css is imported after index.css and replaces its old gradients. */
@Composable
internal fun TiomeScreenBackdrop(modifier: Modifier = Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.background))
}

/** 1.8.93 page-loader overlay: transparent glass, 24dp blur, 104x132 flame. */
@Composable
internal fun TiomePageFlameOverlay(progress: Float, modifier: Modifier = Modifier) {
    val alpha = when {
        progress <= .28f -> (progress / .28f).coerceIn(0f, 1f)
        progress <= .58f -> 1f
        else -> ((1f - progress) / .42f).coerceIn(0f, 1f)
    }
    val movement = if (progress <= .4f) progress / .4f else (progress - .4f) / .6f
    val y = if (progress <= .4f) 7f * (1f - movement) else -3f * movement
    val scale = if (progress <= .4f) .93f + .07f * movement else 1f - .02f * movement
    Box(
        modifier = modifier.graphicsLayer { this.alpha = alpha },
        contentAlignment = Alignment.Center,
    ) {
        TiomeSplashFlame(
            size = 132.dp,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.graphicsLayer {
                translationY = y.dp.toPx()
                scaleX = scale
                scaleY = scale
            },
        )
    }
}
