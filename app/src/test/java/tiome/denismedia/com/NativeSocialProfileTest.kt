package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test
import tiome.denismedia.com.data.*
import com.google.gson.JsonParser

class NativeSocialProfileTest {
    @Test fun `photos are the default category`() { assertEquals("image", nativeProfilePostType("")); assertEquals("image", nativeProfilePostType("unknown")) }
    @Test fun `all existing post types remain selectable`() { nativeProfilePostTypes.forEach { assertEquals(it, nativeProfilePostType(it)) } }
    @Test fun `likes increase once and an unlike reverses them`() { assertEquals(5L, nativePostLikeCount(4, false, true)); assertEquals(4L, nativePostLikeCount(5, true, false)) }
    @Test fun `repeated desired like state cannot duplicate counts`() { assertEquals(4L, nativePostLikeCount(4, true, true)); assertEquals(4L, nativePostLikeCount(4, false, false)) }
    @Test fun `like counts cannot become negative`() { assertEquals(0L, nativePostLikeCount(0, true, false)) }
    @Test fun `private profile responses contain no bio or photos`() {
        val info = NativeSocialProfile.fromJson(JsonParser.parseString("""{"profile":{"id":"peer","username":"peer","isDiscoveryHidden":true},"locked":true,"privateProfile":true}""").asJsonObject)
        assertTrue(info.locked); assertEquals("", info.profile.bio); assertTrue(info.profile.images.isEmpty())
    }
    @Test fun `locked profiles cannot expose highlights even in malformed server data`() {
        val info = NativeSocialProfile.fromJson(JsonParser.parseString("""{"profile":{"id":"peer"},"locked":true,"highlights":[{"id":"h","isHighlight":true,"expiresAt":0}]}""").asJsonObject)
        assertTrue(info.highlights.isEmpty())
    }
    @Test fun `highlight keeps its own title and remains available after the original day`() {
        val info = NativeSocialProfile.fromJson(JsonParser.parseString("""{"profile":{"id":"me"},"highlights":[{"id":"h","userId":"me","type":"video","createdAt":1,"expiresAt":0,"isHighlight":true,"highlightTitle":"Weekend","likeCount":3,"liked":true}]}""").asJsonObject)
        val story = info.highlights.single()
        assertEquals("Weekend", story.highlightTitle); assertTrue(story.isHighlight); assertTrue(story.isActive); assertTrue(story.isVideo)
        assertTrue(story.liked); assertEquals(3L, story.likeCount)
    }
}
