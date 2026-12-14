package tiome.denismedia.com.data

interface NativeQuickVideoBackend {
    fun serverNow(): Long = System.currentTimeMillis()
    fun beginQuickVideoSearch(excludedUserIds: Set<String> = emptySet()) = Unit
    suspend fun joinQuickVideo(profile: NativeProfile, heartbeat: Boolean = false): NativeQuickVideoAssignment?
    suspend fun leaveQuickVideo(sessionId: String = "")
    suspend fun likeQuickVideo(sessionId: String): NativeQuickVideoAssignment
    fun observeQuickVideo(uid: String, onAssignment: (NativeQuickVideoAssignment?) -> Unit, onError: (String) -> Unit): () -> Unit
}

/** Memory only: Skip retains peers; Stop/logout clears them. Never an account-wide ban. */
internal class NativeQuickVideoSessionHistory {
    private val peers = linkedSetOf<String>()
    fun remember(uid: String) { if (uid.isNotBlank()) peers += uid }
    fun snapshot(): Set<String> = peers.toSet()
    fun clear() = peers.clear()
}

internal fun nativeQuickVideoSeconds(deadline: Long, now: Long): Int =
    (((deadline - now).coerceAtLeast(0L) + 999L) / 1_000L).coerceAtMost(120L).toInt()

internal fun nativeQuickVideoDuration(expiresAt: Long, serverNow: Long): Long =
    if (expiresAt > 0L) (expiresAt - serverNow).coerceIn(0L, 120_000L) else 120_000L
