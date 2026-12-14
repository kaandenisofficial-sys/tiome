package tiome.denismedia.com.data

import org.junit.Assert.*
import org.junit.Test

class NativeChatPreviewTest {
    private val message = NativeChatMessage("m", "me_peer", "peer", "me", "Peer", "", "Hello", "text", "", "", "", 100,
        read = true, deleted = false, recalled = false, replyToText = "", replyToSender = "", reactions = emptyMap())
    @Test fun viewedIncomingUsesReadTreatment() { assertTrue(nativeChatViewedByMe(message, "me")) }
    @Test fun unreadOutgoingAndSystemAreNotViewedByMe() {
        assertFalse(nativeChatViewedByMe(message.copy(read = false), "me"))
        assertFalse(nativeChatViewedByMe(message.copy(senderId = "me", receiverId = "peer"), "me"))
        assertFalse(nativeChatViewedByMe(message.copy(type = "system"), "me"))
        assertFalse(nativeChatViewedByMe(message.copy(recalled = true), "me"))
        assertFalse(nativeChatViewedByMe(null, "me"))
    }
}
