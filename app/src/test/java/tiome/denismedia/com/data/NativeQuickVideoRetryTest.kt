package tiome.denismedia.com.data

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class NativeQuickVideoRetryTest {
    @Test fun transientNetworkOrGatewayFailureDoesNotCancelSearching() {
        assertTrue(nativeQuickVideoRetryable(IOException("timeout")))
        assertTrue(nativeQuickVideoRetryable(NativeApiException(503, "busy")))
        assertTrue(nativeQuickVideoRetryable(NativeApiException(408, "timeout")))
        val elapsedTimeout = runCatching {
            kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeout(1L) { kotlinx.coroutines.delay(100L) } }
        }.exceptionOrNull()
        assertTrue(elapsedTimeout is kotlinx.coroutines.TimeoutCancellationException)
        assertTrue(nativeQuickVideoRetryable(elapsedTimeout!!))
    }
    @Test fun authenticationPreferencesAndDailyLimitErrorsStayTerminal() {
        for (code in listOf(400,401,403,404,429)) assertFalse(nativeQuickVideoRetryable(NativeApiException(code,"stop")))
        assertFalse(nativeQuickVideoRetryable(kotlinx.coroutines.CancellationException()))
    }
    @Test fun expiredCachedAssignmentCannotStartMediaOrEndANewSearch() {
        val profile=NativeProfile.fromJson(com.google.gson.JsonObject().apply { addProperty("id","peer") })
        val assignment=NativeQuickVideoAssignment("session","callee","peer",profile,1.0,"matched",false,false,false,100,0)
        assertFalse(nativeQuickVideoAssignmentUsable(assignment,100))
        assertTrue(nativeQuickVideoAssignmentUsable(assignment,99))
        assertFalse(nativeQuickVideoAssignmentUsable(assignment.copy(status="ended"),99))
        assertFalse(nativeQuickVideoAssignmentUsable(assignment.copy(role=""),99))
    }
}
