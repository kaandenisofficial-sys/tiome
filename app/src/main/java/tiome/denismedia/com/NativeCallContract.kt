package tiome.denismedia.com

internal fun nativeNotificationId(value: String): Int = (value.hashCode() and Int.MAX_VALUE).coerceAtLeast(1)
internal fun nativeCallShouldRing(quickMatchSessionId: String): Boolean = quickMatchSessionId.isBlank()
internal fun nativeCallIsFresh(timestamp: Long, now: Long = System.currentTimeMillis()): Boolean =
    timestamp > 0L && now - timestamp in -10_000L..60_000L

internal fun nativeCallSnapshotStatus(current: String, incoming: String): String = when {
    incoming.isBlank() -> current
    current in setOf("ended", "rejected", "no_answer") -> current
    current == "connected" && incoming !in setOf("ended", "rejected", "no_answer") -> "connected"
    current == "accepted" && incoming in setOf("preparing", "connecting", "ringing") -> "accepted"
    else -> incoming
}
