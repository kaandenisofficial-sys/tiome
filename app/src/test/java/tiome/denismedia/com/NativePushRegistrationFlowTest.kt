package tiome.denismedia.com

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class NativePushRegistrationFlowTest {
    private class Fixture {
        var uid: String? = "owner"
        var token = "token-one"
        var stamp = NativePushRegistrationStamp("", "", 0)
        var time = 10_000L
        var posted = 0; var mirrored = 0; var saved = 0
        var failLoad = false; var failPost = false; var failMirror = false
        var switchAfterPost = false; var switchAfterMirror = false
        val flow = NativePushRegistrationFlow({ uid }, {
            if (failLoad) throw IOException("offline")
            token
        }, { _, _ -> posted++; if (switchAfterPost) uid = "different-owner"; !failPost }, { _, _ ->
            mirrored++
            if (failMirror) throw IOException("mirror unavailable")
            if (switchAfterMirror) uid = "different-owner"
        }, { stamp }, { stamp = it; saved++ }, { time })
    }

    @Test fun failedTokenFetchRetriesWithoutStampingSuccess() = runBlocking {
        val f = Fixture(); f.failLoad = true
        assertEquals(NativePushRegistrationResult.Retry, f.flow.run()); assertEquals(0, f.posted); assertEquals(0, f.saved)
        f.failLoad = false
        assertEquals(NativePushRegistrationResult.Complete, f.flow.run()); assertEquals(1, f.saved)
    }
    @Test fun failedServerRegistrationRetriesAndNeverMirrorsUnregisteredToken() = runBlocking {
        val f = Fixture(); f.failPost = true
        assertEquals(NativePushRegistrationResult.Retry, f.flow.run()); assertEquals(0, f.mirrored); assertEquals(0, f.saved)
        f.failPost = false
        assertEquals(NativePushRegistrationResult.Complete, f.flow.run()); assertEquals(2, f.posted)
    }
    @Test fun failedRealtimeMirrorDoesNotPoisonTheSuccessfulCache() = runBlocking {
        val f = Fixture(); f.failMirror = true
        assertEquals(NativePushRegistrationResult.Retry, f.flow.run()); assertEquals(0, f.saved)
        f.failMirror = false
        assertEquals(NativePushRegistrationResult.Complete, f.flow.run()); assertEquals(2, f.mirrored)
    }
    @Test fun unchangedRegistrationIsNotUploadedOnEveryPageOrResume() = runBlocking {
        val f = Fixture(); f.flow.run(); f.time++
        assertEquals(NativePushRegistrationResult.Complete, f.flow.run()); assertEquals(1, f.posted); assertEquals(1, f.mirrored)
    }
    @Test fun changedTokenBypassesAnOtherwiseFreshCache() = runBlocking {
        val f = Fixture(); f.flow.run()
        assertEquals(NativePushRegistrationResult.Complete, f.flow.run("token-new")); assertEquals(2, f.posted)
        assertEquals(nativePushTokenHash("token-new"), f.stamp.tokenHash)
    }
    @Test fun accountSwitchCannotMirrorOrCacheAnotherAccountsRegistration() = runBlocking {
        val f = Fixture(); f.switchAfterPost = true
        assertEquals(NativePushRegistrationResult.Retry, f.flow.run()); assertEquals(0, f.mirrored); assertEquals(0, f.saved)
        val g = Fixture(); g.switchAfterMirror = true
        assertEquals(NativePushRegistrationResult.Retry, g.flow.run()); assertEquals(0, g.saved)
    }
    @Test fun loggedOutAccountsMakeNoRequestsAndDoNotRetryForever() = runBlocking {
        val f = Fixture(); f.uid = null
        assertEquals(NativePushRegistrationResult.Complete, f.flow.run()); assertEquals(0, f.posted)
    }
    @Test fun backwardsClockOrExpiredStampDoesNotPreventRepair() = runBlocking {
        val f = Fixture(); f.flow.run(); f.time--
        f.flow.run(); assertEquals(2, f.posted)
        f.time += 3_600_000L; f.flow.run(); assertEquals(3, f.posted)
    }
    @Test fun htmlFalseWrongUserAndFailureStatusAreNeverAcknowledged() {
        assertFalse(nativePushRegistrationAccepted(200, "<!DOCTYPE html><html>Login</html>", "owner"))
        assertFalse(nativePushRegistrationAccepted(200, "{\"ok\":false,\"uid\":\"owner\"}", "owner"))
        assertFalse(nativePushRegistrationAccepted(200, "{\"ok\":true,\"uid\":\"another\"}", "owner"))
        assertFalse(nativePushRegistrationAccepted(503, "{\"ok\":true,\"uid\":\"owner\"}", "owner"))
        assertTrue(nativePushRegistrationAccepted(200, "{\"ok\":true,\"uid\":\"owner\"}", "owner"))
    }
}
