package tiome.denismedia.com.data

import java.util.Locale

/** Machine-generated records are localized on display, never saved as translated chat text. */
internal data class NativeMessageNotice(
    val textKey: String,
    val callTypeKey: String = "",
    val duration: String = "",
) {
    fun format(translatedText: String, translatedCallType: String = ""): String =
        translatedText.replace("{{callType}}", translatedCallType) +
            if (duration.isNotBlank()) " · $duration" else ""
}

private val legacyCallClock = Regex("(?:^|[•·])\\s*([0-9]+):([0-5][0-9])\\s*$")
private val callNoticeTemplates = mapOf(
    "ringing" to "{{callType}} • Arıyor",
    "accepted" to "{{callType}} • Açıldı",
    "connected" to "{{callType}} • Görüşme devam ediyor",
    "rejected" to "Cevapsız {{callType}} • Kullanıcı meşgul",
    "no_answer" to "Cevapsız {{callType}} • Aramayı kaçırdın",
    "ended" to "{{callType}} • Arama sonlandı",
)

internal fun nativeMessageNotice(message: NativeChatMessage): NativeMessageNotice? {
    if (message.recalled || message.deleted || message.mediaExpired) return NativeMessageNotice("İçerik silindi")
    if (message.systemEvent == "chat_cleared") return NativeMessageNotice("Sohbet geçmişi başarıyla temizlendi.")
    val system = message.type == "system"
    val call = message.systemEvent == "call_history" || system && (
        message.callId.isNotBlank() || message.callType.isNotBlank() || message.id.startsWith("call_event_") ||
            legacyCallType(message.text) != null
        )
    if (!call) return if (system) NativeMessageNotice(message.text.ifBlank { "Mesaj" }) else null

    val type = message.callType.lowercase(Locale.ROOT).takeIf { it == "voice" || it == "video" }
        ?: legacyCallType(message.text) ?: "voice"
    val typeKey = if (type == "video") "Görüntülü arama" else "Sesli arama"
    val status = message.callStatus.lowercase(Locale.ROOT).ifBlank { legacyCallStatus(message.text) }
    // Never expose an unknown backend status in the wrong language.
    val template = callNoticeTemplates[status] ?: return NativeMessageNotice(typeKey)
    return NativeMessageNotice(template, typeKey, if (status == "ended") legacyCallDuration(message.text) else "")
}

private fun legacyCallType(text: String): String? {
    val prefix = text.substringBefore('•').substringBefore('·').trim().lowercase(Locale.ROOT)
        .removePrefix(callNoticeTemplates.getValue("no_answer").substringBefore("{{callType}}").lowercase(Locale.ROOT))
        .removePrefix("missed ")
    return when (prefix) {
        "görüntülü arama", "video call" -> "video"
        "sesli arama", "voice call" -> "voice"
        else -> null
    }
}

private fun legacyCallStatus(text: String): String {
    val status = text.split('•', '·').getOrNull(1)?.trim()?.lowercase(Locale.ROOT) ?: return ""
    callNoticeTemplates.entries.firstOrNull { it.value.substringAfter(" • ").lowercase(Locale.ROOT) == status }
        ?.let { return it.key }
    return when (status) {
        "calling" -> "ringing"
        "answered" -> "accepted"
        "call in progress" -> "connected"
        "user busy" -> "rejected"
        "you missed the call", "no answer" -> "no_answer"
        "call ended" -> "ended"
        else -> ""
    }
}

private fun legacyCallDuration(text: String): String {
    val clock = legacyCallClock.find(text) ?: return ""
    val minutes = clock.groupValues[1].toLongOrNull() ?: return ""
    val seconds = clock.groupValues[2].toInt()
    // Older servers subtracted connectedAt=0 from an epoch timestamp. That is not a duration.
    if (minutes !in 0 until 525_600L || minutes == 0L && seconds == 0) return ""
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}
