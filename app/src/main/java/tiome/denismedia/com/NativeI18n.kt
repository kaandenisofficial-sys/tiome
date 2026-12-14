package tiome.denismedia.com

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.text.Normalizer

data class NativeLanguageOption(val tag: String, val label: String)

private val nativeUiWhitespace = Regex("\\s+")
internal fun nativeTranslationKey(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT).replace("i\u0307", "i").replace('ı', 'i').replace('’', '\'')
    .replace(nativeUiWhitespace, " ").trim()

internal class NativeTranslationCatalog(private val values: Map<String, String>) {
    private val normalized = values.entries.associate { nativeTranslationKey(it.key) to it.value }
    private val reverse by lazy { values.entries.associate { nativeTranslationKey(it.value) to it.key } }
    operator fun get(key: String): String? = values[key] ?: normalized[nativeTranslationKey(key)]
    fun sourceFor(value: String): String? = reverse[nativeTranslationKey(value)]
}

object NativeI18n {
    /**
     * Native UI labels reuse the already-reviewed 1.8.93 catalogue wording.
     * Keeping aliases here prevents tiny casing/wording differences in Compose
     * from falling back to Turkish after the user changes the app language.
     */
    private val catalogueAliases = mapOf(
        "Gördün" to "Görüldü",
        "Geçmişi Sil" to "Sohbeti Temizle",
        "Gönderimi Herkesten Sil" to "Gönderimi Geri Al (Geri Al)",
        "Aramayı Bitir" to "Aramayı bitir",
        "Çevrim Dışı" to "Çevrim dışı",
        "Çevrim İçi" to "Çevrim içi",
        "Doğrulama tamamlandı" to "Yüz eşleşmesi, sağ-sol canlılık kontrolü tamamlandı. Ana profil fotoğrafın sabitlendi.",
        "Durdur" to "Ses kaydını durdur",
        "En az 18 yaşında olmalısın." to "Tiome kullanmak için en az 18 yaşında olmalısın.",
        "Eşleşme gerçekleşti" to "Yeni Eşleşme!",
        "Fotoğraf Ekle" to "Fotoğraf Seç",
        "Fotoğrafı kaldır" to "Fotoğrafı Kaldır",
        "GEÇ" to "Geç",
        "Gönder" to "Mesaj Gönder",
        "Görüşme devam ediyor" to "Sesli görüşme devam ediyor",
        "Hikaye oluştur" to "HİKAYE OLUŞTUR",
        "Hikayeyi Kaydet" to "Kaydet",
        "Şikayet kaydedildi." to "Şikayet kaydedildi",
        "Hikayeler" to "Hikayeler ve Eşleşmeler",
        "Hoparlör" to "Hoparlörü aç",
        "Kaldır" to "Fotoğrafı Kaldır",
        "Kamera" to "Kamerayı aç",
        "Kabul Et" to "Kabul et",
        "Kamerayı değiştir" to "Ön kameraya geç",
        "Kaydı Durdur" to "Ses kaydını durdur",
        "Kullanıcı adı ara" to "@kullanıcı adı ara",
        "Mesaj" to "Mesajlar",
        "Mikrofon" to "Mikrofonu aç",
        "Profil bilgilerini ve fotoğraflarını yönet" to "Profilin daha gerçek ve anlaşılır görünsün. Bu bilgiler eşleşme kalitesini artırır.",
        "Profili aç" to "Profil detaylarını aç",
        "Reddet" to "İptal",
        "Sohbetlerin burada görünecek." to "Henüz bir eşleşmeniz veya açık sohbetiniz bulunmuyor.",
        "Sonraki" to "Sonraki görüntülü eşleşmeye geç",
        "Video" to "Yeni video",
        "Yeni fotoğraf" to "Yeni bir fotoğraf gönderildi.",
        "Veri Yükleniyor" to "Hazırlanıyor",
        "Mevcut hesap bilgilerin güvenli şekilde hazırlanıyor." to "Bilgilerin güvenli şekilde hazırlanıyor. Lütfen ekranda kal.",
    )
    private val normalizedAliases = catalogueAliases.mapKeys { nativeTranslationKey(it.key) }
    private val serverAliases = mapOf(
        "Sign in again" to "Yeniden giriş yap",
        "Feed could not be loaded. Please try again." to "Akış yüklenemedi. Lütfen tekrar dene.",
        "Content deleted" to "İçerik silindi",
        "Post changed. Refresh and try again." to "Gönderi değişti. Yenile ve tekrar dene.",
        "Post could not be shared" to "Gönderi paylaşılamadı",
        "Post could not be deleted" to "Gönderi silinemedi",
        "Add text or media" to "Metin veya medya ekle",
        "Text is too long" to "Metin çok uzun",
        "Complete your profile first" to "Önce profilini tamamla",
        "Media size exceeds limit" to "Medya boyutu sınırı aşıyor",
        "Invalid image" to "Geçersiz fotoğraf",
        "Unsupported media" to "Desteklenmeyen medya",
        "Video must be 15 seconds or shorter" to "Video en fazla 15 saniye olmalı",
        "Audio must be 30 seconds or shorter" to "Ses kaydı en fazla 30 saniye olmalı",
        "Media could not be opened" to "Medya açılamadı",
        "Not allowed" to "Bu işleme izin verilmiyor",
        "Only matched users can receive shares" to "Yalnızca eşleşen kullanıcılara gönderilebilir",
        "Story expired" to "Hikayenin süresi doldu",
        "Complete your Tiome profile first" to "Önce Tiome profilini tamamla.",
        "Complete your gender and age settings first" to "Önce cinsiyet ve yaş ayarlarını tamamla.",
        "Allow precise location to start nearby video matching" to "Yakındaki kişilerle eşleşmek için canlı konumunu açmalısın.",
        "Google session does not match the requested user" to "Google oturumu istenen kullanıcıyla eşleşmiyor.",
        "Stop and restart video matching to clear session history" to "Eşleşme geçmişini temizlemek için görüntülü eşleşmeyi durdurup yeniden başlat.",
    )

