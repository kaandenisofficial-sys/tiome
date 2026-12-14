package tiome.denismedia.com.data

internal const val NATIVE_CHAT_PAGE_SIZE = 24
internal const val NATIVE_CHAT_LIVE_LIMIT = 36

internal val nativeChatOrder = compareBy<NativeChatMessage> { it.timestamp }.thenBy { it.id }

private fun NativeChatMessage.revision(): Long = maxOf(timestamp, updatedAt, serverUpdatedAt, readAt, mediaExpiredAt)

/** An old HTTP snapshot must not undo a newer live receipt, recall, or edit. */
internal fun mergeNativeMessages(first: List<NativeChatMessage>, second: List<NativeChatMessage>): List<NativeChatMessage> {
    val records = linkedMapOf<String, NativeChatMessage>()
    (first + second).filter { it.id.isNotBlank() }.forEach { incoming ->
        val previous = records[incoming.id]
        val selected = if (previous != null && previous.revision() > incoming.revision()) previous else incoming
        records[incoming.id] = if (previous == null) selected else selected.copy(
            read = previous.read || incoming.read,
            delivered = previous.delivered || incoming.delivered,
            readAt = maxOf(previous.readAt, incoming.readAt),
            recalled = previous.recalled || incoming.recalled,
            mediaExpired = previous.mediaExpired || incoming.mediaExpired,
            mediaExpiredAt = maxOf(previous.mediaExpiredAt, incoming.mediaExpiredAt),
            deletedFor = (previous.deletedFor + incoming.deletedFor).distinct(),
        )
    }
    val boundaries = records.values.filter { it.systemEvent == "chat_cleared" }.groupBy { it.chatId }.mapValues { (_, values) -> values.maxOf { maxOf(it.clearBefore, it.timestamp) } }
    return records.values.filter { it.systemEvent == "chat_cleared" || it.timestamp >= (boundaries[it.chatId] ?: 0L) }.sortedWith(nativeChatOrder)
}

/** Bounded inbox deltas preserve older conversations and the partner's identity. */
internal fun nativeChatSummaries(
    viewerId: String,
    previous: List<NativeChatSummary>,
    messages: List<NativeChatMessage>,
    profiles: List<NativeProfile>,
): List<NativeChatSummary> {
    val old = previous.associateBy { it.chatId }
    val identities = profiles.associateBy { it.id }
    return mergeNativeMessages(previous.map { it.lastMessage }, messages)
        .filter { (it.senderId == viewerId || it.receiverId == viewerId) && viewerId !in it.deletedFor }
        .groupBy { it.chatId.ifBlank { listOf(it.senderId, it.receiverId).sorted().joinToString("_") } }
        .mapNotNull { (chatId, values) ->
            val last = values.maxWithOrNull(nativeChatOrder) ?: return@mapNotNull null
            val otherId = if (last.senderId == viewerId) last.receiverId else last.senderId
            if (otherId.isBlank() || otherId == viewerId) return@mapNotNull null
            val peer = identities[otherId]
            val senderIdentity = values.filter { it.senderId == otherId }.maxWithOrNull(nativeChatOrder)
            val cached = old[chatId]
            NativeChatSummary(
                chatId, otherId,
                peer?.displayName ?: senderIdentity?.senderName?.takeIf { it.isNotBlank() } ?: cached?.otherName ?: "Tiome",
                peer?.primaryImage?.takeIf { it.isNotBlank() } ?: senderIdentity?.senderPhoto?.takeIf { it.isNotBlank() } ?: cached?.otherPhoto.orEmpty(),
                last,
                values.count { it.receiverId == viewerId && !it.read && !it.recalled && !it.deleted },
            )
        }.sortedWith(compareByDescending<NativeChatSummary> { it.lastMessage.timestamp }.thenBy { it.chatId })
}

/** Older-page insertion and read receipts do not yank the viewport to the bottom. */
internal fun shouldAutoScrollNativeChat(previousTimestamp: Long?, newestTimestamp: Long): Boolean =
    newestTimestamp > 0L && (previousTimestamp == null || newestTimestamp > previousTimestamp)
