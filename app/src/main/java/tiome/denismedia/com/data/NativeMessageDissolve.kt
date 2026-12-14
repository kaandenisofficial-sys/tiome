package tiome.denismedia.com.data

/** Only a confirmed change to an already displayed bubble starts a departure animation. */
internal fun nativeMessagesBeginningDissolve(
    previous: List<NativeChatMessage>,
    updated: List<NativeChatMessage>,
    viewerUid: String,
): Map<String, NativeChatMessage> {
    if (viewerUid.isBlank()) return emptyMap()
    val next = updated.associateBy { it.id }
    return previous.filter { old ->
        val changed = next[old.id]
        old.id.isNotBlank() && viewerUid !in old.deletedFor && nativeMessageNotice(old) == null &&
            changed != null && changed.chatId == old.chatId &&
            (changed.recalled || changed.deleted || viewerUid in changed.deletedFor)
    }.associateBy { it.id }
}
