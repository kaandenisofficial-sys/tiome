package tiome.denismedia.com.data

internal fun nativeCanArchiveMessage(message: NativeChatMessage, viewerUid: String): Boolean =
    viewerUid.isNotBlank() && (message.senderId == viewerUid || message.receiverId == viewerUid) &&
        message.isMedia && message.mediaUrl.isNotBlank() && message.mediaViewLimit == 0 &&
        !message.deleted && !message.recalled && !message.mediaExpired && viewerUid !in message.deletedFor

internal fun nativeShouldSaveMessageToGallery(message: NativeChatMessage, viewerUid: String): Boolean =
    nativeCanArchiveMessage(message, viewerUid) && message.senderId != viewerUid && message.type in setOf("image", "video")
