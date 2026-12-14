package tiome.denismedia.com.data

import java.io.IOException
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class NativeCallRelayPreparationTest {
    private val ready = NativeCallRelayConfiguration(
        listOf(NativeIceServer(listOf("turn:relay.example:3478"), "test-user", "test-credential")),
        onDemand = true,
    )

    @Test fun legacyJsonSupportsStringAndArrayUrls() {
        val result = nativeCallRelayConfiguration(JsonParser.parseString("""{
            "relayConfigured":true,"expiresAt":1600000,"iceServers":[
                {"urls":"turn:example.org:3478","username":"u","credential":"c"},
                {"urls":["turns:example.org:443"],"username":"u","credential":"c"}]
        }""").asJsonObject)
        assertFalse(result.onDemand)
        assertEquals("ready", result.state)
        assertEquals(2, result.servers.size)
        assertTrue(result.hasRelay)
        assertEquals(1_600_000L, result.expiresAtEpochMs)
    }

    @Test fun startingJsonIsNotMistakenForEmptyLegacyStunResponse() {
        val result = nativeCallRelayConfiguration(JsonParser.parseString("""{
            "iceServers":[],"relayLifecycle":{"enabled":true,"state":"starting","retryAfterMs":2000}
        }""").asJsonObject)
        assertTrue(result.onDemand)
        assertEquals("starting", result.state)
        assertEquals(2_000L, result.retryAfterMs)
        assertFalse(result.hasRelay)
    }

    @Test fun malformedLifecycleDoesNotSilentlyDisableReadinessChecks() {
        for (value in listOf("null", "true", "{}", "{\"enabled\":\"true\"}")) {
            try {
                nativeCallRelayConfiguration(JsonParser.parseString("{\"relayLifecycle\":$value}").asJsonObject)
                fail("Malformed relay lifecycle was accepted")
            } catch (_: NativeCallRelayPreparationException) { }
        }
    }

    @Test fun currentAlwaysOnServerReturnsImmediately() = runBlocking {
        var requests = 0
        val configuration = NativeCallRelayConfiguration()
        assertSame(configuration, awaitNativeCallRelay(
            read = { requests++; configuration },
            pause = { fail("Ready calls must not incur artificial waiting") },
        ))
        assertEquals(1, requests)
    }

    @Test fun runningOnDemandRelayReturnsImmediately() = runBlocking {
        assertSame(ready, awaitNativeCallRelay(read = { ready }, pause = { fail("Unexpected delay") }))
    }

    @Test fun startsThenWaitsUntilTurnIsActuallyReady() = runBlocking {
        var clock = 0L
        var requests = 0
        val states = mutableListOf<String>()
        val pauses = mutableListOf<Long>()
        val result = awaitNativeCallRelay(
            read = { requests++; if (clock < 6_500L) ready.copy(state = "starting", servers = emptyList()) else ready },
            nowMs = { clock }, onSnapshot = { states += it.state },
            pause = { pauses += it; clock += it },
        )
        assertSame(ready, result)
        assertTrue(clock > 5_000L)
        assertEquals("ready", states.last())
        assertEquals(pauses.size + 1, requests)
        assertTrue(pauses.all { it in 500L..3_000L })
    }

    @Test fun credentialsAreNotReadinessProofDuringStartup() = runBlocking {
        var clock = 0L
        var requests = 0
        awaitNativeCallRelay(read = { if (++requests == 1) ready.copy(state = "starting") else ready },
            nowMs = { clock }, pause = { clock += it })
        assertEquals(2, requests)
        assertEquals(1_500L, clock)
    }

    @Test fun stoppedToStartingRaceIsWaitedOut() = runBlocking {
        var clock = 0L
        val snapshots = ArrayDeque(listOf(ready.copy(state = "stopping"), ready.copy(state = "starting"), ready))
        assertSame(ready, awaitNativeCallRelay(read = { snapshots.removeFirst() },
            nowMs = { clock }, pause = { clock += it }))
        assertEquals(3_000L, clock)
    }

    @Test fun pollingIsBoundedAndRetryDelayIsClamped() = runBlocking {
        for (retry in listOf(-1L, Long.MAX_VALUE)) {
            var clock = 0L
            var requests = 0
            val pauses = mutableListOf<Long>()
            try {
                awaitNativeCallRelay(read = { requests++; ready.copy(state = "starting", retryAfterMs = retry) },
                    nowMs = { clock }, pause = { pauses += it; clock += it })
                fail("Endless startup must time out")
            } catch (_: NativeCallRelayPreparationException) { }
            assertEquals(NATIVE_CALL_RELAY_WAIT_MS, clock)
            assertTrue(requests <= 240)
            assertTrue(pauses.all { it in 500L..3_000L })
        }
    }

    @Test fun emptyOrUnauthenticatedRelayCannotBeReportedReady() = runBlocking {
        for (servers in listOf(emptyList(), listOf(NativeIceServer(listOf("stun:example.org"))),
            listOf(NativeIceServer(listOf("turn:example.org"))))) {
            try {
                awaitNativeCallRelay(read = { ready.copy(servers = servers) }, pause = { fail("Should fail immediately") })
                fail("On-demand must not silently fall back to STUN")
            } catch (_: NativeCallRelayPreparationException) { }
        }
    }

    @Test fun terminalAndUnknownStatesDoNotPollForever() = runBlocking {
        for (state in listOf("unavailable", "failed", "", "unknown")) {
            try {
                awaitNativeCallRelay(read = { ready.copy(state = state) }, pause = { fail("Terminal state retried") })
                fail("Unavailable relay accepted")
            } catch (_: NativeCallRelayPreparationException) { }
        }
    }

    @Test fun temporaryNetworkFailureAfterKnownStartupIsRetried() = runBlocking {
        var clock = 0L
        var requests = 0
        assertSame(ready, awaitNativeCallRelay(read = {
            when (++requests) { 1 -> ready.copy(state = "starting"); 2 -> throw IOException("temporary"); else -> ready }
        }, retryable = { it is IOException }, nowMs = { clock }, pause = { clock += it }))
        assertEquals(3, requests)
    }

    @Test fun firstRequestFailureDoesNotUseCachedCredentialsOrLoop() = runBlocking {
        var requests = 0
        try {
            awaitNativeCallRelay(read = { requests++; throw IOException("offline") }, retryable = { true },
                pause = { fail("Unknown relay readiness must not be guessed") })
            fail("Network failure was hidden")
        } catch (_: IOException) { }
        assertEquals(1, requests)
    }

    @Test fun cancellationStopsPollingInsteadOfFallingBackToStun() = runBlocking {
        var requests = 0
        val cancellation = CancellationException("hung up")
        try {
            awaitNativeCallRelay(read = { if (++requests == 1) ready.copy(state = "starting") else throw cancellation },
                retryable = { true }, pause = {})
            fail("Hangup cancellation was swallowed")
        } catch (failure: CancellationException) { assertSame(cancellation, failure) }
        assertEquals(2, requests)
    }

    @Test fun onlyPerRequestTimeoutCanBeRetriedDuringStartup() = runBlocking {
        var clock = 0L
        var requests = 0
        assertSame(ready, awaitNativeCallRelay(read = {
            when (++requests) {
                1 -> ready.copy(state = "starting")
                2 -> withTimeout(1L) { delay(100L); ready }
                else -> ready
            }
        }, retryable = { true }, nowMs = { clock }, pause = { clock += it }))
        assertEquals(3, requests)
    }
}
