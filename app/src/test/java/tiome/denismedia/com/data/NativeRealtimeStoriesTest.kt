package tiome.denismedia.com.data

import org.junit.Assert.*
import org.junit.Test

class NativeRealtimeStoriesTest {
    private class Source : NativeRealtimeRecords {
        data class Record(val path: String, val order: String, val limit: Int, val emit: (List<Map<String, Any?>>) -> Unit, var closed: Boolean = false)
        val subscriptions = mutableListOf<Record>()
        override fun subscribe(path: String, order: String, limit: Int, onRecords: (List<Map<String, Any?>>) -> Unit, onError: (String) -> Unit): () -> Unit {
            val record = Record(path, order, limit, onRecords); subscriptions += record; return { record.closed = true }
        }
    }
    private fun story(id: String = "one", version: Long = 10, count: Int = 0) = NativeStory(id, "peer", "Peer", "photo", "media", "", "image/jpeg", "image", "", 10, 1000, count, version)
    private fun record(id: String = "one") = mapOf<String, Any?>("id" to id, "userId" to "peer", "mediaUrl" to "media", "createdAt" to 10L, "expiresAt" to 1000L, "serverUpdatedAt" to 20L)
    @Test fun `authorized recent story and signal paths are bounded`() {
        val source = Source(); NativeRealtimeStories(source).listen({}, {}, {})
        assertEquals(listOf("firestore/stories", "liveStorySignals"), source.subscriptions.map { it.path })
        assertEquals(listOf(50, 120), source.subscriptions.map { it.limit })
        assertEquals(listOf("createdAt", "liveSignalAt"), source.subscriptions.map { it.order })
    }
    @Test fun `signal-only upload is parsed immediately`() {
        val source = Source(); var incoming = emptyList<NativeStory>()
        NativeRealtimeStories(source).listen({ incoming = it }, {}, {})
        source.subscriptions[1].emit(listOf(record()))
        assertEquals("one", incoming.single().id); assertEquals(20L, incoming.single().serverUpdatedAt)
    }
    @Test fun `deletion signals do not create blank stories`() {
        val source = Source(); var deleted = emptySet<String>(); var count = 0
        NativeRealtimeStories(source).listen({ count++ }, { deleted = it }, {})
        source.subscriptions[1].emit(listOf(mapOf("id" to "one", "deleted" to true)))
        assertEquals(setOf("one"), deleted); assertEquals(0, count)
    }
    @Test fun `switch account and close fence old callbacks`() {
        val source = Source(); val live = NativeRealtimeStories(source); var count = 0
        live.listen({ count++ }, {}, {}); val old = source.subscriptions.toList()
        live.listen({ count++ }, {}, {}); old.forEach { it.emit(listOf(record())) }
        assertEquals(0, count); assertTrue(old.all { it.closed }); live.close()
        assertTrue(source.subscriptions.all { it.closed })
    }
    @Test fun `older HTTP cannot undo count and caption changes`() {
        val updated = story(version = 20, count = 9).copy(text = "new")
        assertEquals(updated, mergeNativeStories(listOf(updated), listOf(story()), emptySet(), 30).single())
    }
    @Test fun `late HTTP cannot resurrect deleted story`() {
        assertTrue(mergeNativeStories(emptyList(), listOf(story()), setOf("one"), 30).isEmpty())
    }
    @Test fun `expired story removed without network download`() {
        assertTrue(mergeNativeStories(listOf(story()), emptyList(), emptySet(), 1000).isEmpty())
    }
    @Test fun `bounded story deltas retain older active stories`() {
        assertEquals(setOf("one", "two"), mergeNativeStories(listOf(story()), listOf(story("two")), emptySet(), 30).map { it.id }.toSet())
    }
    @Test fun `live viewers survive late HTTP and preserve recent order`() {
        val live = NativeStoryViewers("one", 9, listOf(NativeStoryViewer("new", "New", "", 200)))
        val old = NativeStoryViewers("one", 1, listOf(NativeStoryViewer("old", "Old", "", 100)))
        val merged = mergeNativeStoryViewers(live, old)
        assertEquals(9, merged.viewCount); assertEquals(listOf("new", "old"), merged.viewers.map { it.id })
    }
    @Test fun `other story viewers never leak into current sheet`() {
        val wrong = NativeStoryViewers("wrong", 8, listOf(NativeStoryViewer("wrong", "Wrong", "", 200)))
        val right = NativeStoryViewers("right", 0, emptyList())
        assertEquals(right, mergeNativeStoryViewers(wrong, right))
    }
    @Test fun `count and viewers subscriptions are scoped and close independently`() {
        val source = Source(); var countClosed = false; var count = 0; var viewers: NativeStoryViewers? = null
        var emitCount: ((Map<String, Any?>) -> Unit)? = null
        val values = NativeRealtimeValue { path, callback, _ -> assertEquals("storyViewMeta/one", path); emitCount = callback; { countClosed = true } }
        val live = NativeRealtimeStoryViewers(source, values)
        live.listenCount("one") { count = it }; live.listenViewers("one", { viewers = it }, {})
        assertEquals(80, source.subscriptions.single().limit); assertEquals("storyViews/one", source.subscriptions.single().path)
        emitCount!!(mapOf("viewCount" to 125L)); assertEquals(125, count)
        source.subscriptions.single().emit(listOf(mapOf("viewerId" to "new", "viewedAt" to 500L)))
        assertEquals("new", viewers!!.viewers.single().id)
        live.closeViewers(); assertFalse(countClosed); live.close(); assertTrue(countClosed)
    }
    @Test fun `closed viewer callback never changes another sheet`() {
        val source = Source(); var callbacks = 0
        val live = NativeRealtimeStoryViewers(source, NativeRealtimeValue { _, _, _ -> {} })
        live.listenViewers("one", { callbacks++ }, {}); val old = source.subscriptions.single(); live.closeViewers()
        old.emit(listOf(mapOf("viewerId" to "late"))); assertEquals(0, callbacks)
    }
}
