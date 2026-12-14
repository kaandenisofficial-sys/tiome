package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test
import tiome.denismedia.com.data.NativeQuickVideoSessionHistory

class NativeQuickVideoHistoryTest {
    @Test fun nextSearchRetainsAllEncounteredPeersWithoutDuplicates() {
        val history = NativeQuickVideoSessionHistory()
        history.remember("peer-one"); history.remember("peer-two"); history.remember("peer-one")
        assertEquals(setOf("peer-one", "peer-two"), history.snapshot())
    }
    @Test fun stopClearsHistoryAndTheNextSessionCanRematch() {
        val history = NativeQuickVideoSessionHistory()
        history.remember("peer"); history.clear()
        assertTrue(history.snapshot().isEmpty())
        history.remember("peer"); assertEquals(setOf("peer"), history.snapshot())
    }
    @Test fun requestSnapshotCannotChangeDuringALateNetworkReply() {
        val history = NativeQuickVideoSessionHistory()
        history.remember("one"); val request = history.snapshot()
        history.remember("two"); history.clear()
        assertEquals(setOf("one"), request)
        assertTrue(NativeQuickVideoSessionHistory().snapshot().isEmpty())
    }
}
