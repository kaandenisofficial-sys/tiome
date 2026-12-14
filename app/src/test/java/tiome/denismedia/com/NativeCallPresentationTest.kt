package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test

class NativeCallPresentationTest {
    private fun call(status: String = "connected", incoming: Boolean = false, quick: String = "") =
        NativeCallUiState("c1", "peer", "Peer", "", "video", status, incoming, quick)
    @Test fun onlyActiveOrdinaryCallsMinimize() {
        assertTrue(nativeCallCanMinimize(call()))
        assertTrue(nativeCallCanMinimize(call("ringing")))
        assertFalse(nativeCallCanMinimize(call("ringing", incoming = true)))
        assertTrue(nativeCallCanMinimize(call("connected", incoming = true)))
        assertFalse(nativeCallCanMinimize(call(quick = "quick")))
        assertFalse(nativeCallCanMinimize(call("ended")))
        assertFalse(nativeCallCanMinimize(null))
    }
    @Test fun fullCallAndPipNeverExposeUnderlyingPage() {
        assertTrue(nativeCallCoversPage(NativeAppState(activeCall = call())))
        assertFalse(nativeCallCoversPage(NativeAppState(activeCall = call(), callMinimized = true)))
        assertFalse(nativeCallCoversPage(NativeAppState(activeCall = call(quick = "quick"))))
        assertTrue(nativeCallCoversPage(NativeAppState(callInPictureInPicture = true)))
    }
    @Test fun elapsedTimeSurvivesRestoringCall() {
        assertEquals(61, nativeCallElapsedSeconds(1_000, 62_000))
        assertEquals(0, nativeCallElapsedSeconds(0, 62_000))
        assertEquals(0, nativeCallElapsedSeconds(62_000, 1_000))
    }
}
