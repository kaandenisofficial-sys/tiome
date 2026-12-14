package tiome.denismedia.com

import android.content.Context
import com.google.gson.Gson
import com.google.mlkit.nl.languageid.LanguageIdentification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import tiome.denismedia.com.data.NativeApiException
import tiome.denismedia.com.data.NativeChatMessage
import java.security.MessageDigest

enum class NativeTranslationDisplay { TranslationFirst, OriginalFirst }
data class NativeTranslationSettings(
    val enabled: Boolean = false,
    val display: NativeTranslationDisplay = NativeTranslationDisplay.TranslationFirst,
    val showSecondary: Boolean = false,
)
data class NativeMessageTranslation(
    val messageId: String, val sourceHash: String, val sourceLanguage: String,
    val targetLanguage: String, val translatedText: String, val sameLanguage: Boolean = false,
)
fun nativeTranslationHash(text: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
    val hex = "0123456789abcdef"
    return buildString(64) { bytes.forEach { b -> val v = b.toInt() and 255; append(hex[v ushr 4]); append(hex[v and 15]) } }
}
fun nativeTranslationLanguage(tag: String): String = tag.substringBefore('-').lowercase().let { if (it == "iw") "he" else it }
fun nativeTranslationEligible(message: NativeChatMessage, uid: String): Boolean =
    uid.isNotBlank() && message.receiverId == uid && message.senderId != uid &&
        message.type == "text" && message.text.isNotBlank() && message.text.length <= 2000 &&
        !message.deleted && !message.recalled && uid !in message.deletedFor &&
        message.systemEvent.isBlank() && message.callId.isBlank() && message.sharedContentId.isBlank()
fun nativeTranslationKey(uid: String, message: NativeChatMessage, target: String): String =
    nativeTranslationHash("$uid|${message.id}|$target|${nativeTranslationHash(message.text)}")

/** Private, account-scoped, bounded cache. Original message text is not duplicated. */
interface NativeTranslationStore {
    fun settings(uid: String): NativeTranslationSettings
    fun saveSettings(uid: String, settings: NativeTranslationSettings)
    fun read(uid: String, key: String): NativeMessageTranslation?
    fun write(uid: String, key: String, value: NativeMessageTranslation)
    fun removeAccount(uid: String)
}
class NativeTranslationStorage(context: Context) : NativeTranslationStore {
    private val prefs = context.applicationContext.getSharedPreferences("tiome-private-translation", Context.MODE_PRIVATE)
    private val gson = Gson()
    private fun account(uid: String) = nativeTranslationHash(uid)
    override fun settings(uid: String): NativeTranslationSettings = runCatching {
        gson.fromJson(prefs.getString("settings-${account(uid)}", null), NativeTranslationSettings::class.java)
    }.getOrNull() ?: NativeTranslationSettings()
    override fun saveSettings(uid: String, settings: NativeTranslationSettings) {
        prefs.edit().putString("settings-${account(uid)}", gson.toJson(settings)).apply()
    }
    @Synchronized override fun read(uid: String, key: String): NativeMessageTranslation? = runCatching {
        gson.fromJson(prefs.getString("cache-${account(uid)}-$key", null), NativeMessageTranslation::class.java)
    }.getOrNull()
    @Synchronized override fun write(uid: String, key: String, value: NativeMessageTranslation) {
        val prefix = "cache-${account(uid)}-"
        val old = prefs.getString("order-${account(uid)}", "").orEmpty().split(',').filter { it.isNotBlank() && it != key }
        val next = (old + key).takeLast(250)
        val editor = prefs.edit()
        (old - next.toSet()).forEach { editor.remove(prefix + it) }
        editor.putString(prefix + key, gson.toJson(value)).putString("order-${account(uid)}", next.joinToString(",")).apply()
    }
    @Synchronized override fun removeAccount(uid: String) {
        val hash = account(uid)
        val editor = prefs.edit()
        prefs.all.keys.filter { it == "settings-$hash" || it == "order-$hash" || it.startsWith("cache-$hash-") }.forEach(editor::remove)
        editor.apply()
    }
}

