package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test

class NativeBackNavigationTest {
    @Test fun `all overlays return to their underlying tab instead of exiting`() {
        NativeOverlay.entries.filter { it != NativeOverlay.None }.forEach {
            assertEquals(NativeHomeBackAction.CloseOverlay, nativeHomeBackAction(NativeAppState(overlay = it)))
        }
    }
    @Test fun `secondary tabs return to discover`() {
        NativeTab.entries.filter { it != NativeTab.Discover }.forEach {
            assertEquals(NativeHomeBackAction.Discover, nativeHomeBackAction(NativeAppState(tab = it)))
        }
    }
    @Test fun `search back stops the search before leaving video tab`() {
        assertEquals(NativeHomeBackAction.StopVideoSearch, nativeHomeBackAction(NativeAppState(tab = NativeTab.Video, quickVideoSearching = true)))
    }
    @Test fun `only unlayered discover falls through to Android exit`() {
        assertEquals(NativeHomeBackAction.Exit, nativeHomeBackAction(NativeAppState()))
    }
    @Test fun `saving overlay still owns back so activity cannot finish`() {
        assertEquals(NativeHomeBackAction.CloseOverlay, nativeHomeBackAction(NativeAppState(overlay = NativeOverlay.Chat, isSending = true)))
    }
}
