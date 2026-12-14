package tiome.denismedia.com

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeChromePolicyTest {
    @Test fun `video never shows the bottom bar`() {
        NativeOverlay.entries.forEach { assertFalse(nativeBottomBarVisible(NativeTab.Video, it)) }
    }
    @Test fun `settings root and subpages never show the bottom bar`() {
        NativeOverlay.entries.forEach { assertFalse(nativeBottomBarVisible(NativeTab.Settings, it)) }
    }
    @Test fun `main bottom destinations retain navigation`() {
        listOf(NativeTab.Discover, NativeTab.Feed, NativeTab.Chats).forEach {
            assertTrue(nativeBottomBarVisible(it, NativeOverlay.None))
        }
    }
    @Test fun `discovery filters still hide navigation`() {
        NativeTab.entries.forEach { assertFalse(nativeBottomBarVisible(it, NativeOverlay.DiscoveryFilters)) }
    }
    @Test fun `video returns to the page that opened it`() {
        nativeBottomDestinations.forEach { org.junit.Assert.assertEquals(it, nativeVideoReturnTab(it, NativeTab.Chats)) }
    }
    @Test fun `settings does not replace the video return destination`() {
        org.junit.Assert.assertEquals(NativeTab.Chats, nativeVideoReturnTab(NativeTab.Settings, NativeTab.Chats))
    }
    @Test fun `reopening the video page preserves its return destination`() {
        org.junit.Assert.assertEquals(NativeTab.Feed, nativeVideoReturnTab(NativeTab.Video, NativeTab.Feed))
    }
}
