package tiome.denismedia.com.data

import com.google.gson.JsonParser
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import tiome.denismedia.com.NativeI18n
import tiome.denismedia.com.NativeTranslationCatalog

class NativeMessageNoticeTest {
    private fun message(text: String = "hello") = NativeChatMessage(
        "m1", "me_peer", "peer", "me", "Deniz", "", text, "text", "", "", "", 1_790_600_000_000L,
        read = true, deleted = false, recalled = false, replyToText = "", replyToSender = "", reactions = emptyMap(),
    )
    private fun call(status: String = "ended", text: String = "Görüntülü arama • Arama sonlandı • 1:03") =
        message(text).copy(type = "system", systemEvent = "call_history", callId = "call-1", callType = "video", callStatus = status)

    @Test fun structuredCallUsesMetadataNotTheStoredTurkishSentence() {
        val notice = nativeMessageNotice(call(text = "old backend text"))!!
        assertEquals("{{callType}} • Arama sonlandı", notice.textKey)
        assertEquals("Görüntülü arama", notice.callTypeKey)
        assertEquals("", notice.duration)
    }
    @Test fun allProductionCallStatesHaveTranslatedTemplates() {
        for (status in listOf("ringing", "accepted", "connected", "rejected", "no_answer", "ended")) {
            assertTrue(nativeMessageNotice(call(status))!!.textKey.contains("{{callType}}"))
        }
    }
    @Test fun existingCallDurationIsPreserved() {
        val notice = nativeMessageNotice(call())!!
        assertEquals("1:03", notice.duration)
        assertEquals("Video call • Call ended · 1:03", notice.format("{{callType}} • Call ended", "Video call"))
    }
    @Test fun epochDurationFromMissingConnectedTimeIsNotShown() {
        assertEquals("", nativeMessageNotice(call(text = "Sesli arama • Arama sonlandı • 29846087:56"))!!.duration)
        assertEquals("", nativeMessageNotice(call(text = "Sesli arama • Arama sonlandı • 999999999999999999999:56"))!!.duration)
    }
    @Test fun malformedOrZeroDurationIsNotShown() {
        for (clock in listOf("0:00", "1:99", "-2:05", "1:3", "text")) {
            assertEquals(clock, "", nativeMessageNotice(call(text = "Görüntülü arama • Arama sonlandı • $clock"))!!.duration)
        }
    }
    @Test fun nonEndedCallsNeverGetAnOldDuration() {
        assertEquals("", nativeMessageNotice(call(status = "ringing"))!!.duration)
    }
    @Test fun oldSystemRecordsWithoutMetadataStillLocalize() {
        val old = message("Sesli arama • Arama sonlandı • 0:43").copy(type = "system")
        val notice = nativeMessageNotice(old)!!
        assertEquals("Sesli arama", notice.callTypeKey)
        assertEquals("{{callType}} • Arama sonlandı", notice.textKey)
        assertEquals("0:43", notice.duration)
    }
    @Test fun oldMissedEnglishAndTurkishSystemRecordsStillLocalize() {
        val missed = nativeMessageNotice(message("Cevapsız görüntülü arama • Aramayı kaçırdın").copy(type = "system"))!!
        assertEquals("Görüntülü arama", missed.callTypeKey)
        assertEquals("Cevapsız {{callType}} • Aramayı kaçırdın", missed.textKey)
        assertEquals("0:43", nativeMessageNotice(message("Voice call • Call ended • 0:43").copy(type = "system"))!!.duration)
    }
    @Test fun userTextIncludingCallOrDeletionWordsIsNeverTranslatedOrCentered() {
        for (text in listOf("Görüntülü arama • Arama sonlandı • 1:03", "Content deleted", "İçerik silindi", "Arama sonlandı")) {
            assertNull(nativeMessageNotice(message(text)))
        }
    }
    @Test fun allDeletedMediaBecomeTheSameNoticeWithoutTheOldText() {
        for (type in listOf("text", "image", "video", "voice")) {
            val original = message("private old content").copy(type = type, mediaUrl = "file:///private-data", reactions = mapOf("me" to "❤️"))
            for (removed in listOf(original.copy(recalled = true), original.copy(deleted = true), original.copy(mediaExpired = true))) {
                assertEquals(NativeMessageNotice("İçerik silindi"), nativeMessageNotice(removed))
            }
        }
    }
    @Test fun privateDeleteStillHidesOnlyForTheDeletingUser() {
        val original = message().copy(deletedFor = listOf("me"))
        assertNull(nativeMessageNotice(original))
        assertEquals(listOf("me"), original.deletedFor)
    }
    @Test fun clearedHistoryUsesAnExistingLocalizedLabel() {
        assertEquals("Sohbet geçmişi başarıyla temizlendi.", nativeMessageNotice(message().copy(type = "system", systemEvent = "chat_cleared"))!!.textKey)
    }
    @Test fun unknownStatusDoesNotLeakRawBackendTokens() {
        val notice = nativeMessageNotice(call("unknown_backend_status"))!!
        assertEquals("Görüntülü arama", notice.textKey)
        assertEquals("", notice.callTypeKey)
    }
    @Test fun noticesAreNotOrdinaryReadReceiptPreviews() {
        assertFalse(nativeChatViewedByMe(call(), "me"))
        assertFalse(nativeChatViewedByMe(message().copy(recalled = true), "me"))
        assertFalse(nativeChatViewedByMe(message().copy(mediaExpired = true), "me"))
        assertTrue(nativeChatViewedByMe(message(), "me"))
    }
    @Test fun cachedStructuredRecordsRetainTheirMeaning() {
        val original = call()
        assertEquals(nativeMessageNotice(original), nativeMessageNotice(NativeChatMessage.fromJson(com.google.gson.Gson().toJsonTree(original).asJsonObject)))
    }
    @Test fun everyShippedLanguageHasTheSystemKeysAndPreservesTheCallPlaceholder() {
        val dir = File("src/main/assets/i18n").takeIf { it.isDirectory } ?: File("app/src/main/assets/i18n")
        fun catalog(file: File) = JsonParser.parseString(file.readText()).asJsonObject.entrySet().associate { it.key to it.value.asString }
        val english = NativeTranslationCatalog(catalog(File(dir, "en-US.json")))
        val files = dir.listFiles()!!.filter { it.extension == "json" && it.name != "catalog.json" }
        assertEquals(79, files.size)
        val messages = listOf("ringing", "accepted", "connected", "rejected", "no_answer", "ended").map { call(it) } +
            message().copy(recalled = true) + message().copy(type = "system", systemEvent = "chat_cleared")
        for (file in files) {
            val values = catalog(file)
            val selected = NativeTranslationCatalog(values)
            for (record in messages) {
                val notice = nativeMessageNotice(record)!!
                assertTrue("${file.name}: ${notice.textKey}", values.containsKey(notice.textKey))
                if (notice.callTypeKey.isNotBlank()) assertTrue(values.containsKey(notice.callTypeKey))
                val text = notice.format(NativeI18n.translateCatalog(notice.textKey, selected, english),
                    if (notice.callTypeKey.isBlank()) "" else NativeI18n.translateCatalog(notice.callTypeKey, selected, english))
                assertTrue(text.isNotBlank())
                assertFalse("${file.name}: $text", text.contains("{{callType}}"))
            }
        }
    }
}
