package tiome.denismedia.com.data

import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull

internal class NativeIncompleteProfileException : IllegalStateException("Profile data is incomplete.")

/** Push/presence-only records are NOT registered profiles, even if a flag is missing. */
internal fun NativeProfile.isUsableAccount(): Boolean = id.isNotBlank() && onboardingCompleted &&
    name.isNotBlank() && username.isNotBlank() && age in 18..120 && primaryImage.isNotBlank()

internal fun nativeStartupProfile(raw: JsonObject): NativeProfile? {
    val profile = NativeProfile.fromJson(raw)
    if (profile.isUsableAccount()) return profile
    if (raw.has("onboardingCompleted") && !raw.boolean("onboardingCompleted")) return null
    // A partially read established account must recover, not overwrite itself with onboarding.
    if (profile.username.isNotBlank() || profile.images.isNotEmpty() || profile.age > 0 ||
        raw.boolean("onboardingCompleted") || raw.boolean("isFaceVerified")) {
        throw NativeIncompleteProfileException()
    }
    return null
}

/** Race bounded sources; a failed read is never evidence that an account does not exist. */
internal suspend fun <T : Any> firstReliableNativeLookup(
    timeoutMs: Long = 12_000L,
    sources: List<suspend () -> T?>,
): T? = supervisorScope {
    require(sources.isNotEmpty())
    val results = Channel<Result<T?>>(sources.size)
    val jobs = sources.map { source ->
        launch {
            val result = try {
                withTimeoutOrNull(timeoutMs) { Result.success(source()) }
                    ?: Result.failure(NativeApiException(503, "Profile source timed out."))
            } catch (cancelled: CancellationException) {
                currentCoroutineContext().ensureActive()
                Result.failure(cancelled)
            } catch (failure: Exception) {
                Result.failure(failure)
            }
            results.send(result)
        }
    }
    var absent = false
    var failure: Throwable? = null
    var incomplete = false
    try {
        repeat(sources.size) {
            val result = results.receive()
            result.getOrNull()?.let { return@supervisorScope it }
            if (result.isSuccess) absent = true else {
                failure = result.exceptionOrNull() ?: failure
                incomplete = incomplete || result.exceptionOrNull() is NativeIncompleteProfileException
            }
        }
        if (incomplete) throw NativeIncompleteProfileException()
        if (absent) null else throw (failure ?: NativeApiException(503, "Profile lookup failed."))
    } finally {
        jobs.forEach { it.cancel() }
        results.close()
    }
}
