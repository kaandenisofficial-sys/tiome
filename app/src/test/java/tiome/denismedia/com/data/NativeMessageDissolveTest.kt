package tiome.denismedia.com.data

import org.junit.Assert.*
import org.junit.Test

class NativeMessageDissolveTest {
    private fun message(id: String = "m1") = NativeChatMessage(
        id, "me_peer", "peer", "me", "Deniz", "", "Hello", "text", "", "", "", 1_790_600_000_000L,
        read = true, deleted = false, recalled = false, replyToText = "", replyToSender = "", reactions = emptyMap(),
    )
    @Test fun confirmedRecallAndPrivateOrGlobalDeletionRetainOnlyTheOldVisual() {
        val old = message()
        for (next in listOf(old.copy(recalled = true, text = ""), old.copy(deleted = true), old.copy(deletedFor = listOf("me")))) {
            assertEquals(mapOf(old.id to old), nativeMessagesBeginningDissolve(listOf(old), listOf(next), "me"))
        }
    }
    @Test fun receiptsReactionsEditsAndFailedDeletionDoNotAnimate() {
        val old = message()
        for (next in listOf(old, old.copy(readAt = 100), old.copy(reactions = mapOf("me" to "❤️")), old.copy(text = "Edited", edited = true))) {
            assertTrue(nativeMessagesBeginningDissolve(listOf(old), listOf(next), "me").isEmpty())
        }
    }
    @Test fun cachedTombstonesAndNewlyLoadedRowsNeverAnimate() {
        val old = message().copy(recalled = true)
        assertTrue(nativeMessagesBeginningDissolve(listOf(old), listOf(old.copy(deletedFor = listOf("me"))), "me").isEmpty())
        assertTrue(nativeMessagesBeginningDissolve(emptyList(), listOf(message().copy(deleted = true)), "me").isEmpty())
    }
    @Test fun PaginationClearHistoryOtherChatAndOtherUsersPrivateDeletionDoNotAnimate() {
        val old = message()
        assertTrue(nativeMessagesBeginningDissolve(listOf(old), emptyList(), "me").isEmpty())
        assertTrue(nativeMessagesBeginningDissolve(listOf(old), listOf(old.copy(chatId = "different", recalled = true)), "me").isEmpty())
        assertTrue(nativeMessagesBeginningDissolve(listOf(old), listOf(old.copy(deletedFor = listOf("peer"))), "me").isEmpty())
        val notice = old.copy(type = "system", systemEvent = "chat_cleared")
        assertTrue(nativeMessagesBeginningDissolve(listOf(notice), listOf(notice.copy(deletedFor = listOf("me"))), "me").isEmpty())
    }
    @Test fun HiddenOldMessagesAndMissingOwnerDoNotAnimate() {
        val old = message().copy(deletedFor = listOf("me"))
        assertTrue(nativeMessagesBeginningDissolve(listOf(old), listOf(old.copy(recalled = true)), "me").isEmpty())
        assertTrue(nativeMessagesBeginningDissolve(listOf(message()), listOf(message().copy(recalled = true)), "").isEmpty())
    }
}
