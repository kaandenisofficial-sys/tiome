package tiome.denismedia.com.data

import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class NativeInteractionDecisionTest {
    private val candidate = profile("candidate")
    private val other = profile("other")

    @Test fun `passing removes an incoming like and adds one missed profile`() {
        val before = NativeInteractions(listOf(candidate, other), emptyList())
        val after = before.afterSwipe(candidate, liked = false)

        assertEquals(listOf(other), after.likedYou)
        assertEquals(listOf(candidate), after.passedProfiles)
        assertEquals(after, after.afterSwipe(candidate, liked = false))
    }

    @Test fun `returning a like preserves other profiles and shows the match`() {
        val before = NativeInteractions(listOf(candidate, other), emptyList(), passedProfiles = listOf(candidate))
        val after = before.afterSwipe(candidate, liked = true, matched = true)

        assertEquals(listOf(other), after.likedYou)
        assertEquals(listOf(candidate), after.likedProfiles)
        assertEquals(listOf(candidate), after.matches)
        assertEquals(emptyList<NativeProfile>(), after.passedProfiles)
    }

    private fun profile(id: String) = NativeProfile.fromJson(JsonObject().apply { addProperty("id", id) })
}