    val languages = listOf(
        NativeLanguageOption("system", "Sistem dili"),
        NativeLanguageOption("af", "Afrikaans"), NativeLanguageOption("sq", "Shqip"),
        NativeLanguageOption("am", "አማርኛ"), NativeLanguageOption("ar", "العربية"),
        NativeLanguageOption("hy-AM", "Հայերեն"), NativeLanguageOption("az-AZ", "Azərbaycanca"),
        NativeLanguageOption("bn-BD", "বাংলা"), NativeLanguageOption("eu-ES", "Euskara"),
        NativeLanguageOption("be", "Беларуская"), NativeLanguageOption("bg", "Български"),
        NativeLanguageOption("my-MM", "မြန်မာ"), NativeLanguageOption("ca", "Català"),
        NativeLanguageOption("zh-HK", "繁體中文（香港）"), NativeLanguageOption("zh-CN", "简体中文"),
        NativeLanguageOption("zh-TW", "繁體中文（台灣）"), NativeLanguageOption("hr", "Hrvatski"),
        NativeLanguageOption("cs-CZ", "Čeština"), NativeLanguageOption("da-DK", "Dansk"),
        NativeLanguageOption("nl-NL", "Nederlands"), NativeLanguageOption("en-AU", "English (Australia)"),
        NativeLanguageOption("en-CA", "English (Canada)"), NativeLanguageOption("en-US", "English (US)"),
        NativeLanguageOption("en-GB", "English (UK)"), NativeLanguageOption("en-IN", "English (India)"),
        NativeLanguageOption("en-SG", "English (Singapore)"), NativeLanguageOption("en-ZA", "English (South Africa)"),
        NativeLanguageOption("et", "Eesti"), NativeLanguageOption("fil", "Filipino"),
        NativeLanguageOption("fi-FI", "Suomi"), NativeLanguageOption("fr-CA", "Français (Canada)"),
        NativeLanguageOption("fr-FR", "Français (France)"), NativeLanguageOption("gl-ES", "Galego"),
        NativeLanguageOption("ka-GE", "ქართული"), NativeLanguageOption("de-DE", "Deutsch"),
        NativeLanguageOption("el-GR", "Ελληνικά"), NativeLanguageOption("gu", "ગુજરાતી"),
        NativeLanguageOption("iw-IL", "עברית"), NativeLanguageOption("hi-IN", "हिन्दी"),
        NativeLanguageOption("hu-HU", "Magyar"), NativeLanguageOption("is-IS", "Íslenska"),
        NativeLanguageOption("id", "Bahasa Indonesia"), NativeLanguageOption("it-IT", "Italiano"),
        NativeLanguageOption("ja-JP", "日本語"), NativeLanguageOption("kn-IN", "ಕನ್ನಡ"),
        NativeLanguageOption("kk", "Қазақша"), NativeLanguageOption("km-KH", "ខ្មែរ"),
        NativeLanguageOption("ko-KR", "한국어"), NativeLanguageOption("ky-KG", "Кыргызча"),
        NativeLanguageOption("lo-LA", "ລາວ"), NativeLanguageOption("lv", "Latviešu"),
        NativeLanguageOption("lt", "Lietuvių"), NativeLanguageOption("mk-MK", "Македонски"),
        NativeLanguageOption("ms-MY", "Bahasa Melayu (Malaysia)"), NativeLanguageOption("ms", "Bahasa Melayu"),
        NativeLanguageOption("ml-IN", "മലയാളം"), NativeLanguageOption("mr-IN", "मराठी"),
        NativeLanguageOption("mn-MN", "Монгол"), NativeLanguageOption("ne-NP", "नेपाली"),
        NativeLanguageOption("no-NO", "Norsk"), NativeLanguageOption("fa", "فارسی"),
        NativeLanguageOption("fa-AE", "فارسی (امارات)"), NativeLanguageOption("fa-AF", "فارسی (افغانستان)"),
        NativeLanguageOption("fa-IR", "فارسی (ایران)"), NativeLanguageOption("pl-PL", "Polski"),
        NativeLanguageOption("pt-BR", "Português (Brasil)"), NativeLanguageOption("pt-PT", "Português (Portugal)"),
        NativeLanguageOption("pa", "ਪੰਜਾਬੀ"), NativeLanguageOption("ro", "Română"),
        NativeLanguageOption("rm", "Rumantsch"), NativeLanguageOption("ru-RU", "Русский"),
        NativeLanguageOption("sr", "Српски"), NativeLanguageOption("si-LK", "සිංහල"),
        NativeLanguageOption("sk", "Slovenčina"), NativeLanguageOption("sl", "Slovenščina"),
        NativeLanguageOption("es-419", "Español (Latinoamérica)"), NativeLanguageOption("es-ES", "Español (España)"),
        NativeLanguageOption("es-US", "Español (Estados Unidos)"), NativeLanguageOption("sw", "Kiswahili"),
        NativeLanguageOption("sv-SE", "Svenska"), NativeLanguageOption("ta-IN", "தமிழ்"),
        NativeLanguageOption("te-IN", "తెలుగు"), NativeLanguageOption("th", "ไทย"),
        NativeLanguageOption("tr-TR", "Türkçe"), NativeLanguageOption("uk", "Українська"),
        NativeLanguageOption("ur", "اردو"), NativeLanguageOption("vi", "Tiếng Việt"),
    )

