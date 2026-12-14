package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test
import tiome.denismedia.com.data.*

class NativeReactionTest {
    @Test fun emojiToggleNeverChangesPeerReaction() {
        val original = mapOf("peer" to "❤️", "me" to "❤️")
        val changed = nativeToggledReaction(original, "me", "👍")
        assertEquals(mapOf("peer" to "❤️", "me" to "👍"), changed)
        assertEquals(mapOf("peer" to "❤️"), nativeToggledReaction(changed, "me", "👍"))
    }
    @Test fun apiRemovalUsesExplicitNullForActorOnly() {
        val patch = nativeReactionPatch(mapOf("peer" to "❤️", "me" to "🙏"), "me", "🙏").getAsJsonObject("reactions")
        assertEquals(1, patch.size())
        assertTrue(patch.get("me").isJsonNull)
        assertEquals("😮", nativeReactionPatch(emptyMap(), "me", "😮").getAsJsonObject("reactions").get("me").asString)
    }
}
