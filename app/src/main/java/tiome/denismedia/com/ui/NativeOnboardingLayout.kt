package tiome.denismedia.com.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Compact the decoration and spacing before shrinking any interactive control. */
internal data class NativeOnboardingMetrics(val tier: Int = 0, val keyboard: Boolean = false, val veryShort: Boolean = false, val tight: Boolean = false, val extraShort: Boolean = false) {
    fun dimension(normal: Float, compact: Float, short: Float = compact, minimum: Float = short): Dp =
        when (tier) { 0 -> normal; 1 -> compact; else -> if (tight) minimum else short }.dp

    val topPadding get() = dimension(38f, 20f, 8f, 4f)
    val bottomPadding get() = dimension(32f, 20f, 8f, 4f)
    val headerGap get() = dimension(24f, 16f, 8f, 4f)
    val sectionGap get() = dimension(16f, 12f, 8f, 6f)
    val iconSize get() = dimension(64f, 48f, 40f)
    val buttonHeight get() = dimension(54f, 52f, 48f)
    val photoHeight get() = if (extraShort) 128.dp else dimension(376f, 256f, 172f)
    val wheelRowHeight get() = dimension(58f, 48f, 42f)
    val wheelHeight get() = wheelRowHeight * 3 + 4.dp
    val headlineSize get() = when (tier) { 0 -> 24f; 1 -> 22f; else -> 20f }
    val bodySize get() = if (tier == 2) 12f else 14f
}

internal fun nativeOnboardingMetrics(heightDp: Float, fontScale: Float, keyboard: Boolean, denseText: Boolean = false): NativeOnboardingMetrics {
    val scale = fontScale.coerceAtLeast(1f)
    // Long rules wrap into more lines as well as taller lines at larger font sizes.
    val readingHeight = heightDp / scale / if (denseText) scale else 1f
    return NativeOnboardingMetrics(
        tier = when { readingHeight < 570f || keyboard -> 2; readingHeight < 740f -> 1; else -> 0 },
        keyboard = keyboard,
        veryShort = readingHeight < 500f,
        tight = readingHeight < 500f,
        extraShort = readingHeight < 360f,
    )
}

internal val LocalNativeOnboardingMetrics = staticCompositionLocalOf { NativeOnboardingMetrics() }

internal data class NativeOnboardingSections(val middleY: Int, val footerY: Int, val fits: Boolean)

internal fun nativeOnboardingSections(height: Int, header: Int, middle: Int, footer: Int, gap: Int, mode: String): NativeOnboardingSections {
    val gaps = if (header > 0 && middle > 0) gap else 0
    val footerGap = if (footer > 0) gap else 0
    val minimum = header + gaps + middle + footerGap + footer
    val empty = (height - minimum).coerceAtLeast(0)
    val middleY = header + gaps + when (mode) {
        "three-auto" -> empty / 3
        "center" -> empty / 2
        "bottom" -> empty
        else -> 0
    }
    return NativeOnboardingSections(middleY, height - footer, minimum <= height)
}

internal data class NativeOnboardingLayoutEvidence(
    val step: Int, val height: Int, val header: Int, val middle: Int, val footer: Int,
    val middleY: Int, val footerY: Int, val fits: Boolean, val keyboard: Boolean,
)

internal val LocalNativeOnboardingLayoutObserver = staticCompositionLocalOf<((NativeOnboardingLayoutEvidence) -> Unit)?> { null }
