package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test
import tiome.denismedia.com.data.nativeToggledHeart
import tiome.denismedia.com.data.nativeHeartPatch
import tiome.denismedia.com.data.NativeChatMessage
import tiome.denismedia.com.data.fromJson
import com.google.gson.JsonObject

class NativeHeartContractTest {
    @Test fun doubleTapAddsHeart() { assertEquals(mapOf("viewer" to "❤️"), nativeToggledHeart(emptyMap(), "viewer")) }
    @Test fun secondDoubleTapRemovesHeart() { assertTrue(nativeToggledHeart(mapOf("viewer" to "❤️"), "viewer").isEmpty()) }
    @Test fun otherUserReactionIsPreserved() { assertEquals(mapOf("peer" to "👍", "viewer" to "❤️"), nativeToggledHeart(mapOf("peer" to "👍"), "viewer")) }
    @Test fun blankUserCannotCreateReaction() { assertTrue(nativeToggledHeart(emptyMap(), "").isEmpty()) }
    @Test fun unlikeUsesExplicitNullForDeepMergeServer() { assertTrue(nativeHeartPatch(mapOf("viewer" to "❤️"), "viewer").getAsJsonObject("reactions")["viewer"].isJsonNull) }
    @Test fun patchNeverOverwritesOtherUserReaction() { assertEquals(setOf("viewer"), nativeHeartPatch(mapOf("peer" to "👍"), "viewer").getAsJsonObject("reactions").keySet()) }
    @Test fun nullServerReactionDoesNotRender() {
        val raw = JsonObject().apply { add("reactions", JsonObject().apply { add("viewer", com.google.gson.JsonNull.INSTANCE); addProperty("peer", "👍") }) }
        assertEquals(mapOf("peer" to "👍"), NativeChatMessage.fromJson(raw).reactions)
    }
    @Test(expected = IllegalArgumentException::class) fun blankActorCannotSendPatch() { nativeHeartPatch(emptyMap(), "") }
}
