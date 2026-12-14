package tiome.denismedia.com.data

import com.google.gson.JsonNull
import com.google.gson.JsonObject

internal fun nativeToggledHeart(reactions: Map<String, String>, actorUid: String): Map<String, String> =
    nativeToggledReaction(reactions, actorUid, "❤️")

internal val nativeMessageEmojis = listOf("❤️", "👍", "😂", "😮", "😢", "🙏")

internal fun nativeToggledReaction(reactions: Map<String, String>, actorUid: String, emoji: String): Map<String, String> =
    reactions.toMutableMap().apply {
        if (actorUid.isNotBlank()) {
            require(emoji in nativeMessageEmojis)
            if (get(actorUid) == emoji) remove(actorUid) else put(actorUid, emoji)
        }
    }

/** The API deep-merges maps: omission does NOT remove an existing reaction. */
internal fun nativeHeartPatch(reactions: Map<String, String>, actorUid: String): JsonObject {
    return nativeReactionPatch(reactions, actorUid, "❤️")
}

internal fun nativeReactionPatch(reactions: Map<String, String>, actorUid: String, emoji: String): JsonObject {
    require(actorUid.isNotBlank())
    require(emoji in nativeMessageEmojis)
    return JsonObject().apply {
        add("reactions", JsonObject().apply {
            if (reactions[actorUid] == emoji) add(actorUid, JsonNull.INSTANCE)
            else addProperty(actorUid, emoji)
        })
    }
}
