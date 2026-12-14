package tiome.denismedia.com.data

import com.google.gson.Gson
import com.google.firebase.firestore.Query

/** Match the original authorized story sources; private store parents cannot be read as a collection. */
private class FirebaseNativeStoryRecords : NativeRealtimeRecords {
    private val realtime = FirebaseNativeRealtimeRecords()
    override fun subscribe(path: String, order: String, limit: Int, onRecords: (List<Map<String, Any?>>) -> Unit, onError: (String) -> Unit): () -> Unit {
        if (path != "firestore/stories") return realtime.subscribe(path, order, limit, onRecords, onError)
        var closed = false
        val registration = NativeFirestore.instance().collection("stories").orderBy(order, Query.Direction.DESCENDING)
            .limit(limit.toLong()).addSnapshotListener { snapshot, error ->
                if (!closed) {
                    if (error != null) onError(error.message.orEmpty())
                    else if (snapshot != null && !(snapshot.isEmpty && snapshot.metadata.isFromCache))
                        onRecords(snapshot.documents.map { it.data.orEmpty() + ("id" to it.id) })
                }
            }
        return { closed = true; registration.remove() }
    }
}

/** Recent stories and mutation signals only. A removed story never returns from a late HTTP response. */
class NativeRealtimeStories(private val source: NativeRealtimeRecords = FirebaseNativeStoryRecords()) {
    private val subscriptions = mutableListOf<() -> Unit>()
    private val gson = Gson()
    private var generation = 0

    fun listen(onStories: (List<NativeStory>) -> Unit, onDeleted: (Set<String>) -> Unit, onError: (String) -> Unit) {
        close()
        val revision = generation
        for ((path, order, limit) in listOf(Triple("firestore/stories", "createdAt", 50), Triple("liveStorySignals", "liveSignalAt", 120))) {
            subscriptions += source.subscribe(path, order, limit, { records ->
                if (generation == revision) {
                    val deleted = records.filter { it["deleted"] == true }
                        .mapNotNull { (it["storyId"] ?: it["id"])?.toString()?.takeIf(String::isNotBlank) }.toSet()
                    if (deleted.isNotEmpty()) onDeleted(deleted)
                    val stories = records.filterNot { it["deleted"] == true }.mapNotNull { record ->
                        runCatching { NativeStory.fromJson(gson.toJsonTree(record).asJsonObject) }.getOrNull()
                            ?.takeIf { it.id.isNotBlank() && it.userId.isNotBlank() && it.mediaUrl.isNotBlank() }
                    }
                    if (stories.isNotEmpty()) onStories(stories)
                }
            }, { if (generation == revision) onError(it) })
        }
    }

    fun close() { generation++; subscriptions.forEach { it() }; subscriptions.clear() }
}

internal fun mergeNativeStories(current: List<NativeStory>, incoming: List<NativeStory>, deleted: Set<String>, now: Long): List<NativeStory> {
    val rows = linkedMapOf<String, NativeStory>()
    (current + incoming).forEach { story ->
        val previous = rows[story.id]
        if (story.id.isNotBlank() && story.id !in deleted && (story.expiresAt <= 0L || story.expiresAt > now)) {
            val selected = if (previous != null && maxOf(previous.serverUpdatedAt, previous.createdAt) > maxOf(story.serverUpdatedAt, story.createdAt)) previous else story
            rows[story.id] = selected.copy(viewCount = maxOf(previous?.viewCount ?: 0, story.viewCount))
        }
    }
    return rows.values.sortedWith(compareByDescending<NativeStory> { it.createdAt }.thenBy { it.id }).take(300)
}

internal fun mergeNativeStoryViewers(current: NativeStoryViewers?, incoming: NativeStoryViewers): NativeStoryViewers {
    val previous = current?.takeIf { it.storyId == incoming.storyId }
    val viewers = (previous?.viewers.orEmpty() + incoming.viewers).groupBy { it.id }
        .mapNotNull { (_, rows) -> rows.maxByOrNull { it.viewedAt } }.sortedByDescending { it.viewedAt }.take(80)
    return incoming.copy(viewCount = maxOf(previous?.viewCount ?: 0, incoming.viewCount, viewers.size), viewers = viewers)
}
