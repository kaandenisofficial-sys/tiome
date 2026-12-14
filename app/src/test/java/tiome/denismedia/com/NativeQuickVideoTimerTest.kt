package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test
import tiome.denismedia.com.data.nativeQuickVideoSeconds
import tiome.denismedia.com.data.nativeQuickVideoDuration

class NativeQuickVideoTimerTest {
    @Test fun startsAtTwoMinutesAndExpiresExactlyOnceAtZero() {
        assertEquals(120, nativeQuickVideoSeconds(120_000L, 0L))
        assertEquals(119, nativeQuickVideoSeconds(120_000L, 1_000L))
        assertEquals(1, nativeQuickVideoSeconds(120_000L, 119_999L))
        assertEquals(0, nativeQuickVideoSeconds(120_000L, 120_000L))
        assertEquals(0, nativeQuickVideoSeconds(120_000L, 999_999L))
    }
    @Test fun serverExpiryAndClockCorrectionCannotExtendTheSession() {
        assertEquals(120_000L, nativeQuickVideoDuration(0L, 9_000L))
        assertEquals(120_000L, nativeQuickVideoDuration(500_000L, 0L))
        assertEquals(60_000L, nativeQuickVideoDuration(150_000L, 90_000L))
        assertEquals(0L, nativeQuickVideoDuration(10L, 90_000L))
    }
}
