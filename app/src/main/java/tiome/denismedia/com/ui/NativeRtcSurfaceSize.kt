package tiome.denismedia.com.ui

/** The viewport stays identical; do not render a 720p call into a 2K/4K phone-sized buffer. */
internal fun nativeRtcSurfaceSize(width: Int, height: Int): Pair<Int, Int> {
    val w = width.coerceAtLeast(1)
    val h = height.coerceAtLeast(1)
    val scale = minOf(1.0, 1280.0 / maxOf(w, h), kotlin.math.sqrt(921_600.0 / (w.toDouble() * h)))
    return (w * scale).toInt().coerceAtLeast(1) to (h * scale).toInt().coerceAtLeast(1)
}
