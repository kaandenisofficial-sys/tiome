package tiome.denismedia.com.data

import org.junit.Assert.*
import org.junit.Test

class NativeCallIceCacheTest {
    @Test fun cacheIsScopedToAccountAndExpiry() {
        val cache = NativeCallIceCache("alice", listOf(NativeIceServer(listOf("stun:example.org"))), 2_000L)
        assertTrue(cache.usableFor("alice", 1_999L))
        assertFalse(cache.usableFor("bob", 1_000L))
        assertFalse(cache.usableFor("alice", 2_000L))
        assertFalse(cache.usableFor("", 1_000L))
    }

    @Test fun shortLivedTurnCredentialIsNeverCachedPastSafetyMargin() {
        assertEquals(1_300_000L, nativeCallIceCacheDeadline(1_000_000L, 1_600_000L, true))
        assertEquals(1_140_000L, nativeCallIceCacheDeadline(1_000_000L, 1_200_000L, true))
        assertEquals(1_000_000L, nativeCallIceCacheDeadline(1_000_000L, 1_030_000L, true))
        assertEquals(1_030_000L, nativeCallIceCacheDeadline(1_000_000L, 0L, false))
    }
}
