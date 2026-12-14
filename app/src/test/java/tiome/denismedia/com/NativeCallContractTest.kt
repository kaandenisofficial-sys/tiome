package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test

class NativeCallContractTest {
    @org.junit.Test fun embeddedQuickVideoDoesNotOpenAnIncomingCallActivity() {
        assertTrue(nativeCallShouldRing(""))
        assertFalse(nativeCallShouldRing("quick-session"))
    }
    @Test fun oldNegativeNotificationHashesDoNotCollapseToOne() {
        val values = (0..150).map { "call:parity-$it" }.filter { it.hashCode() < 0 }
        assertTrue(values.size > 2)
        assertEquals(values.size, values.map(::nativeNotificationId).distinct().size)
    }
    @Test fun messageAndCallHaveDifferentIdentities() {
        assertNotEquals(nativeNotificationId("call:abc"), nativeNotificationId("message:abc"))
        assertTrue(nativeNotificationId("call:abc") > 0)
    }
    @Test fun expiredAndInvalidSignalsDoNotRing() {
        assertFalse(nativeCallIsFresh(0L, 100_000L))
        assertFalse(nativeCallIsFresh(1L, 100_000L))
        assertFalse(nativeCallIsFresh(120_000L, 100_000L))
        assertTrue(nativeCallIsFresh(105_000L, 100_000L))
    }
    @Test fun lateAcceptedSnapshotDoesNotRevertConnectedState() {
        assertEquals("connected", nativeCallSnapshotStatus("connected", "accepted"))
        assertEquals("connected", nativeCallSnapshotStatus("connected", "ringing"))
        assertEquals("ended", nativeCallSnapshotStatus("connected", "ended"))
    }
    @Test fun delayedRingingSnapshotDoesNotRestartAnAnsweredCall() {
        assertEquals("accepted", nativeCallSnapshotStatus("accepted", "ringing"))
        assertEquals("accepted", nativeCallSnapshotStatus("accepted", "connecting"))
        assertEquals("connected", nativeCallSnapshotStatus("accepted", "connected"))
        assertEquals("ended", nativeCallSnapshotStatus("ended", "accepted"))
    }
}
