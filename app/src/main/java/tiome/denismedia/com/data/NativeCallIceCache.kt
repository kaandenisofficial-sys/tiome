package tiome.denismedia.com.data

internal data class NativeCallIceCache(
    val ownerUid: String,
    val servers: List<NativeIceServer>,
    val validUntilEpochMs: Long,
)

internal fun NativeCallIceCache?.usableFor(uid: String, nowEpochMs: Long): Boolean =
    this != null && uid.isNotBlank() && ownerUid == uid && nowEpochMs < validUntilEpochMs

/** Never reuse TURN credentials near their server-side expiration. */
internal fun nativeCallIceCacheDeadline(nowEpochMs: Long, serverExpiresAtEpochMs: Long, hasRelay: Boolean): Long =
    if (!hasRelay) nowEpochMs + 30_000L
    else minOf(nowEpochMs + 300_000L, serverExpiresAtEpochMs - 60_000L).coerceAtLeast(nowEpochMs)
