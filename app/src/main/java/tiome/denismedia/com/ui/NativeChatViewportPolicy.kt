package tiome.denismedia.com.ui

internal data class NativeChatViewportSample(
    val height: Int, val atEnd: Boolean, val items: Int, val newestTimestamp: Long,
)

/** A keyboard/window resize follows the tail only when the reader was there. */
internal fun shouldFollowNativeChatResize(previousHeight: Int, height: Int, wasAtEnd: Boolean): Boolean =
    previousHeight > 0 && height > 0 && previousHeight != height && wasAtEnd

internal fun nativeChatComposerHeightDp(heightDp: Float, fontScale: Float): Float {
    val base = when { heightDp < 240f -> 52f; heightDp < 280f -> 56f; heightDp < 360f -> 72f; else -> 92f }
    return maxOf(base, 24f * fontScale.coerceAtLeast(1f) + 20f)
}

/** Avoid needless wrapping when the keyboard leaves only a very short list. */
internal fun nativeChatBubbleWidthFraction(heightDp: Float): Float = if (heightDp < 240f) .95f else .75f