    private val gson = Gson()
    private val catalogs = ConcurrentHashMap<String, NativeTranslationCatalog>()

    fun resolvedTag(tag: String): String {
        if (tag != "system") return normalizeSupported(tag)
        return normalizeSupported(Locale.getDefault().toLanguageTag())
    }

    fun isRtl(tag: String): Boolean = resolvedTag(tag).let {
        it == "ar" || it == "iw-IL" || it.startsWith("fa") || it == "ur"
    }

    fun text(context: Context, languageTag: String, value: String): String {
        val tag = resolvedTag(languageTag)
        if (value.isBlank()) return value
        if (tag == "tr-TR") return catalogs.getOrPut(tag) { loadCatalog(context, tag) }[value] ?: serverAliases[value] ?: value
        val catalog = catalogs.getOrPut(tag) { loadCatalog(context, tag) }
        val english = catalogs.getOrPut("en-US") { loadCatalog(context, "en-US") }
        return translateCatalog(value, catalog, english)
    }

    internal fun translateCatalog(value: String, catalog: NativeTranslationCatalog, english: NativeTranslationCatalog): String {
        // New endpoint copy has its own translated key; do not force it through an alias first.
        catalog[value]?.let { return it }
        val source = serverAliases[value] ?: value
        if (value == "Kilitli") catalog["🔒 Kilitli"]?.let { return it.replace("🔒", "").trim() }
        catalog[source]?.let { return it }

        if (value == "24 saat") {
            catalog["{{count}} saat"]?.let { return it.replace("{{count}}", "24") }
        }

        normalizedAliases[nativeTranslationKey(source)]?.let { sourceKey ->
            catalog[sourceKey]?.let { return it }
        }
        // Known English backend/UI copy must also follow the selected language.
        // This is used only for UI strings; names, bios and chat text never pass here.
        english.sourceFor(source)?.let { key -> catalog[key]?.let { return it } }
        return english[source] ?: value
    }

    private fun loadCatalog(context: Context, tag: String): NativeTranslationCatalog {
        val assetTag = if (tag.startsWith("en-")) "en-US" else tag
        return NativeTranslationCatalog(runCatching {
            context.assets.open("i18n/$assetTag.json").bufferedReader(Charsets.UTF_8).use { reader ->
                gson.fromJson<Map<String, String>>(reader, object : TypeToken<Map<String, String>>() {}.type).orEmpty()
            }
        }.getOrDefault(emptyMap()))
    }

    private fun normalizeSupported(raw: String): String {
        val normalized = raw.replace('_', '-')
        languages.firstOrNull { it.tag.equals(normalized, ignoreCase = true) }?.let { return it.tag }
        val base = normalized.substringBefore('-').lowercase(Locale.ROOT)
        return when (base) {
            "tr" -> "tr-TR"
            "en" -> if (normalized.equals("en-GB", true)) "en-GB" else "en-US"
            "es" -> if (normalized.equals("es-ES", true)) "es-ES" else "es-419"
            "fr" -> if (normalized.equals("fr-CA", true)) "fr-CA" else "fr-FR"
            "pt" -> if (normalized.equals("pt-PT", true)) "pt-PT" else "pt-BR"
            "zh" -> if (normalized.equals("zh-CN", true) || normalized.equals("zh-SG", true)) "zh-CN" else "zh-TW"
            "he" -> "iw-IL"
            "in" -> "id"
            "tl" -> "fil"
            else -> languages.firstOrNull { it.tag.substringBefore('-').equals(base, true) }?.tag ?: "en-US"
        }
    }
}
