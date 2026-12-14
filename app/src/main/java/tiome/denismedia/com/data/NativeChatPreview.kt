package tiome.denismedia.com.data

/** Read incoming content has the same receipt treatment as a sent message. */
internal fun nativeChatViewedByMe(message: NativeChatMessage?, viewerId: String): Boolean =
    viewerId.isNotBlank() && message != null && message.receiverId == viewerId &&
        message.timestamp > 0 && message.read && !message.deleted && !message.recalled &&
        nativeMessageNotice(message) == null
