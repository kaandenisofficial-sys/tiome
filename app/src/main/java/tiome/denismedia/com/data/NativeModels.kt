package tiome.denismedia.com.data

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.UUID

data class NativeLocation(
    val lat: Double,
    val lng: Double,
    val accuracyMeters: Double? = null,
    val measuredAt: Long = 0L,
)

data class NativeIceServer(
    val urls: List<String>,
    val username: String = "",
    val credential: String = "",
)

data class NativeProfile(
    val id: String,
    val name: String,
    val username: String,
    val age: Int,
    val bio: String,
    val images: List<String>,
    val interests: List<String>,
    val gender: String,
    val interestedIn: String,
    val distanceKm: Double?,
    val location: NativeLocation?,
    val email: String,
    val isPremium: Boolean,
    val isDiscoveryHidden: Boolean,
    val globalDiscoveryEnabled: Boolean,
    val online: Boolean,
    val updatedAt: Long,
    val birthDate: String = "",
    val occupation: String = "",
    val education: String = "",
    val relationshipGoal: String = "",
    val interestCategories: Map<String, List<String>> = emptyMap(),
    val maxDistance: Int = 50,
    val isAdmin: Boolean = false,
    val passportEnabled: Boolean = false,
    val passportCountryCode: String = "",
    val passportCountryName: String = "",
    val onboardingCompleted: Boolean = true,
    val isFaceVerified: Boolean = false,
    val mainPhotoLocked: Boolean = false,
    val communityGuidelinesAccepted: Boolean = false,
    val messagesRemainingToday: Int = 10,
    val likesRemainingToday: Int = 10,
    val specialRemainingToday: Int = 2,
    val lastUsageResetDate: String = "",
    val createdAt: Long = 0L,
    val lastActive: Long = 0L,
    val chatProgress: Map<String, Int> = emptyMap(),
    val likeNote: String? = null,
) {
    companion object
    val primaryImage: String get() = images.firstOrNull().orEmpty()
    val displayName: String get() = name.ifBlank { username.ifBlank { "Tiome" } }
}

data class NativeStory(
    val id: String,
    val userId: String,
    val userName: String,
    val userPhoto: String,
    val mediaUrl: String,
    val mediaPath: String,
    val mediaContentType: String,
    val type: String,
    val text: String,
    val createdAt: Long,
    val expiresAt: Long,
    val viewCount: Int,
    val serverUpdatedAt: Long = 0L,
    val likeCount: Long = 0L,
    val liked: Boolean = false,
    val highlighted: Boolean = false,
    val isHighlight: Boolean = false,
    val highlightTitle: String = "",
) {
    companion object
    val isVideo: Boolean get() = type == "video" || mediaContentType.startsWith("video/")
    val isActive: Boolean get() = expiresAt <= 0L || expiresAt > System.currentTimeMillis()
}

data class NativeChatMessage(
    val id: String,
    val chatId: String,
    val senderId: String,
    val receiverId: String,
    val senderName: String,
    val senderPhoto: String,
    val text: String,
    val type: String,
    val mediaUrl: String,
    val mediaPath: String,
    val mediaContentType: String,
    val timestamp: Long,
    val read: Boolean,
    val readAt: Long = 0L,
    val deleted: Boolean,
    val recalled: Boolean,
    val replyToText: String,
    val replyToSender: String,
    val reactions: Map<String, String>,
    val mediaViewLimit: Int = 0,
    val mediaViewCounts: Map<String, Int> = emptyMap(),
    val mediaExpired: Boolean = false,
    val mediaExpiredAt: Long = 0L,
    val delivered: Boolean = false,
    val systemEvent: String = "",
    val callId: String = "",
    val callType: String = "",
    val callStatus: String = "",
    val clearBefore: Long = 0L,
    val updatedAt: Long = 0L,
    val serverUpdatedAt: Long = 0L,
    val deletedFor: List<String> = emptyList(),
    val edited: Boolean = false,
    val sharedContentId: String = "",
    val sharedContentKind: String = "",
    val sharedAuthorName: String = "",
    val sharedExpiresAt: Long = 0L,
) {
    companion object
    val isMedia: Boolean get() = type == "image" || type == "video" || type == "voice"
    val displayText: String
        get() = when {
            recalled || deleted || mediaExpired -> "İçerik silindi"
            text.isNotBlank() -> text
            type == "image" -> "Fotoğraf"
            type == "video" -> "Video"
            type == "voice" -> "Ses Kaydı"
            type == "shared_story" -> "Paylaşılan hikaye"
            type == "shared_post" -> "Paylaşılan gönderi"
            else -> ""
        }
}

