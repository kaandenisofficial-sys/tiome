package tiome.denismedia.com.data

import org.junit.Assert.*
import org.junit.Test

class NativeChatContractTest {
    private fun message(id: String, time: Long, from: String = "peer", to: String = "me") = NativeChatMessage(
        id, "me_peer", from, to, if (from == "me") "Me" else "Deniz", "photo-$from", "hello", "text", "", "", "", time,
        read = false, deleted = false, recalled = false, replyToText = "", replyToSender = "", reactions = emptyMap(),
    )

    @Test fun `outgoing message keeps partner identity and is not an incoming unread`() {
        val received = message("one", 100).copy(read = true)
        val old = nativeChatSummaries("me", emptyList(), listOf(received), emptyList())
        val outgoing = message("two", 200, "me", "peer")
        val chat = nativeChatSummaries("me", old, listOf(outgoing), emptyList()).single()
        assertEquals("Deniz", chat.otherName)
        assertEquals("photo-peer", chat.otherPhoto)
        assertEquals("me", chat.lastMessage.senderId)
        assertEquals(0, chat.unreadCount)
    }
    @Test fun `empty live window does not drop an older conversation`() {
        val old = nativeChatSummaries("me", emptyList(), listOf(message("one", 100)), emptyList())
        assertEquals(old, nativeChatSummaries("me", old, emptyList(), emptyList()))
    }
    @Test fun `read receipt updates outgoing summary immediately`() {
        val sent = message("one", 100, "me", "peer")
        val old = nativeChatSummaries("me", emptyList(), listOf(sent), emptyList())
        val read = sent.copy(read = true, readAt = 200, serverUpdatedAt = 200)
        assertTrue(nativeChatSummaries("me", old, listOf(read), emptyList()).single().lastMessage.read)
    }
    @Test fun `late HTTP snapshot cannot overwrite newer read receipt`() {
        val old = message("one", 100)
        val read = old.copy(read = true, readAt = 200)
        assertTrue(mergeNativeMessages(listOf(read), listOf(old)).single().read)
    }
    @Test fun `equal revision cannot undo read or delivered receipt`() {
        val sent = message("one", 100).copy(serverUpdatedAt = 200)
        val read = sent.copy(read = true, delivered = true, readAt = 200)
        val merged = mergeNativeMessages(listOf(read), listOf(sent)).single()
        assertTrue(merged.read); assertTrue(merged.delivered); assertEquals(200L, merged.readAt)
    }
    @Test fun `newer edit keeps permanent read and expiry flags but permits unliking`() {
        val previous = message("one", 100).copy(read = true, mediaExpired = true, mediaExpiredAt = 200, reactions = mapOf("me" to "❤️"))
        val changed = previous.copy(text = "new", read = false, mediaExpired = false, serverUpdatedAt = 300, reactions = emptyMap())
        val merged = mergeNativeMessages(listOf(previous), listOf(changed)).single()
        assertEquals("new", merged.text); assertTrue(merged.read); assertTrue(merged.mediaExpired); assertTrue(merged.reactions.isEmpty())
    }
    @Test fun `recall keeps the conversation and hides only for the requested viewer`() {
        val recalled = message("one", 100).copy(deleted = true, recalled = true, updatedAt = 200)
        assertEquals(1, nativeChatSummaries("me", emptyList(), listOf(recalled), emptyList()).size)
        assertEquals(0, nativeChatSummaries("me", emptyList(), listOf(recalled.copy(deletedFor = listOf("me"))), emptyList()).size)
    }
    @Test fun `history and receipts never cause automatic bottom jump`() {
        assertTrue(shouldAutoScrollNativeChat(null, 100))
        assertFalse(shouldAutoScrollNativeChat(100, 100))
        assertFalse(shouldAutoScrollNativeChat(100, 90))
        assertTrue(shouldAutoScrollNativeChat(100, 101))
    }
    @Test fun `same timestamp messages have stable cursor order`() {
        assertEquals(listOf("a", "b"), mergeNativeMessages(emptyList(), listOf(message("b", 100), message("a", 100))).map { it.id })
    }
    @Test fun `clear marker removes older messages but not new messages`() {
        val marker = message("clear", 200).copy(type = "system", systemEvent = "chat_cleared", clearBefore = 200)
        assertEquals(listOf("clear", "new"), mergeNativeMessages(listOf(message("old", 100)), listOf(marker, message("new", 300))).map { it.id })
    }
    @Test fun `cached reply survives model serialization`() {
        val reply = message("reply", 100).copy(replyToText = "Merhaba", replyToSender = "Deniz")
        val raw = com.google.gson.Gson().toJsonTree(reply).asJsonObject
        assertEquals(reply, NativeChatMessage.fromJson(raw))
    }
    @Test fun `media file paths match single-depth production rules`() {
        for ((folder, kind, ext) in listOf(Triple("messages", "voice", "m4a"), Triple("messages", "video", "mp4"), Triple("stories", "image", "jpg"))) {
            val path = nativeMediaStoragePath("me", folder, kind, ext)
            assertEquals(4, path.split('/').size)
            assertTrue(path.startsWith("users/me/$folder/$kind"))
            assertTrue(path.endsWith(".$ext"))
        }
    }
    @Test(expected = IllegalArgumentException::class) fun `media path rejects an owner with nested folders`() {
        nativeMediaStoragePath("me/other", "messages", "voice", "m4a")
    }
}
