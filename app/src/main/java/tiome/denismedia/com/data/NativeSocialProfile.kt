package tiome.denismedia.com.data

import com.google.gson.JsonObject

data class NativeSocialProfile(
    val profile: NativeProfile, val postCount: Long = 0L, val matchCount: Long = 0L, val likeCount: Long = 0L,
    val locked: Boolean = false, val privateProfile: Boolean = false, val matched: Boolean = false, val profileLiked: Boolean = false,
    val highlights: List<NativeStory> = emptyList(),
) {
    companion object {
        fun fromJson(value: JsonObject): NativeSocialProfile = NativeSocialProfile(
            NativeProfile.fromJson(value.getAsJsonObject("profile")), value.long("postCount").coerceAtLeast(0),
            value.long("matchCount").coerceAtLeast(0), value.long("likeCount").coerceAtLeast(0), value.boolean("locked"),
            value.boolean("privateProfile"), value.boolean("matched"), value.boolean("profileLiked"),
            if (value.boolean("locked")) emptyList() else value.getAsJsonArray("highlights")?.map { NativeStory.fromJson(it.asJsonObject) }.orEmpty(),
        )
    }
}

internal val nativeProfilePostTypes = listOf("image", "video", "text", "voice")
internal fun nativeProfilePostType(type: String): String = type.takeIf { it in nativeProfilePostTypes } ?: "image"
internal fun nativePostLikeCount(count: Long, before: Boolean, wanted: Boolean): Long =
    (count + if (before == wanted) 0 else if (wanted) 1 else -1).coerceAtLeast(0)
