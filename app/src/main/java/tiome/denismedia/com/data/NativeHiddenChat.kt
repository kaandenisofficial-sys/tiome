package tiome.denismedia.com.data

/** Hides an inbox row, not its match, history, receipts or chat progress. */
internal data class NativeHiddenChat(val otherUserId: String, val messageId: String, val timestamp: Long) {
    fun restoredBy(message: NativeChatMessage): Boolean =
        message.id.isNotBlank() && message.id != messageId && !message.deleted && !message.recalled &&
            message.systemEvent != "chat_cleared" &&
            (message.timestamp > timestamp || (message.timestamp == timestamp && message.id > messageId))
}