data class NativeChatSummary(
    val chatId: String,
    val otherUserId: String,
    val otherName: String,
    val otherPhoto: String,
    val lastMessage: NativeChatMessage,
    val unreadCount: Int,
)

data class NativeBlock(
    val id: String,
    val toId: String,
    val toName: String,
    val toPhoto: String,
    val timestamp: Long,
) {
    companion object
}

data class NativeStoryViewer(
    val id: String,
    val name: String,
    val photo: String,
    val viewedAt: Long,
)

data class NativeStoryViewers(
    val storyId: String,
    val viewCount: Int,
    val viewers: List<NativeStoryViewer>,
)

data class NativeQuickVideoAssignment(
    val sessionId: String,
    val role: String,
    val peerUid: String,
    val peerProfile: NativeProfile,
    val distanceKm: Double,
    val status: String,
    val likedByMe: Boolean,
    val likedByPeer: Boolean,
    val mutualMatch: Boolean,
    val expiresAt: Long,
    val createdAt: Long,
) {
    companion object
}

internal fun JsonElement.asObjectOrNull(): JsonObject? = if (isJsonObject) asJsonObject else null

internal fun JsonObject.string(name: String): String = runCatching {
    get(name)?.takeUnless { it.isJsonNull }?.asString.orEmpty()
}.getOrDefault("")

internal fun JsonObject.long(name: String): Long = runCatching {
    get(name)?.takeUnless { it.isJsonNull }?.asLong ?: 0L
}.getOrDefault(0L)

internal fun JsonObject.int(name: String): Int = runCatching {
    get(name)?.takeUnless { it.isJsonNull }?.asInt ?: 0
}.getOrDefault(0)

internal fun JsonObject.doubleOrNull(name: String): Double? = runCatching {
    get(name)?.takeUnless { it.isJsonNull }?.asDouble
}.getOrNull()

internal fun JsonObject.boolean(name: String): Boolean = runCatching {
    get(name)?.takeUnless { it.isJsonNull }?.asBoolean ?: false
}.getOrDefault(false)

internal fun JsonObject.arrayStrings(name: String): List<String> {
    val value = get(name) ?: return emptyList()
    if (!value.isJsonArray) return emptyList()
    return value.asJsonArray.mapNotNull { item ->
        runCatching { item.asString.trim() }.getOrNull()?.takeIf { it.isNotBlank() }
    }
}

internal fun JsonObject.stringListMap(name: String): Map<String, List<String>> {
    val value = get(name)?.asObjectOrNull() ?: return emptyMap()
    return value.entrySet().mapNotNull { (key, item) ->
        if (!item.isJsonArray) return@mapNotNull null
        key to item.asJsonArray.mapNotNull { child -> runCatching { child.asString }.getOrNull() }
    }.toMap()
}

internal fun JsonObject.intMap(name: String): Map<String, Int> {
    val value = get(name)?.asObjectOrNull() ?: return emptyMap()
    return value.entrySet().mapNotNull { (key, item) ->
        runCatching { key to item.asInt }.getOrNull()
    }.toMap()
}

internal fun JsonObject.objectOrEmpty(name: String): JsonObject = get(name)?.asObjectOrNull() ?: JsonObject()

