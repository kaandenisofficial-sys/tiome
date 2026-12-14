package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test

class NativeTabSwipeTest {
    @Test fun `left swipe follows the exact bottom bar order`() {
        assertEquals(NativeTab.Feed, nativeSwipedTab(NativeTab.Discover, -100f, 0f, 48f))
        assertEquals(NativeTab.Chats, nativeSwipedTab(NativeTab.Feed, -100f, 0f, 48f))
        assertNull(nativeSwipedTab(NativeTab.Chats, -100f, 0f, 48f))
        assertNull(nativeSwipedTab(NativeTab.Video, -100f, 0f, 48f))
    }
    @Test fun `right swipe follows the reverse order`() {
        assertNull(nativeSwipedTab(NativeTab.Settings, 100f, 0f, 48f))
        assertNull(nativeSwipedTab(NativeTab.Video, 100f, 0f, 48f))
        assertEquals(NativeTab.Feed, nativeSwipedTab(NativeTab.Chats, 100f, 0f, 48f))
    }
    @Test fun `end tabs do not wrap around`() {
        assertEquals(listOf(NativeTab.Discover, NativeTab.Feed, NativeTab.Chats), nativeBottomDestinations)
        assertNull(nativeSwipedTab(NativeTab.Video, -100f, 0f, 48f))
        assertNull(nativeSwipedTab(NativeTab.Settings, -100f, 0f, 48f))
        assertNull(nativeSwipedTab(NativeTab.Discover, 100f, 0f, 48f))
    }
    @Test fun `taps short drags and vertical scrolls are ignored`() {
        assertNull(nativeSwipedTab(NativeTab.Chats, 0f, 0f, 48f))
        assertNull(nativeSwipedTab(NativeTab.Chats, 47f, 0f, 48f))
        assertNull(nativeSwipedTab(NativeTab.Chats, 60f, 100f, 48f))
        assertNull(nativeSwipedTab(NativeTab.Chats, 90f, 70f, 48f))
    }
    @Test fun `non finite coordinates cannot trigger navigation`() {
        assertNull(nativeSwipedTab(NativeTab.Chats, Float.NaN, 0f, 48f))
        assertNull(nativeSwipedTab(NativeTab.Chats, Float.POSITIVE_INFINITY, 0f, 48f))
    }
    @Test fun `video matching remains available only through its shortcut`() {
        assertFalse(NativeTab.Video in nativeBottomDestinations)
        assertNull(nativeSwipedTab(NativeTab.Video, 100f, 0f, 48f))
        assertNull(nativeSwipedTab(NativeTab.Video, -100f, 0f, 48f))
    }
}
