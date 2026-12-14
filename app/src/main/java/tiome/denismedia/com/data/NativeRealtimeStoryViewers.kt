package tiome.denismedia.com.data

import com.google.firebase.database.*
import java.util.concurrent.atomic.AtomicBoolean

fun interface NativeRealtimeValue {
    fun subscribe(path: String, onValue: (Map<String, Any?>) -> Unit, onError: (String) -> Unit): () -> Unit
}

class FirebaseNativeRealtimeValue : NativeRealtimeValue {
    override fun subscribe(path: String, onValue: (Map<String, Any?>) -> Unit, onError: (String) -> Unit): () -> Unit {
        val closed = AtomicBoolean(false)
        val reference = FirebaseDatabase.getInstance().getReference(path)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!closed.get()) onValue((snapshot.value as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value }.orEmpty())
            }
            override fun onCancelled(error: DatabaseError) { if (!closed.get()) onError(error.message) }
        }
        reference.addValueEventListener(listener)
        return { closed.set(true); reference.removeEventListener(listener) }
    }
}

/** Count while the owner's story is open; 80 recent viewers only while the owner's sheet is open. */
class NativeRealtimeStoryViewers(
    private val records: NativeRealtimeRecords = FirebaseNativeRealtimeRecords(),
    private val values: NativeRealtimeValue = FirebaseNativeRealtimeValue(),
) {
    private var countSubscription: (() -> Unit)? = null
    private var viewerSubscription: (() -> Unit)? = null
    private var countGeneration = 0
    private var viewerGeneration = 0

    fun listenCount(storyId: String, onCount: (Int) -> Unit) {
        closeCount()
        val revision = countGeneration
        countSubscription = values.subscribe("storyViewMeta/${safeKey(storyId)}", { record ->
            if (revision == countGeneration) onCount((record["viewCount"] as? Number)?.toLong()?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt() ?: 0)
        }, {})
    }

    fun listenViewers(storyId: String, onViewers: (NativeStoryViewers) -> Unit, onError: (String) -> Unit) {
        closeViewers()
        val revision = viewerGeneration
        viewerSubscription = records.subscribe("storyViews/${safeKey(storyId)}", "viewedAt", 80, { rows ->
            if (revision == viewerGeneration) {
                val viewers = rows.mapNotNull { record ->
                    val id = (record["viewerId"] ?: record["id"])?.toString().orEmpty()
                    if (id.isBlank()) null else NativeStoryViewer(id, record["viewerName"]?.toString().orEmpty().ifBlank { "Tiome" },
                        record["viewerPhoto"]?.toString().orEmpty(), (record["viewedAt"] as? Number)?.toLong() ?: 0L)
                }.sortedByDescending { it.viewedAt }
                onViewers(NativeStoryViewers(storyId, viewers.size, viewers))
            }
        }, { if (revision == viewerGeneration) onError(it) })
    }

    private fun safeKey(id: String) = id.replace(Regex("[.#$\\[\\]/]"), "_").replace(Regex("\\s+"), "_").take(180)
    fun closeViewers() { viewerGeneration++; viewerSubscription?.invoke(); viewerSubscription = null }
    private fun closeCount() { countGeneration++; countSubscription?.invoke(); countSubscription = null }
    fun close() { closeViewers(); closeCount() }
}
