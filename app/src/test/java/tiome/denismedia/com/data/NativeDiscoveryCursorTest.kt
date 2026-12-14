package tiome.denismedia.com.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NativeDiscoveryCursorTest {
    @Test
    fun `next cursor uses oldest record from descending page`() {
        assertEquals(4_000L, nextDiscoveryCursor(listOf(profile(5_000L), profile(4_500L), profile(4_000L)), 0L))
    }

    @Test
    fun `next cursor advances after later page instead of repeating first page`() {
        assertEquals(3_000L, nextDiscoveryCursor(listOf(profile(3_500L), profile(3_000L)), 4_000L))
    }

    @Test
    fun `empty timestamp data preserves current cursor`() {
        assertEquals(4_000L, nextDiscoveryCursor(listOf(profile(0L)), 4_000L))
    }

    @Test
    fun `empty page marks discovery end`() {
        assertEquals(true, isDiscoveryPageEndReached(0, 5, 4_000L, 4_000L))
    }

    @Test
    fun `partial page marks discovery end`() {
        assertEquals(true, isDiscoveryPageEndReached(3, 5, 4_000L, 3_000L))
    }

    @Test
    fun `full page with advancing cursor continues discovery`() {
        assertEquals(false, isDiscoveryPageEndReached(5, 5, 4_000L, 3_000L))
    }

    @Test
    fun `non advancing cursor marks discovery end`() {
        assertEquals(true, isDiscoveryPageEndReached(5, 5, 4_000L, 4_000L))
    }

    private fun profile(updatedAt: Long) = NativeProfile(
        id = "user_$updatedAt",
        name = "Tiome",
        username = "tiome$updatedAt",
        age = 24,
        bio = "",
        images = emptyList(),
        interests = emptyList(),
        gender = "",
        interestedIn = "",
        distanceKm = null,
        location = null,
        email = "",
        isPremium = false,
        isDiscoveryHidden = false,
        globalDiscoveryEnabled = false,
        online = false,
        updatedAt = updatedAt,
    )
}
