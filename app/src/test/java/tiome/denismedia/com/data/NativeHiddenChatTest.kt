package tiome.denismedia.com.data

import org.junit.Assert.*
import org.junit.Test

class NativeHiddenChatTest {
    private fun message(id: String = "old", time: Long = 100) = NativeChatMessage(
        id, "me_peer", "peer", "me", "Peer", "", "hello", "text", "", "", "", time,
        read = false, deleted = false, recalled = false, replyToText = "", replyToSender = "", reactions = emptyMap())
    private val marker = NativeHiddenChat("peer", "old", 100)
    @Test fun `receipt edit and reaction do not restore a hidden row`() {
        assertFalse(marker.restoredBy(message().copy(read = true, readAt = 900, updatedAt = 900, serverUpdatedAt = 900, reactions = mapOf("me" to "❤️"))))
    }
    @Test fun `old snapshots cannot restore a hidden row`() {
        assertFalse(marker.restoredBy(message("older", 90)))
        assertFalse(marker.restoredBy(message()))
    }
    @Test fun `a new incoming or outgoing message restores row`() {
        assertTrue(marker.restoredBy(message("new", 101)))
        assertTrue(marker.restoredBy(message("new", 101).copy(senderId = "me", receiverId = "peer")))
    }
    @Test fun `clear marker and removed records cannot restore row`() {
        assertFalse(marker.restoredBy(message("clear", 200).copy(systemEvent = "chat_cleared")))
        assertFalse(marker.restoredBy(message("new", 200).copy(deleted = true)))
        assertFalse(marker.restoredBy(message("new", 200).copy(recalled = true)))
    }
    @Test fun `same millisecond follows the chat cursor order`() {
        assertTrue(marker.restoredBy(message("z-new", 100)))
        assertFalse(marker.restoredBy(message("a-old", 100)))
    }
}
