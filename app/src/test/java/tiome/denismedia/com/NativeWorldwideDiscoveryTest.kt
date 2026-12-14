package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test
import tiome.denismedia.com.data.NativeLocation
import tiome.denismedia.com.data.NativeProfile
import tiome.denismedia.com.data.nativeDiscoveryFingerprint
import tiome.denismedia.com.data.fromJson
import com.google.gson.JsonParser

class NativeWorldwideDiscoveryTest {
    private val viewer = NativeProfile.fromJson(JsonParser.parseString("""{"id":"viewer"}""").asJsonObject).copy(gender = "Erkek", interestedIn = "Kadın",
        maxDistance = 25, globalDiscoveryEnabled = false, location = NativeLocation(41.0, 29.0))
    private fun empty() = NativeAppState(root = NativeRoot.Home, profile = viewer,
        discoveryExhaustedFor = nativeDiscoveryFingerprint(viewer))

    @Test fun successfulExhaustedNearbyResultsOfferWorldwide() {
        assertTrue(nativeShouldOfferWorldwideDiscovery(empty()))
    }
    @Test fun questionUsesSelectedDistanceInEveryExistingDigitScript() {
        for ((hundred, twentyFive) in listOf("100" to "25", "১০০" to "২৫", "១០០" to "២៥", "၁၀၀" to "၂၅")) {
            assertEquals("$twentyFive km?", nativeWorldwidePromptText("$hundred km?", 25))
        }
        assertEquals("Question?", nativeWorldwidePromptText("Question?", 25))
    }
    @Test fun emptyCacheIsNotAnExhaustedSearch() {
        assertFalse(nativeShouldOfferWorldwideDiscovery(empty().copy(discoveryExhaustedFor = null)))
        assertFalse(nativeShouldOfferWorldwideDiscovery(empty().copy(discovery = listOf(viewer.copy(id = "peer")))))
    }
    @Test fun loadingRefillOrFailedRequestsNeverOfferWorldwide() {
        for (state in listOf(empty().copy(isLoading = true), empty().copy(isRefreshing = true),
            empty().copy(isSending = true), empty().copy(discoverySettingsSaving = true),
            empty().copy(discoveryFilterRefreshing = true), empty().copy(error = "network unavailable"))) {
            assertFalse(nativeShouldOfferWorldwideDiscovery(state))
        }
    }
    @Test fun worldwideModeAndMissingGpsDoNotOfferAgain() {
        assertFalse(nativeShouldOfferWorldwideDiscovery(empty().copy(profile = viewer.copy(globalDiscoveryEnabled = true))))
        assertFalse(nativeShouldOfferWorldwideDiscovery(empty().copy(profile = viewer.copy(location = null))))
    }
    @Test fun oldAccountOrGpsOrPreferenceResultsAreNotReusable() {
        for (profile in listOf(viewer.copy(id = "other"), viewer.copy(location = NativeLocation(40.0, 29.0)),
            viewer.copy(interestedIn = "Her İkisi"), viewer.copy(maxDistance = 50))) {
            assertFalse(nativeShouldOfferWorldwideDiscovery(empty().copy(profile = profile)))
        }
    }
    @Test fun dismissedPromptStaysDismissedAcrossTabChangesAndRetries() {
        val dismissed = empty().copy(worldwidePromptDismissedFor = nativeDiscoveryFingerprint(viewer))
        assertFalse(nativeShouldOfferWorldwideDiscovery(dismissed))
        assertFalse(nativeShouldOfferWorldwideDiscovery(dismissed.copy(tab = NativeTab.Chats).copy(tab = NativeTab.Discover)))
        val changed = viewer.copy(maxDistance = 50)
        assertTrue(nativeShouldOfferWorldwideDiscovery(dismissed.copy(profile = changed,
            discoveryExhaustedFor = nativeDiscoveryFingerprint(changed))))
    }
    @Test fun onlyUncoveredDiscoverPageCanPresentThePrompt() {
        assertFalse(nativeShouldOfferWorldwideDiscovery(empty().copy(root = NativeRoot.Login)))
        assertFalse(nativeShouldOfferWorldwideDiscovery(empty().copy(tab = NativeTab.Chats)))
        assertFalse(nativeShouldOfferWorldwideDiscovery(empty().copy(overlay = NativeOverlay.Chat)))
        assertFalse(nativeShouldOfferWorldwideDiscovery(empty().copy(newMatchProfile = viewer.copy(id = "peer"))))
        assertFalse(nativeShouldOfferWorldwideDiscovery(empty().copy(activeCall = NativeCallUiState(
            "call", "peer", "Peer", "", "voice", "ringing", incoming = true))))
    }
}
