package tiome.denismedia.com.data

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

internal const val NATIVE_CALL_RELAY_WAIT_MS = 120_000L
internal const val NATIVE_CALL_RELAY_RENEW_MS = 60_000L

/** Protocol 2: credentials do not prove that an on-demand relay is running. */
internal data class NativeCallRelayConfiguration(
    val servers: List<NativeIceServer> = emptyList(),
    val expiresAtEpochMs: Long = 0L,
    val onDemand: Boolean = false,
    val state: String = "ready",
    val retryAfterMs: Long = 1_500L,
) {
    val hasRelay: Boolean get() = servers.any { server ->
        server.urls.any { it.startsWith("turn:") || it.startsWith("turns:") } &&
            server.username.isNotBlank() && server.credential.isNotBlank()
    }
}

internal class NativeCallRelayPreparationException : IllegalStateException("Call connection failed.")

internal fun nativeCallRelayConfiguration(root: JsonObject): NativeCallRelayConfiguration {
    val rawLifecycle = root.get("relayLifecycle")
    val lifecycle = rawLifecycle?.asObjectOrNull()
    if (rawLifecycle != null && (lifecycle == null ||
        lifecycle.get("enabled")?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive?.isBoolean != true))
        throw NativeCallRelayPreparationException()
    val servers = (root.get("iceServers")?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray()).mapNotNull { item ->
        val raw = item.asObjectOrNull() ?: return@mapNotNull null
        val urlsElement = raw.get("urls")
        val urls = when {
            urlsElement == null || urlsElement.isJsonNull -> emptyList()
            urlsElement.isJsonArray -> urlsElement.asJsonArray.mapNotNull { runCatching { it.asString.trim() }.getOrNull() }.filter { it.isNotBlank() }
            else -> listOf(runCatching { urlsElement.asString.trim() }.getOrDefault("")).filter { it.isNotBlank() }
        }
        if (urls.isEmpty()) null else NativeIceServer(urls, raw.string("username"), raw.string("credential"))
    }
    return NativeCallRelayConfiguration(
        servers = servers,
        expiresAtEpochMs = root.long("expiresAt"),
        onDemand = lifecycle?.boolean("enabled") == true,
        state = lifecycle?.string("state")?.ifBlank { "unavailable" } ?: "ready",
        retryAfterMs = runCatching { lifecycle?.get("retryAfterMs")?.asLong ?: 1_500L }.getOrDefault(1_500L),
    )
}

/** Return immediately when ready; only a server-confirmed start/stop is polled. */
internal suspend fun awaitNativeCallRelay(
    read: suspend () -> NativeCallRelayConfiguration,
    onSnapshot: (NativeCallRelayConfiguration) -> Unit = {},
    retryable: (Throwable) -> Boolean = { false },
    nowMs: () -> Long = { System.nanoTime() / 1_000_000L },
    pause: suspend (Long) -> Unit = { delay(it) },
): NativeCallRelayConfiguration {
    val started = nowMs()
    var waiting: NativeCallRelayConfiguration? = null
    while (nowMs() - started < NATIVE_CALL_RELAY_WAIT_MS) {
        val snapshot = try {
            read()
        } catch (failure: Throwable) {
            if (failure is CancellationException &&
                (failure !is TimeoutCancellationException || !currentCoroutineContext().isActive)) throw failure
            if (waiting == null || !retryable(failure)) throw failure
            null
        }
        if (snapshot != null) {
            onSnapshot(snapshot)
            if (!snapshot.onDemand) return snapshot // Backwards compatible with the current server.
            when (snapshot.state) {
                "ready" -> {
                    if (!snapshot.hasRelay) throw NativeCallRelayPreparationException()
                    return snapshot
                }
                "starting", "stopping" -> waiting = snapshot
                else -> throw NativeCallRelayPreparationException()
            }
        }
        val remaining = NATIVE_CALL_RELAY_WAIT_MS - (nowMs() - started)
        if (remaining <= 0L) break
        pause(minOf((waiting?.retryAfterMs ?: 1_500L).coerceIn(500L, 3_000L), remaining))
    }
    throw NativeCallRelayPreparationException()
}