fun NativeProfile.Companion.fromJson(raw: JsonObject): NativeProfile {
    val locationObject = raw.objectOrEmpty("location")
    fun point(source: JsonObject): NativeLocation? {
        val lat = source.doubleOrNull("lat") ?: source.doubleOrNull("latitude") ?: return null
        val lng = source.doubleOrNull("lng") ?: source.doubleOrNull("longitude") ?: return null
        return NativeLocation(lat, lng, source.doubleOrNull("accuracyMeters"), source.long("measuredAt")).takeIf(::nativeValidGps)
    }
    // The canonical full-precision location wins over old root aliases; never mix half a coordinate pair.
    val location = point(locationObject) ?: point(raw)
    val images = (raw.arrayStrings("images") + raw.arrayStrings("photos")).distinct()
        .ifEmpty { listOf(raw.string("photoURL")).filter(String::isNotBlank) }
    return NativeProfile(
        id = raw.string("id").ifBlank { raw.string("uid") },
        name = raw.string("displayName").ifBlank { raw.string("name") },
        username = raw.string("username").removePrefix("@"),
        age = raw.int("age"),
        bio = raw.string("bio"),
        images = images,
        interests = raw.arrayStrings("interests"),
        gender = raw.string("gender"),
        interestedIn = raw.string("interestedIn"),
        distanceKm = raw.doubleOrNull("distanceKm"),
        location = location,
        email = raw.string("email").lowercase(),
        isPremium = raw.boolean("isPremium"),
        isDiscoveryHidden = raw.boolean("isDiscoveryHidden"),
        globalDiscoveryEnabled = raw.boolean("globalDiscoveryEnabled"),
        online = raw.boolean("online") || raw.boolean("isOnline"),
        updatedAt = raw.long("serverUpdatedAt").takeIf { it > 0L } ?: raw.long("updatedAt"),
        birthDate = raw.string("birthDate"),
        occupation = raw.string("occupation"),
        education = raw.string("education"),
        relationshipGoal = raw.string("relationshipGoal"),
        interestCategories = raw.stringListMap("interestCategories"),
        maxDistance = raw.int("maxDistance").takeIf { it in 1..100 } ?: 50,
        isAdmin = raw.boolean("isAdmin"),
        passportEnabled = raw.boolean("passportEnabled"),
        passportCountryCode = raw.string("passportCountryCode"),
        passportCountryName = raw.string("passportCountryName"),
        onboardingCompleted = raw.get("onboardingCompleted")?.let { runCatching { it.asBoolean }.getOrDefault(true) } ?: true,
        isFaceVerified = raw.boolean("isFaceVerified"),
        mainPhotoLocked = raw.boolean("mainPhotoLocked"),
        communityGuidelinesAccepted = raw.boolean("communityGuidelinesAccepted"),
        messagesRemainingToday = raw.int("messagesRemainingToday").takeIf { raw.has("messagesRemainingToday") } ?: 10,
        likesRemainingToday = raw.int("likesRemainingToday").takeIf { raw.has("likesRemainingToday") } ?: 10,
        specialRemainingToday = raw.int("specialRemainingToday").takeIf { raw.has("specialRemainingToday") } ?: 2,
        lastUsageResetDate = raw.string("lastUsageResetDate"),
        createdAt = raw.long("createdAt"),
        lastActive = raw.long("lastActive"),
        chatProgress = raw.intMap("chatProgress"),
    )
}

fun NativeStory.Companion.fromJson(raw: JsonObject): NativeStory = NativeStory(
    id = raw.string("id"),
    userId = raw.string("userId"),
    userName = raw.string("userName").ifBlank { raw.string("name") },
    userPhoto = raw.string("userPhoto"),
    mediaUrl = raw.string("mediaUrl"),
    mediaPath = raw.string("mediaPath"),
    mediaContentType = raw.string("mediaContentType"),
    type = raw.string("type").ifBlank { "image" },
    text = raw.string("text"),
    createdAt = raw.long("createdAt"),
    expiresAt = raw.long("expiresAt"),
    viewCount = raw.int("viewCount"),
    serverUpdatedAt = maxOf(raw.long("serverUpdatedAt"), raw.long("updatedAt"), raw.long("createdAt")),
    likeCount = raw.long("likeCount").coerceAtLeast(0),
    liked = raw.boolean("liked"), highlighted = raw.boolean("highlighted"),
    isHighlight = raw.boolean("isHighlight"), highlightTitle = raw.string("highlightTitle"),
)

