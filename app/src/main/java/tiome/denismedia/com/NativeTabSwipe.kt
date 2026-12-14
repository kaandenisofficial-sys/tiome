package tiome.denismedia.com

import kotlin.math.abs

internal val nativeBottomDestinations = listOf(NativeTab.Discover, NativeTab.Feed, NativeTab.Chats)

internal fun nativeSwipedTab(tab: NativeTab, dx: Float, dy: Float, threshold: Float): NativeTab? {
    if (!dx.isFinite() || !dy.isFinite() || abs(dx) < threshold || abs(dx) <= abs(dy) * 1.4f) return null
    val index = nativeBottomDestinations.indexOf(tab)
    if (index < 0) return null
    // The middle Plus is a composer action, not a page; Settings lives in the header.
    return nativeBottomDestinations.getOrNull(index + if (dx < 0f) 1 else -1)
}
