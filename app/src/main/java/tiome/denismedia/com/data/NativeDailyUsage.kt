package tiome.denismedia.com.data

enum class NativeDailyFeature(val key: String, val freeLimit: Int, val title: String, val invitation: String) {
    Calls("calls", 1, "Aramalar", "Daha fazla arama yapmak ister misin?"),
    Discovery("discovery", 5, "Keşfet: beğen ve geç", "Daha fazla insan keşfetmek ister misin?"),
    QuickVideo("quickVideo", 1, "Görüntülü eşleşme", "Yeni biriyle görüntülü tanışmak ister misin?"),
    Messages("messages", 5, "Mesajlar", "Sohbete devam etmek ister misin?"),
    Stories("stories", 1, "Hikaye görüntüleme", "Daha fazla hikaye görmek ister misin?"),
    Posts("posts", 3, "Gönderi paylaşımı", "Daha fazla gönderi paylaşmak ister misin?");

    companion object { fun fromKey(key: String) = entries.firstOrNull { it.key == key } }
}

class NativeDailyLimitException(val feature: NativeDailyFeature) : IllegalStateException("Günlük ücretsiz hakkın doldu.")

internal fun nativeShareMessageId(operationId: String, recipient: String): String = "share_" +
    java.security.MessageDigest.getInstance("SHA-256").digest("$operationId|$recipient".toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }.take(40)

data class NativeDailyUsage(
    val day: String,
    val serverNow: Long,
    val resetsAt: Long,
    val premium: Boolean,
    val storyOwner: String,
    val remaining: Map<NativeDailyFeature, Int?>,
    val receivedAt: Long = System.currentTimeMillis(),
    val revision: Long = 0,
) {
    fun exhausted(feature: NativeDailyFeature, now: Long = System.currentTimeMillis()): Boolean =
        !premium && now + serverNow - receivedAt < resetsAt && remaining[feature] == 0
    fun storyLocked(owner: String, self: String): Boolean = owner != self && owner != storyOwner && exhausted(NativeDailyFeature.Stories)

    companion object {
        fun fromJson(value: com.google.gson.JsonObject): NativeDailyUsage = NativeDailyUsage(
            value.string("day"), value.long("serverNow"), value.long("resetsAt"), value.boolean("premium"), value.string("storyOwner"),
            NativeDailyFeature.entries.associateWith { feature ->
                val remaining = value.getAsJsonObject("remaining")?.get(feature.key)
                if (remaining == null || remaining.isJsonNull) null else remaining.asInt.coerceIn(0, feature.freeLimit)
            }, revision = value.long("revision"),
        )
    }
}
