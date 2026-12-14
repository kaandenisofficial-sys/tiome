package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test
import com.google.gson.JsonParser
import tiome.denismedia.com.data.*

class NativeDailyUsageTest {
    private fun usage(premium: Boolean = false) = NativeDailyUsage("2026-10-06", 1_000, 2_000, premium, "author",
        NativeDailyFeature.entries.associateWith { 0 }, receivedAt = 500)
    @Test fun callAllowanceIsOne() { assertEquals(1, NativeDailyFeature.Calls.freeLimit) }
    @Test fun discoveryAllowanceCombinesLikeAndPass() { assertEquals(5, NativeDailyFeature.Discovery.freeLimit) }
    @Test fun oneVideoMatchIsSeparateFromCalls() { assertEquals(1, NativeDailyFeature.QuickVideo.freeLimit); assertNotEquals(NativeDailyFeature.Calls, NativeDailyFeature.QuickVideo) }
    @Test fun allMessagesShareFiveActions() { assertEquals(5, NativeDailyFeature.Messages.freeLimit) }
    @Test fun threeNewPostsPerDay() { assertEquals(3, NativeDailyFeature.Posts.freeLimit) }
    @Test fun ownStoriesAndPaidUsersAreNeverLocked() {
        assertFalse(usage().storyLocked("me", "me"))
        assertFalse(usage(true).storyLocked("other", "me"))
    }
    @Test fun spentStoryAllowanceOnlyLocksOtherAuthors() {
        val value = usage().copy(receivedAt = System.currentTimeMillis(), resetsAt = Long.MAX_VALUE)
        assertFalse(value.storyLocked("author", "me"))
        assertTrue(value.storyLocked("other", "me"))
    }
    @Test fun shareRetryHasStableServerMessageId() {
        assertEquals(nativeShareMessageId("alice_operation", "bob"), nativeShareMessageId("alice_operation", "bob"))
        assertNotEquals(nativeShareMessageId("alice_operation", "bob"), nativeShareMessageId("alice_operation", "carol"))
        assertEquals("share_937cde6e292f8bbd97cd3a00fb8100713bbc4a34", nativeShareMessageId("alice_operation", "bob"))
    }
    @Test fun spentCallsOpenPaywallBeforeMidnight() { assertTrue(usage().exhausted(NativeDailyFeature.Calls, 600)) }
    @Test fun staleCounterDoesNotBlockNextDay() { assertFalse(usage().exhausted(NativeDailyFeature.Calls, 1_500)) }
    @Test fun premiumDoesNotLockAnyFeature() { NativeDailyFeature.entries.forEach { assertFalse(usage(true).exhausted(it, 600)) } }
    @Test fun realServerTimeOverridesWrongDeviceClock() {
        val value = usage().copy(receivedAt = 99_999)
        assertTrue(value.exhausted(NativeDailyFeature.Calls, 100_000))
    }
    @Test fun authoritativeSnapshotParsesAllSixFeatures() {
        val value = NativeDailyUsage.fromJson(JsonParser.parseString("""{"day":"2026-10-06","serverNow":1000,"resetsAt":2000,"premium":false,"remaining":{"calls":1,"discovery":5,"quickVideo":1,"messages":5,"stories":1,"posts":3}}""").asJsonObject)
        NativeDailyFeature.entries.forEach { assertEquals(it.freeLimit, value.remaining[it]) }
    }
}
