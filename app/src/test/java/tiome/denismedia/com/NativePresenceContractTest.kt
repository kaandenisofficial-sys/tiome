package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test

class NativePresenceContractTest {
    private fun session(online: Boolean = true, updated: Long = 100_000L, expires: Long = 150_000L) = mapOf("online" to online, "updatedAt" to updated, "expiresAt" to expires)
    @Test fun freshHeartbeatHasADeadline() { assertEquals(150_000L, nativePresenceDeadline(session(), 110_000L)) }
    @Test fun expiredCacheCannotKeepGreenDot() { assertEquals(0L, nativePresenceDeadline(session(), 150_000L)) }
    @Test fun explicitOfflineAndMissingTimestampStayOffline() { assertEquals(0L, nativePresenceDeadline(session(false), 110_000L)); assertEquals(0L, nativePresenceDeadline(mapOf("online" to true), 110_000L)) }
    @Test fun futureClockAndPermanentFlagCannotStayOnline() { assertEquals(0L, nativePresenceDeadline(session(updated = 900_000), 110_000L)); assertEquals(220_000L, nativePresenceDeadline(session(expires = 999_999), 110_000L)) }
    @Test fun oldWebSessionRemainsCompatible() { assertEquals(220_000L, nativePresenceDeadline(session(expires = 220_000), 110_000L)) }
    @Test fun multipleSessionsUseOnlyFreshOnes() { val deadlines = listOf(session(expires = 105_000), session()).map { nativePresenceDeadline(it, 110_000) }; assertEquals(150_000L, deadlines.maxOrNull()) }
}
