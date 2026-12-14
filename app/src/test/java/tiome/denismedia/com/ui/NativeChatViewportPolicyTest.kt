package tiome.denismedia.com.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeChatViewportPolicyTest {
    @Test fun keyboardResizeKeepsTheConversationEndVisible() {
        assertTrue(shouldFollowNativeChatResize(430, 99, true))
        assertTrue(shouldFollowNativeChatResize(99, 430, true))
    }
    @Test fun resizingDoesNotInterruptReadingHistory() {
        assertFalse(shouldFollowNativeChatResize(430, 99, false))
        assertFalse(shouldFollowNativeChatResize(99, 430, false))
    }
    @Test fun initialAndUnchangedLayoutsDoNotTriggerResizeScrolling() {
        assertFalse(shouldFollowNativeChatResize(0, 430, true))
        assertFalse(shouldFollowNativeChatResize(430, 0, true))
        assertFalse(shouldFollowNativeChatResize(430, 430, true))
    }
    @Test fun shortComposerPreservesNormalSizingAndLargeFontRoom() {
        assertEquals(92f, nativeChatComposerHeightDp(844f, 1f))
        assertEquals(72f, nativeChatComposerHeightDp(300f, 1f))
        assertEquals(56f, nativeChatComposerHeightDp(240f, 1f))
        assertEquals(52f, nativeChatComposerHeightDp(197f, 1f))
        assertTrue(nativeChatComposerHeightDp(197f, 2f) >= 68f)
    }
    @Test fun shortKeyboardViewportWidensBubblesWithoutChangingNormalLayouts() {
        assertEquals(.95f, nativeChatBubbleWidthFraction(197f))
        assertEquals(.75f, nativeChatBubbleWidthFraction(240f))
        assertEquals(.75f, nativeChatBubbleWidthFraction(844f))
    }
}
