package tiome.denismedia.com

import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException

internal enum class NativePushRegistrationResult { Complete, Retry }
internal data class NativePushRegistrationStamp(val owner: String, val tokenHash: String, val registeredAt: Long)

internal fun nativePushTokenHash(token: String): String = java.security.MessageDigest.getInstance("SHA-256")
    .digest(token.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

internal fun nativePushRegistrationAccepted(code: Int, body: String, uid: String): Boolean = code in 200..299 && runCatching {
    val json = JsonParser.parseString(body).asJsonObject
    json.get("ok")?.asBoolean == true && json.get("uid")?.asString == uid
}.getOrDefault(false)

/** Both server stores must acknowledge the same account/token before caching success. */
internal class NativePushRegistrationFlow(
    private val currentUid: () -> String?,
    private val loadToken: suspend () -> String,
    private val register: suspend (String, String) -> Boolean,
    private val synchronize: suspend (String, String) -> Unit,
    private val readStamp: () -> NativePushRegistrationStamp,
    private val saveStamp: (NativePushRegistrationStamp) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    suspend fun run(newToken: String? = null): NativePushRegistrationResult {
        val uid = currentUid()?.takeIf { it.isNotBlank() } ?: return NativePushRegistrationResult.Complete
        fun changedAccount() = if (currentUid().isNullOrBlank()) NativePushRegistrationResult.Complete else NativePushRegistrationResult.Retry
        return try {
            val token = newToken?.takeIf { it.isNotBlank() } ?: loadToken()
            if (currentUid() != uid) return changedAccount()
            if (token.isBlank()) return NativePushRegistrationResult.Retry
            val stamp = NativePushRegistrationStamp(uid, nativePushTokenHash(token), now())
            val old = readStamp()
            val age = stamp.registeredAt - old.registeredAt
            if (old.owner == uid && old.tokenHash == stamp.tokenHash && old.registeredAt > 0 && age in 0 until 3_600_000L)
                return NativePushRegistrationResult.Complete
            if (!register(uid, token)) return NativePushRegistrationResult.Retry
            if (currentUid() != uid) return changedAccount()
            synchronize(uid, token)
            if (currentUid() != uid) return changedAccount()
            saveStamp(stamp.copy(registeredAt = now()))
            NativePushRegistrationResult.Complete
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { NativePushRegistrationResult.Retry }
    }
}
