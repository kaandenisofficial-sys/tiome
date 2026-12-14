package tiome.denismedia.com.data

import org.junit.Assert.*
import org.junit.Test

class NativeRealtimeChatTest {
    private class Source : NativeRealtimeRecords {
        data class Subscription(val path: String, val order: String, val limit: Int, val emit: (List<Map<String, Any?>>) -> Unit, var closed: Boolean = false)
        val subscriptions = mutableListOf<Subscription>()
        override fun subscribe(path: String, order: String, limit: Int, onRecords: (List<Map<String, Any?>>) -> Unit, onError: (String) -> Unit): () -> Unit {
            val record = Subscription(path, order, limit, onRecords); subscriptions += record
            return { record.closed = true }
        }
    }
    private fun record(id: String, chat: String = "me_peer") = mapOf<String, Any?>("id" to id, "chatId" to chat,
        "senderId" to "peer", "receiverId" to "me", "timestamp" to 100L, "type" to "text", "text" to "Live")

    @Test fun `chat subscribes to both bounded production paths`() {
        val source = Source(); val chat = NativeRealtimeChat(source)
        chat.listen("me_peer", {}, {})
        assertEquals(listOf("liveChatMessages/me_peer", "liveChatMessageSignals/me_peer"), source.subscriptions.map { it.path })
        assertEquals(listOf("timestamp", "liveSignalAt"), source.subscriptions.map { it.order })
        assertTrue(source.subscriptions.all { it.limit == 36 })
    }
    @Test fun `signal-only new message reaches open chat without a refresh`() {
        val source = Source(); var messages = emptyList<NativeChatMessage>()
        NativeRealtimeChat(source).listen("me_peer", { messages = it }, {})
        source.subscriptions[1].emit(listOf(record("new")))
        assertEquals("new", messages.single().id)
    }
    @Test fun `older message read receipt comes through the signal channel`() {
        val source = Source(); var messages = emptyList<NativeChatMessage>()
        NativeRealtimeChat(source).listen("me_peer", { messages = it }, {})
        source.subscriptions[1].emit(listOf(record("old") + mapOf("read" to true, "readAt" to 1000L)))
        assertTrue(messages.single().read)
        assertEquals(1000L, messages.single().readAt)
    }
    @Test fun `switch and close unsubscribe both paths and fence late callbacks`() {
        val source = Source(); val chat = NativeRealtimeChat(source); var count = 0
        chat.listen("me_peer", { count++ }, {})
        val old = source.subscriptions.toList()
        chat.listen("me_next", { count++ }, {})
        assertTrue(old.all { it.closed })
        old.forEach { it.emit(listOf(record("late"))) }
        assertEquals(0, count)
        chat.close()
        assertTrue(source.subscriptions.all { it.closed })
    }
    @Test fun `unrelated chat records are not displayed`() {
        val source = Source(); var messages = emptyList<NativeChatMessage>()
        NativeRealtimeChat(source).listen("me_peer", { messages = it }, {})
        source.subscriptions[1].emit(listOf(record("wrong", "other_chat"), record("right")))
        assertEquals(listOf("right"), messages.map { it.id })
    }
    @Test fun `closing chat preserves account-scoped inbox subscriptions`() {
        val source = Source(); val chat = NativeRealtimeChat(source)
        chat.listenInbox("me", {}, {}); chat.listen("me_peer", {}, {})
        chat.close()
        assertTrue(source.subscriptions.take(2).none { it.closed })
        assertTrue(source.subscriptions.drop(2).all { it.closed })
        chat.closeInbox(); assertTrue(source.subscriptions.all { it.closed })
    }
}
