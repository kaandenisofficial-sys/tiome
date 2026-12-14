package tiome.denismedia.com.data

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class NativeSharedMessageTest {
    @Test fun legacyMessagesHaveSafeEmptySharingFields() {
        val message = NativeChatMessage.fromJson(JsonParser.parseString("""{"id":"old","text":"Hello"}""").asJsonObject)
        assertEquals("", message.sharedContentId); assertEquals("", message.sharedContentKind); assertEquals("Hello", message.displayText)
    }
    @Test fun sharedCardsDecodeAsReferencesWithoutCopyingOrDownloadingStoryMedia() {
        val message = NativeChatMessage.fromJson(JsonParser.parseString("""{"id":"share","type":"shared_story","sharedContentId":"story1","sharedContentKind":"story","sharedAuthorName":"Name","sharedExpiresAt":9999999}""").asJsonObject)
        assertEquals("story1", message.sharedContentId); assertEquals(9999999L, message.sharedExpiresAt); assertEquals("Paylaşılan hikaye", message.displayText)
        assertFalse(message.isMedia); assertTrue(message.mediaUrl.isEmpty())
    }
}
