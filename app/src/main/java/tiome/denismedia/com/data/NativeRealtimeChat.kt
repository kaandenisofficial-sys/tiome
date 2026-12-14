package tiome.denismedia.com.data

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.Query
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import com.google.gson.Gson
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.resume

/** Small, chat-scoped RTDB listener. It never subscribes to the whole message store. */
class NativeRealtimeChat(private val records: NativeRealtimeRecords = FirebaseNativeRealtimeRecords(),
                         private val database: FirebaseDatabase? = null) {
    private fun db() = database ?: FirebaseDatabase.getInstance()
    private val chatSubscriptions = mutableListOf<() -> Unit>()
    private var chatGeneration = 0
    private var inboxGeneration = 0
    private var typingQuery: Query? = null
    private var typingListener: ValueEventListener? = null
    private val gson = Gson()
    private val inboxSubscriptions = mutableListOf<() -> Unit>()

    /** Account-scoped recent inbox plus update signals; never the whole message store. */
    fun listenInbox(uid: String, onMessages: (List<NativeChatMessage>) -> Unit, onError: (String) -> Unit) {
        closeInbox()
        if (uid.isBlank()) return
        val generation = inboxGeneration
        for ((path, order, limit) in listOf(Triple("liveUserMessages", "timestamp", 120), Triple("liveUserMessageSignals", "liveSignalAt", 36))) {
            inboxSubscriptions += records.subscribe("$path/${safeKey(uid)}", order, limit, { values ->
                if (generation == inboxGeneration) onMessages(values.mapNotNull(::parseRecord).filter { it.senderId == uid || it.receiverId == uid })
            }, { if (generation == inboxGeneration) onError(it) })
        }
    }

    fun closeInbox() {
        inboxGeneration += 1
        inboxSubscriptions.forEach { it() }
        inboxSubscriptions.clear()
    }

    private fun parseRecord(record: Map<String, Any?>): NativeChatMessage? = runCatching {
        val raw = gson.toJsonTree(record).asJsonObject
        NativeChatMessage.fromJson(raw).takeIf { it.id.isNotBlank() && it.senderId.isNotBlank() && it.receiverId.isNotBlank() }
    }.getOrNull()

    fun listen(chatId: String, onMessages: (List<NativeChatMessage>) -> Unit, onError: (String) -> Unit) {
        close()
        if (chatId.isBlank()) return
        val generation = chatGeneration
        for ((path, order) in listOf("liveChatMessages" to "timestamp", "liveChatMessageSignals" to "liveSignalAt")) {
            chatSubscriptions += records.subscribe("$path/${safeKey(chatId)}", order, NATIVE_CHAT_LIVE_LIMIT, { values ->
                if (generation == chatGeneration) onMessages(values.mapNotNull(::parseRecord).filter { it.chatId == chatId }.sortedWith(nativeChatOrder))
            }, { if (generation == chatGeneration) onError(it) })
        }
    }

    fun close() {
        chatGeneration += 1
        chatSubscriptions.forEach { it() }
        chatSubscriptions.clear()
        closeTyping()
    }

    fun listenTyping(
        chatId: String,
        otherUserId: String,
        onTyping: (Boolean, Long) -> Unit,
        onError: (String) -> Unit,
    ) {
        closeTyping()
        if (chatId.isBlank() || otherUserId.isBlank()) return
        val activeQuery = db()
            .getReference("liveTyping/${safeKey(chatId)}/${safeKey(otherUserId)}")
        val activeListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val isTyping = snapshot.child("isTyping").getValue(Boolean::class.java) == true
                val expiresAt = snapshot.child("expiresAt").getValue(Long::class.java) ?: 0L
                onTyping(isTyping && expiresAt > System.currentTimeMillis(), expiresAt)
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        }
        typingQuery = activeQuery
        typingListener = activeListener
        activeQuery.addValueEventListener(activeListener)
    }

    fun closeTyping() {
        val activeQuery = typingQuery
        val activeListener = typingListener
        if (activeQuery != null && activeListener != null) activeQuery.removeEventListener(activeListener)
        typingQuery = null
        typingListener = null
    }

    suspend fun setTyping(chatId: String, userId: String, recipientId: String, typing: Boolean) {
        if (chatId.isBlank() || userId.isBlank()) return
        val now = System.currentTimeMillis()
        db()
            .getReference("liveTyping/${safeKey(chatId)}/${safeKey(userId)}")
            .setValue(
                mapOf(
                    "id" to "${safeKey(chatId)}_${safeKey(userId)}",
                    "chatId" to chatId,
                    "userId" to userId,
                    "to" to recipientId,
                    "isTyping" to typing,
                    "updatedAt" to now,
                    "expiresAt" to if (typing) now + 2_500L else now,
                    "serverUpdatedAt" to now,
                ),
            ).await()
    }

    suspend fun publishActiveChat(userId: String, chatId: String, partnerId: String, active: Boolean) {
        if (userId.isBlank()) return
        val now = System.currentTimeMillis()
        db()
            .getReference("liveChatState/${safeKey(userId)}")
            .setValue(
                mapOf(
                    "uid" to userId,
                    "chatId" to chatId,
                    "partnerId" to partnerId,
                    "active" to active,
                    "updatedAt" to now,
                    "expiresAt" to if (active) now + 30_000L else now,
                ),
            ).await()
    }

    suspend fun markRead(messages: List<NativeChatMessage>, viewerUid: String, readAt: Long) {
        if (messages.isEmpty() || viewerUid.isBlank()) return
        val updates = mutableMapOf<String, Any?>()
        messages.filter { it.receiverId == viewerUid && !it.read }.forEach { message ->
            val messageId = safeKey(message.id)
            val chatId = safeKey(message.chatId)
            val senderId = safeKey(message.senderId)
            val receiverId = safeKey(message.receiverId)
            val paths = listOf(
                "store/messages/$messageId",
                "liveChatMessages/$chatId/$messageId",
                "liveUserMessages/$senderId/$messageId",
                "liveUserMessages/$receiverId/$messageId",
            )
            paths.forEach { base ->
                updates["$base/read"] = true
                updates["$base/readAt"] = readAt
                updates["$base/serverUpdatedAt"] = readAt
            }
            val nonce = "${message.id}_${readAt}_${(100000..999999).random()}"
            // Signals must be complete records even if the signal node does not exist yet.
            val signal = gson.fromJson<Map<String, Any?>>(gson.toJson(message.copy(read = true, readAt = readAt, serverUpdatedAt = readAt)), Map::class.java).toMutableMap()
            signal["from"] = message.senderId
            signal["to"] = message.receiverId
            signal["liveSignalAt"] = readAt
            signal["liveSignalNonce"] = nonce
            if (message.replyToText.isNotBlank()) signal["replyTo"] = mapOf("text" to message.replyToText, "senderName" to message.replyToSender)
            updates["liveChatMessageSignals/$chatId/$messageId"] = signal
            updates["liveUserMessageSignals/$senderId/$messageId"] = signal
            updates["liveUserMessageSignals/$receiverId/$messageId"] = signal
        }
        if (updates.isNotEmpty()) db().reference.updateChildren(updates).await()
    }

    /** Canonical, cross-device view consumption for one/two-view media. */
    suspend fun consumeTimedMediaView(
        message: NativeChatMessage,
        viewerUid: String,
    ): NativeChatMessage? {
        val messageId = safeKey(message.id)
        val viewerKey = safeKey(viewerUid)
        if (messageId.isBlank() || viewerKey.isBlank() || message.mediaViewLimit !in 1..2) return null
        val database = db()
        val canonicalRef = database.getReference("store/messages/$messageId")
        val committedSnapshot = suspendCancellableCoroutine<DataSnapshot?> { continuation ->
            canonicalRef.runTransaction(object : Transaction.Handler {
                override fun doTransaction(currentData: MutableData): Transaction.Result {
                    val current = (currentData.value as? Map<*, *>)
                        ?.entries
                        ?.associate { it.key.toString() to it.value }
                        ?.toMutableMap()
                        ?: return Transaction.abort()
                    val senderId = current["senderId"]?.toString().orEmpty()
                    if (senderId == viewerUid) return Transaction.abort()
                    val limit = ((current["mediaViewLimit"] as? Number)?.toInt() ?: message.mediaViewLimit).coerceIn(0, 2)
                    val counts = (current["mediaViewCounts"] as? Map<*, *>)
                        ?.entries
                        ?.associate { it.key.toString() to ((it.value as? Number)?.toInt() ?: 0) }
                        ?.toMutableMap()
                        ?: mutableMapOf()
                    val used = counts[viewerKey]?.coerceAtLeast(0) ?: 0
                    val expired = current["mediaExpired"] as? Boolean ?: false
                    val mediaUrl = current["mediaUrl"]?.toString().orEmpty()
                    if (limit !in 1..2 || expired || mediaUrl.isBlank() || used >= limit) return Transaction.abort()

                    val now = System.currentTimeMillis()
                    val nextUsed = used + 1
                    counts[viewerKey] = nextUsed
                    current["mediaViewCounts"] = counts
                    current["serverUpdatedAt"] = now
                    if (nextUsed >= limit) {
                        current["mediaExpired"] = true
                        current["mediaExpiredAt"] = now
                        current["mediaUrl"] = ""
                        current["mediaPath"] = ""
                    }
                    currentData.value = current
                    return Transaction.success(currentData)
                }

                override fun onComplete(error: DatabaseError?, committed: Boolean, currentData: DataSnapshot?) {
                    if (!continuation.isActive) return
                    continuation.resume(if (error == null && committed) currentData else null)
                }
            }, false)
        } ?: return null

        val rawRecord = (committedSnapshot.value as? Map<*, *>)
            ?.entries
            ?.associate { it.key.toString() to it.value }
            ?.toMutableMap()
            ?: return null
        rawRecord["id"] = rawRecord["id"]?.toString().orEmpty().ifBlank { message.id }
        rawRecord["chatId"] = rawRecord["chatId"]?.toString().orEmpty().ifBlank { message.chatId }
        rawRecord["senderId"] = rawRecord["senderId"]?.toString().orEmpty().ifBlank { message.senderId }
        rawRecord["receiverId"] = rawRecord["receiverId"]?.toString().orEmpty().ifBlank { message.receiverId }
        rawRecord["from"] = rawRecord["from"]?.toString().orEmpty().ifBlank { message.senderId }
        rawRecord["to"] = rawRecord["to"]?.toString().orEmpty().ifBlank { message.receiverId }
        rawRecord["fallbackStore"] = rawRecord["fallbackStore"]?.toString().orEmpty().ifBlank { "firebase-rtdb-live" }

        val updated = NativeChatMessage.fromJson(gson.toJsonTree(rawRecord).asJsonObject)
        val now = System.currentTimeMillis()
        val signal = rawRecord.toMutableMap().apply {
            put("liveSignalAt", now)
            put("liveSignalNonce", "${message.id}_${now}_${(100000..999999).random()}")
        }
        val updates = mutableMapOf<String, Any?>(
            "store/messages/${safeKey(updated.id)}" to rawRecord,
            "liveChatMessages/${safeKey(updated.chatId)}/${safeKey(updated.id)}" to rawRecord,
            "liveChatMessageSignals/${safeKey(updated.chatId)}/${safeKey(updated.id)}" to signal,
            "liveUserMessages/${safeKey(updated.senderId)}/${safeKey(updated.id)}" to rawRecord,
            "liveUserMessageSignals/${safeKey(updated.senderId)}/${safeKey(updated.id)}" to signal,
            "liveUserMessages/${safeKey(updated.receiverId)}/${safeKey(updated.id)}" to rawRecord,
            "liveUserMessageSignals/${safeKey(updated.receiverId)}/${safeKey(updated.id)}" to signal,
        )
        database.reference.updateChildren(updates).await()
        return updated
    }

    private fun safeKey(value: String): String = value
        .trim()
        .replace(Regex("[.#$\\[\\]/]"), "_")
        .replace(Regex("\\s+"), "_")
        .take(180)
}
