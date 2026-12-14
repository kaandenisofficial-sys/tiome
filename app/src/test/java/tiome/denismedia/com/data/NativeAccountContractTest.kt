package tiome.denismedia.com.data

import org.junit.Assert.*
import org.junit.Test

class NativeAccountContractTest {
    private val profile = NativeProfile("me", "Me", "me", 25, "", listOf("photo"), emptyList(), "", "", null, null, "", false, false, false, false, 100, chatProgress = mapOf("peer" to 30))
    @Test fun `older quota snapshot never restores spent balance`() {
        val current = profile.copy(messagesRemainingToday = 8)
        assertEquals(current, mergeNativeAccountProfile(current, profile.copy(updatedAt = 99, messagesRemainingToday = 10)))
    }
    @Test fun `newer premium and quota changes become visible`() {
        val merged = mergeNativeAccountProfile(profile, profile.copy(updatedAt = 101, isPremium = true, messagesRemainingToday = 7))
        assertTrue(merged.isPremium); assertEquals(7, merged.messagesRemainingToday)
    }
    @Test fun `snapshot cannot reduce locally completed chat level`() {
        val merged = mergeNativeAccountProfile(profile, profile.copy(updatedAt = 101, chatProgress = mapOf("peer" to 5, "new" to 3)))
        assertEquals(mapOf("peer" to 30, "new" to 3), merged.chatProgress)
    }
    @Test fun `other account and incomplete record cannot replace profile`() {
        assertEquals(profile, mergeNativeAccountProfile(profile, profile.copy(id = "other", updatedAt = 200)))
        assertEquals(profile, mergeNativeAccountProfile(profile, profile.copy(images = emptyList(), updatedAt = 200)))
    }
}
