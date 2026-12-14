package tiome.denismedia.com.ui

import org.junit.Assert.*
import org.junit.Test

class NativeRtcSurfaceSizeTest {
    @Test fun fullHdPhoneKeepsItsViewportButDrawsOnlyTheUsefulVideoPixels() {
        assertEquals(576 to 1280, nativeRtcSurfaceSize(1080, 2400))
        assertEquals(1280 to 576, nativeRtcSurfaceSize(2400, 1080))
    }
    @Test fun thumbnailAndSmallPhoneHaveNoNeedlessScaling() {
        assertEquals(280 to 400, nativeRtcSurfaceSize(280, 400))
        assertEquals(480 to 800, nativeRtcSurfaceSize(480, 800))
    }
    @Test fun portraitLandscapeAndTabletBuffersStayBoundedWithoutStretching() {
        for ((w, h) in listOf(1440 to 3200, 3840 to 2160, 2160 to 3840, 1600 to 1600, 1 to 1)) {
            val (bw, bh) = nativeRtcSurfaceSize(w, h)
            assertTrue(bw * bh <= 921_600)
            assertTrue(maxOf(bw, bh) <= 1280)
            assertEquals(w.toDouble() / h, bw.toDouble() / bh, .002)
        }
    }
    @Test fun notLaidOutYetIsSafe() { assertEquals(1 to 1, nativeRtcSurfaceSize(0, 0)) }
}
