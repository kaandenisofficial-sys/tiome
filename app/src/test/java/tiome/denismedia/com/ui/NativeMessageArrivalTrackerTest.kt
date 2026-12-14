package tiome.denismedia.com.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeMessageArrivalTrackerTest {
    private fun item(id: String, timestamp: Long) = NativeMessageArrivalKey(id, timestamp)

    @Test fun initialHistoryAndOlderPagesDoNotAnimate() {
        val tracker = NativeMessageArrivalTracker()
        assertEquals(emptySet<String>(), tracker.consume(emptyList(), loading = true))
        assertEquals(emptySet<String>(), tracker.consume(listOf(item("b", 2), item("c", 3)), loading = false))
        assertEquals(emptySet<String>(), tracker.consume(listOf(item("a", 1), item("b", 2), item("c", 3)), loading = false))
    }

    @Test fun outgoingAndIncomingTailMessagesAnimateOnce() {
        val tracker = NativeMessageArrivalTracker()
        tracker.consume(listOf(item("old", 1)), loading = false)
        assertEquals(setOf("mine"), tracker.consume(listOf(item("old", 1), item("mine", 2)), loading = false))
        assertEquals(setOf("theirs"), tracker.consume(listOf(item("old", 1), item("mine", 2), item("theirs", 3)), loading = false))
        assertEquals(emptySet<String>(), tracker.consume(listOf(item("old", 1), item("mine", 2), item("theirs", 3)), loading = false))
    }

    @Test fun refreshedTailDoesNotReanimateOldMessages() {
        val tracker = NativeMessageArrivalTracker()
        tracker.consume(listOf(item("a", 1), item("b", 2)), loading = false)
        assertEquals(emptySet<String>(), tracker.consume(listOf(item("x", 1), item("y", 2)), loading = false))
        assertEquals(setOf("new"), tracker.consume(listOf(item("x", 1), item("y", 2), item("new", 3)), loading = false))
    }

    @Test fun emptyChatAnimatesFirstNewMessage() {
        val tracker = NativeMessageArrivalTracker()
        tracker.consume(emptyList(), loading = false)
        assertEquals(setOf("first"), tracker.consume(listOf(item("first", 1)), loading = false))
    }
}
