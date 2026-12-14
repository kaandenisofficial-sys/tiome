package tiome.denismedia.com

internal enum class NativeHomeBackAction { CloseOverlay, StopVideoSearch, Discover, Exit }

/** Nested dialogs/media register later and receive Back before this home fallback. */
internal fun nativeHomeBackAction(state: NativeAppState): NativeHomeBackAction = when {
    state.overlay != NativeOverlay.None -> NativeHomeBackAction.CloseOverlay
    state.quickVideoSearching || state.quickVideoAssignment != null -> NativeHomeBackAction.StopVideoSearch
    state.tab != NativeTab.Discover -> NativeHomeBackAction.Discover
    else -> NativeHomeBackAction.Exit
}