class NativeTranslationController(
    private val storage: NativeTranslationStore,
    private var translate: suspend (String, String) -> NativeMessageTranslation,
    languageDetector: (suspend (String) -> String)? = null,
) {
    private val mutex = Mutex()
    private val languageIdentifierDelegate = lazy { LanguageIdentification.getClient() }
    private val languageIdentifier by languageIdentifierDelegate
    private var detectLanguage: suspend (String) -> String = languageDetector ?: { languageIdentifier.identifyLanguage(it).await() }
    private val values = MutableStateFlow<Map<String, NativeMessageTranslation>>(emptyMap())
    val translations = values.asStateFlow()
    private val changes = MutableStateFlow(0)
    val revision = changes.asStateFlow()
    private val status = MutableStateFlow("")
    val error = status.asStateFlow()
    private var backoffUntil = 0L
    private var backoffOwner = ""
    private val failed = mutableMapOf<String, Long>()
    fun settings(uid: String) = storage.settings(uid)
    fun saveSettings(uid: String, value: NativeTranslationSettings) { storage.saveSettings(uid, value); changes.value++ }
    fun removeAccount(uid: String) { storage.removeAccount(uid); values.value = emptyMap(); changes.value++ }
    fun clearSession() { values.value = emptyMap(); status.value = ""; failed.clear() }
    fun retry() { changes.value++ }
    fun close() { if (languageIdentifierDelegate.isInitialized()) languageIdentifier.close() }

    /** Called only while the chat is resumed. Cancellation cancels the underlying HTTP request. */
    suspend fun loadVisible(uid: String, premium: Boolean, target: String, messages: List<NativeChatMessage>, settings: NativeTranslationSettings) {
        if (!premium || !settings.enabled || uid.isBlank()) return
        delay(250) // Scrolling does not create a translation request per frame.
        mutex.withLock {
            status.value = if (backoffOwner == uid && backoffUntil > System.currentTimeMillis()) "translation_busy" else ""
            for (message in messages.filter { nativeTranslationEligible(it, uid) }.takeLast(12)) {
                val key = nativeTranslationKey(uid, message, target)
                if (values.value.containsKey(key)) continue
                val cached = withContext(Dispatchers.IO) { storage.read(uid, key) }
                if (cached != null && cached.sourceHash == nativeTranslationHash(message.text) && cached.targetLanguage == target) {
                    publish(key, cached); continue
                }
                if ((failed[key] ?: 0) > System.currentTimeMillis()) continue
                try {
                    val source = detectLanguage(message.text)
                    val result = if (source != "und" && nativeTranslationLanguage(source) == nativeTranslationLanguage(target)) {
                        NativeMessageTranslation(message.id, nativeTranslationHash(message.text), source, target, message.text, true)
                    } else {
                        if (backoffOwner == uid && backoffUntil > System.currentTimeMillis()) { status.value = "translation_busy"; break }
                        translate(message.id, target)
                    }
                    if (result.messageId != message.id || result.sourceHash != nativeTranslationHash(message.text) || result.targetLanguage != target) continue
                    publish(key, result)
                    withContext(Dispatchers.IO) { storage.write(uid, key, result) }
                    delay(150)
                } catch (error: CancellationException) { throw error }
                catch (error: Exception) {
                    val busy = (error as? NativeApiException)?.statusCode == 429
                    status.value = if (busy) "translation_busy" else "translation_unavailable"
                    val until = System.currentTimeMillis() + if (busy) 60_000L else 30_000L
                    failed[key] = until
                    if (failed.size > 250) failed.remove(failed.keys.first())
                    if (busy) { backoffOwner = uid; backoffUntil = until; break }
                }
            }
        }
    }
    private fun publish(key: String, value: NativeMessageTranslation) {
        values.value = (values.value + (key to value)).entries.toList().takeLast(250).associate { it.toPair() }
    }
}
