package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test

class NativeI18nTest {
    private val english = NativeTranslationCatalog(mapOf("Hesabı Etkinleştir" to "Activate Account",
        "Görüntülü Arama Geçmişi" to "Video Call History", "İptal" to "Cancel", "Görüldü" to "Seen",
        "{{name}} adlı kişiye gönder" to "Send to {{name}}", "Önce Tiome profilini tamamla." to "Complete your Tiome profile first."))
    @Test fun requestedLabelsAndCapitalizationVariantsTranslate() {
        assertEquals("Activate Account", NativeI18n.translateCatalog("Hesabı Etkinleştir", english, english))
        assertEquals("Video Call History", NativeI18n.translateCatalog("GÖRÜNTÜLÜ ARAMA GEÇMİŞİ", english, english))
        assertEquals("Cancel", NativeI18n.translateCatalog("İPTAL", english, english))
        assertEquals("Seen", NativeI18n.translateCatalog("Gördün", english, english))
    }
    @Test fun englishBackendLabelsUseSelectedLanguageInsteadOfStayingEnglish() {
        val german = NativeTranslationCatalog(mapOf("Hesabı Etkinleştir" to "Konto aktivieren",
            "Görüntülü Arama Geçmişi" to "Videoanrufverlauf", "Önce Tiome profilini tamamla." to "Vervollständige zuerst dein Tiome-Profil."))
        assertEquals("Konto aktivieren", NativeI18n.translateCatalog("Activate Account", german, english))
        assertEquals("Videoanrufverlauf", NativeI18n.translateCatalog("Video Call History", german, english))
        assertEquals("Vervollständige zuerst dein Tiome-Profil.", NativeI18n.translateCatalog("Complete your Tiome profile first", german, english))
    }
    @Test fun switchingLanguageDoesNotUseThePreviousCatalog() {
        val french = NativeTranslationCatalog(mapOf("Hesabı Etkinleştir" to "Activer le compte"))
        assertEquals("Activate Account", NativeI18n.translateCatalog("Hesabı Etkinleştir", english, english))
        assertEquals("Activer le compte", NativeI18n.translateCatalog("Hesabı Etkinleştir", french, english))
        assertEquals("Activate Account", NativeI18n.translateCatalog("Hesabı Etkinleştir", english, english))
    }
    @Test fun substitutionsAndUnrecognizedUserContentRemainIntact() {
        assertEquals("Send to {{name}}", NativeI18n.translateCatalog("{{name}} adlı kişiye gönder", english, english))
        assertEquals("William's text ❤️", NativeI18n.translateCatalog("William's text ❤️", english, english))
    }
    @Test fun supportedLocalesAndRtlResolveWithoutChangingPreferenceTags() {
        assertEquals("en-US", NativeI18n.resolvedTag("en-US"))
        assertEquals("en-GB", NativeI18n.resolvedTag("en-GB"))
        assertEquals("iw-IL", NativeI18n.resolvedTag("he"))
        assertTrue(NativeI18n.isRtl("ar")); assertFalse(NativeI18n.isRtl("en-US"))
    }
}
