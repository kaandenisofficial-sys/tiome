package tiome.denismedia.com.ui

import org.junit.Assert.*
import org.junit.Test

class NativeFeedVideoTest {
    @Test fun visibleVideoCanPlay() { assertTrue(nativeFeedVideoFocused(true, true, true, 1f)) }
    @Test fun scrollOutPauses() { assertFalse(nativeFeedVideoFocused(true, true, true, .79f)) }
    @Test fun differentPagePauses() { assertFalse(nativeFeedVideoFocused(false, true, true, 1f)) }
    @Test fun backgroundPauses() { assertFalse(nativeFeedVideoFocused(true, false, true, 1f)) }
    @Test fun AnotherWindowPauses() { assertFalse(nativeFeedVideoFocused(true, true, false, 1f)) }
    @Test fun invalidBoundsCannotPlay() { assertFalse(nativeFeedVideoFocused(true, true, true, Float.NaN)) }
}
