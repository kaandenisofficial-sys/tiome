package tiome.denismedia.com.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeOnboardingLayoutTest {
    @Test fun shortViewportCompactsBeforeItCanScroll() {
        assertEquals(0, nativeOnboardingMetrics(850f, 1f, false).tier)
        assertEquals(1, nativeOnboardingMetrics(650f, 1f, false).tier)
        assertEquals(2, nativeOnboardingMetrics(480f, 1f, false).tier)
        assertEquals(2, nativeOnboardingMetrics(850f, 1f, true).tier)
        assertEquals(2, nativeOnboardingMetrics(700f, 1.5f, false).tier)
        assertTrue(nativeOnboardingMetrics(480f, 1f, false).buttonHeight.value >= 48f)
        assertTrue(nativeOnboardingMetrics(426f, 1f, false).tight)
        assertTrue(nativeOnboardingMetrics(480f, 1f, false).tight)
        assertFalse(nativeOnboardingMetrics(550f, 1f, false).tight)
        assertEquals(48f, nativeOnboardingMetrics(426f, 1f, false).buttonHeight.value)
    }

    @Test fun footerStaysInsideViewportAndNeverOverlapsAValidForm() {
        for (mode in listOf("top", "center", "bottom", "three-auto", "flow")) {
            val layout = nativeOnboardingSections(500, 90, 230, 54, 8, mode)
            assertTrue(layout.fits)
            assertEquals(446, layout.footerY)
            assertTrue(layout.middleY >= 98)
            assertTrue(layout.middleY + 230 + 8 <= layout.footerY)
        }
    }

    @Test fun introWithoutAnActionIsCenteredAndHasNoReservedFooter() {
        val layout = nativeOnboardingSections(500, 0, 220, 0, 8, "center")
        assertTrue(layout.fits)
        assertEquals(140, layout.middleY)
        assertEquals(500, layout.footerY)
    }

    @Test fun testsMustDetectOverflowInsteadOfClaimingClippedControlsFit() {
        assertFalse(nativeOnboardingSections(240, 90, 160, 54, 8, "top").fits)
    }

    @Test fun compactTierUsesRemainingFormHeightAfterChrome() {
        assertEquals(1, nativeOnboardingMetrics(717f, 1f, false).tier)
        assertEquals(2, nativeOnboardingMetrics(515f, 1f, false).tier)
        assertTrue(nativeOnboardingMetrics(421f, 1f, false).tight)
        assertEquals(2, nativeOnboardingMetrics(717f, 1.3f, false).tier)
    }

    @Test fun extraShortWindowsDoNotShrinkPrimaryTouchTargets() {
        val metrics = nativeOnboardingMetrics(281f, 1f, false)
        assertTrue(metrics.extraShort)
        assertEquals(48f, metrics.buttonHeight.value)
        assertEquals(128f, metrics.photoHeight.value)
        assertFalse(nativeOnboardingMetrics(441f, 1f, false).extraShort)
    }

    @Test fun longRulesAccountForLargeFontWrappingWithoutChangingDefaultLayout() {
        assertEquals(nativeOnboardingMetrics(759f, 1f, false), nativeOnboardingMetrics(759f, 1f, false, denseText = true))
        val metrics = nativeOnboardingMetrics(759f, 1.3f, false, denseText = true)
        assertEquals(2, metrics.tier)
        assertTrue(metrics.tight)
        assertTrue(metrics.veryShort)
        assertTrue(metrics.buttonHeight.value >= 48f)
        assertEquals(1, nativeOnboardingMetrics(759f, 1.3f, false).tier)
    }
}
