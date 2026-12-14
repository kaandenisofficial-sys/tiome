package tiome.denismedia.com

internal const val NATIVE_PRESENCE_HEARTBEAT_MS = 25_000L
internal const val NATIVE_PRESENCE_TTL_MS = 50_000L
internal fun nativePresenceKey(value: String): String = value.trim().replace(Regex("[.#$\\[\\]/]"), "_").replace(Regex("\\s+"), "_").take(180)

/** Legacy 1.8.93 sessions use 120 s. Never trust a cached permanent online/profile flag. */
internal fun nativePresenceDeadline(session: Map<*, *>, serverNow: Long): Long {
    if (session["online"] != true) return 0L
    val updated = (session["updatedAt"] as? Number)?.toLong() ?: return 0L
    if (updated <= 0L || updated > serverNow + 10_000L) return 0L
    val declared = (session["expiresAt"] as? Number)?.toLong() ?: 0L
    val deadline = if (declared > 0L) minOf(declared, updated + 120_000L) else updated + NATIVE_PRESENCE_TTL_MS
    return deadline.takeIf { it > serverNow } ?: 0L
}
