package tiome.denismedia.com.data

import org.junit.Assert.*
import org.junit.Test
import tiome.denismedia.com.NativeTab

class NativeFeedTest {
    private fun post(id: String, time: Long, version: Int = 1) = NativeFeedPost(id, "me", "Name", "name", "", "Text", createdAt = time, version = version)
    @Test fun feedIsBetweenDiscoveryAndChats() { assertEquals(listOf(NativeTab.Discover, NativeTab.Feed, NativeTab.Chats, NativeTab.Video, NativeTab.Settings), NativeTab.entries) }
    @Test fun mergedPagesAreNewestFirstStableAndUpdatedWithoutDuplicates() {
        val rows = mergeNativeFeedPosts(listOf(post("a", 100), post("b", 100)), listOf(post("c", 200), post("a", 100, 2)))
        assertEquals(listOf("c", "b", "a"), rows.map { it.id }); assertEquals(2, rows.last().version)
    }
    @Test fun durationIsBoundedIndependentlyForVoiceAndVideo() {
        assertTrue(nativeFeedDurationAllowed("voice", 30_000)); assertFalse(nativeFeedDurationAllowed("voice", 31_000))
        assertTrue(nativeFeedDurationAllowed("video", 15_000)); assertFalse(nativeFeedDurationAllowed("video", 16_000)); assertFalse(nativeFeedDurationAllowed("video", 0))
    }
    @Test fun uploadsStayBelowTheCloudFunctionHttpRequestLimit() {
        assertEquals(8L * 1024 * 1024, NATIVE_FEED_UPLOAD_MAX_BYTES)
        assertTrue(NATIVE_FEED_UPLOAD_MAX_BYTES < 10_000_000L)
    }
}
