package tiome.denismedia.com

internal fun nativeBottomBarVisible(tab: NativeTab, overlay: NativeOverlay): Boolean =
    tab != NativeTab.Video && tab != NativeTab.Settings &&
        overlay !in setOf(NativeOverlay.DiscoveryFilters, NativeOverlay.OwnPosts, NativeOverlay.ProfilePreview)

internal fun nativeVideoReturnTab(previous: NativeTab, fallback: NativeTab): NativeTab =
    if (previous in nativeBottomDestinations) previous else fallback
