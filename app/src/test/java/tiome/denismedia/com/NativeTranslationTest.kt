package tiome.denismedia.com

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import tiome.denismedia.com.data.NativeApiException
import tiome.denismedia.com.data.NativeChatMessage

class NativeTranslationTest {
    private fun message(id: String = "m1", text: String = "Hello") = NativeChatMessage(id, "me_peer", "peer", "me", "Peer", "", text, "text", "", "", "", 1L, false,
        deleted = false, recalled = false, replyToText = "", replyToSender = "", reactions = emptyMap())
    private class Store : NativeTranslationStore {
        val cache = mutableMapOf<String, NativeMessageTranslation>()
        val choices = mutableMapOf<String, NativeTranslationSettings>()
        override fun settings(uid: String) = choices[uid] ?: NativeTranslationSettings()
        override fun saveSettings(uid: String, settings: NativeTranslationSettings) { choices[uid] = settings }
        override fun read(uid: String, key: String) = cache["$uid/$key"]
        override fun write(uid: String, key: String, value: NativeMessageTranslation) { cache["$uid/$key"] = value }
        override fun removeAccount(uid: String) { choices.remove(uid); cache.keys.filter { it.startsWith("$uid/") }.forEach(cache::remove) }
    }
    private val enabled = NativeTranslationSettings(enabled = true)
    private fun output(m: NativeChatMessage, target: String = "tr-TR") = NativeMessageTranslation(m.id, nativeTranslationHash(m.text), "en", target, "Merhaba")
    @Test fun defaultIsOff() { assertFalse(NativeTranslationSettings().enabled) }
    @Test fun hashMatchesServerUtf8() { assertEquals("185f8db32271fe25f561a6fc938b2e264306ec304eda518007d1764826381969", nativeTranslationHash("Hello")) }
    @Test fun onlyIncomingPlainText() {
        val m = message(); assertTrue(nativeTranslationEligible(m, "me"))
        listOf(m.copy(senderId = "me"), m.copy(receiverId = "other"), m.copy(type = "voice"), m.copy(type = "image"), m.copy(type = "video"), m.copy(deleted = true), m.copy(recalled = true), m.copy(deletedFor = listOf("me")), m.copy(systemEvent = "call"), m.copy(callId = "c"), m.copy(text = " "), m.copy(text = "x".repeat(2001))).forEach { assertFalse(nativeTranslationEligible(it, "me")) }
    }
    @Test fun cacheSeparatesAccountsLanguagesEdits() {
        val m = message(); val key = nativeTranslationKey("me", m, "tr-TR")
        assertNotEquals(key, nativeTranslationKey("other", m, "tr-TR")); assertNotEquals(key, nativeTranslationKey("me", m, "en-US")); assertNotEquals(key, nativeTranslationKey("me", m.copy(text = "Hi"), "tr-TR"))
    }
    @Test fun hebrewLegacyTag() { assertEquals("he", nativeTranslationLanguage("iw-IL")) }
    @Test fun disabledAndNonpremiumNeverSend() = runBlocking {
        var calls = 0; val m = message(); val c = NativeTranslationController(Store(), { _, _ -> calls++; output(m) }, { "en" })
        c.loadVisible("me", false, "tr-TR", listOf(m), enabled)
        c.loadVisible("me", true, "tr-TR", listOf(m), NativeTranslationSettings())
        assertEquals(0, calls)
    }
    @Test fun sameLanguageDetectedOnDeviceWithoutRequest() = runBlocking {
        var calls = 0; val m = message(); val c = NativeTranslationController(Store(), { _, _ -> calls++; output(m) }, { "en" })
        c.loadVisible("me", true, "en-US", listOf(m), enabled)
        assertEquals(0, calls); assertTrue(c.translations.value.values.single().sameLanguage)
    }
    @Test fun incomingTranslationCachedAcrossControllerRecreation() = runBlocking {
        var calls = 0; val m = message(); val store = Store()
        val backend: suspend (String, String) -> NativeMessageTranslation = { _, _ -> calls++; output(m) }
        val c = NativeTranslationController(store, backend, { "en" }); c.loadVisible("me", true, "tr-TR", listOf(m), enabled)
        c.loadVisible("me", true, "tr-TR", listOf(m), enabled)
        NativeTranslationController(store, backend, { "en" }).loadVisible("me", true, "tr-TR", listOf(m), enabled)
        assertEquals(1, calls)
    }
    @Test fun editsInvalidateCachedTranslation() = runBlocking {
        var calls = 0; var m = message(); val c = NativeTranslationController(Store(), { _, _ -> calls++; output(m) }, { "en" })
        c.loadVisible("me", true, "tr-TR", listOf(m), enabled); m = m.copy(text = "Good morning")
        c.loadVisible("me", true, "tr-TR", listOf(m), enabled); assertEquals(2, calls)
    }
    @Test fun staleServerHashNeverDisplayed() = runBlocking {
        val c = NativeTranslationController(Store(), { _, _ -> output(message()).copy(sourceHash = "stale") }, { "en" })
        c.loadVisible("me", true, "tr-TR", listOf(message()), enabled); assertTrue(c.translations.value.isEmpty())
    }
    @Test fun quotaFailureKeepsOriginalAndBacksOff() = runBlocking {
        var calls = 0; val c = NativeTranslationController(Store(), { _, _ -> calls++; throw NativeApiException(429, "translation_busy") }, { "en" })
        c.loadVisible("me", true, "tr-TR", listOf(message(), message("m2")), enabled)
        c.loadVisible("me", true, "tr-TR", listOf(message()), enabled)
        assertEquals(1, calls); assertEquals("translation_busy", c.error.value); assertTrue(c.translations.value.isEmpty())
    }
    @Test fun onlySuppliedVisibleRowsSent() = runBlocking {
        val seen = mutableListOf<String>(); val m = message("visible"); val c = NativeTranslationController(Store(), { id, _ -> seen += id; output(m) }, { "en" })
        c.loadVisible("me", true, "tr-TR", listOf(m), enabled); assertEquals(listOf("visible"), seen)
    }
    @Test fun accountSettingsIndependent() { val store = Store(); store.saveSettings("me", enabled); assertFalse(store.settings("other").enabled); store.removeAccount("me"); assertFalse(store.settings("me").enabled) }
    @Test fun cancellationDoesNotPublish() = runBlocking {
        val c = NativeTranslationController(Store(), { _, _ -> delay(10000); output(message()) }, { "en" })
        val job = launch { c.loadVisible("me", true, "tr-TR", listOf(message()), enabled) }; delay(350); job.cancelAndJoin(); assertTrue(c.translations.value.isEmpty())
    }
}