fun NativeBlock.Companion.fromJson(raw: JsonObject): NativeBlock = NativeBlock(
    id = raw.string("id"),
    toId = raw.string("to"),
    toName = raw.string("toName").ifBlank { "Tiome" },
    toPhoto = raw.string("toPhoto"),
    timestamp = raw.long("timestamp"),
)

fun NativeQuickVideoAssignment.Companion.fromJson(raw: JsonObject): NativeQuickVideoAssignment {
    val peer = raw.objectOrEmpty("peerProfile").apply {
        if (!has("id")) addProperty("id", raw.string("peerUid"))
    }
    return NativeQuickVideoAssignment(
        sessionId = raw.string("sessionId"),
        role = raw.string("role"),
        peerUid = raw.string("peerUid"),
        peerProfile = NativeProfile.fromJson(peer),
        distanceKm = raw.doubleOrNull("distanceKm") ?: 0.0,
        status = raw.string("status"),
        likedByMe = raw.boolean("likedByMe"),
        likedByPeer = raw.boolean("likedByPeer"),
        mutualMatch = raw.boolean("mutualMatch"),
        expiresAt = raw.long("expiresAt"),
        createdAt = raw.long("createdAt"),
    )
}

fun NativeChatMessage.Companion.fromJson(raw: JsonObject): NativeChatMessage {
    val reply = raw.objectOrEmpty("replyTo")
    val reactionObject = raw.objectOrEmpty("reactions")
    val reactions = reactionObject.entrySet().mapNotNull { (key, value) ->
        runCatching { key to value.asString }.getOrNull()
    }.toMap()
    return NativeChatMessage(
        id = raw.string("id"),
        chatId = raw.string("chatId"),
        senderId = raw.string("senderId").ifBlank { raw.string("from") },
        receiverId = raw.string("receiverId").ifBlank { raw.string("to") },
        senderName = raw.string("senderName"),
        senderPhoto = raw.string("senderPhoto"),
        text = raw.string("text"),
        type = raw.string("type").ifBlank { "text" },
        mediaUrl = raw.string("mediaUrl"),
        mediaPath = raw.string("mediaPath"),
        mediaContentType = raw.string("mediaContentType"),
        timestamp = raw.long("timestamp"),
        read = raw.boolean("read"),
        readAt = raw.long("readAt"),
        deleted = raw.boolean("deleted"),
        recalled = raw.boolean("recalled"),
        replyToText = reply.string("text").ifBlank { raw.string("replyToText") },
        replyToSender = reply.string("senderName").ifBlank { raw.string("replyToSender") },
        reactions = reactions,
        mediaViewLimit = raw.int("mediaViewLimit").coerceIn(0, 2),
        mediaViewCounts = raw.intMap("mediaViewCounts"),
        mediaExpired = raw.boolean("mediaExpired"),
        mediaExpiredAt = raw.long("mediaExpiredAt"),
        delivered = raw.boolean("delivered"),
        systemEvent = raw.string("systemEvent"),
        callId = raw.string("callId"),
        callType = raw.string("callType"),
        callStatus = raw.string("callStatus"),
        clearBefore = raw.long("clearBefore"),
        updatedAt = raw.long("updatedAt"),
        serverUpdatedAt = raw.long("serverUpdatedAt"),
        deletedFor = raw.arrayStrings("deletedFor"),
        edited = raw.boolean("edited"),
        sharedContentId = raw.string("sharedContentId"),
        sharedContentKind = raw.string("sharedContentKind"),
        sharedAuthorName = raw.string("sharedAuthorName"),
        sharedExpiresAt = raw.long("sharedExpiresAt"),
    )
}

fun parseJsonObject(value: String): JsonObject = JsonParser.parseString(value).asObjectOrNull() ?: JsonObject()

fun parseJsonArray(value: String): JsonArray = runCatching { JsonParser.parseString(value).asJsonArray }.getOrDefault(JsonArray())

fun newNativeId(prefix: String): String = "${prefix}_${UUID.randomUUID()}"
