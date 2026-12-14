package tiome.denismedia.com

import tiome.denismedia.com.data.nativeDiscoveryFingerprint
import tiome.denismedia.com.data.nativeValidGps

/** A successful, exhausted page is different from an empty cache or a failed request. */
internal fun nativeShouldOfferWorldwideDiscovery(state: NativeAppState): Boolean {
    val profile = state.profile ?: return false
    val scope = nativeDiscoveryFingerprint(profile)
    return profile.id.isNotBlank() && nativeValidGps(profile.location) && !profile.globalDiscoveryEnabled &&
        state.root == NativeRoot.Home && state.tab == NativeTab.Discover &&
        state.overlay == NativeOverlay.None && state.activeCall == null && state.newMatchProfile == null &&
        state.contentShareRef == null && state.discovery.isEmpty() && state.discoveryExhaustedFor == scope &&
        state.worldwidePromptDismissedFor != scope && !state.isLoading && !state.isRefreshing &&
        !state.isSending && !state.discoverySettingsSaving && !state.discoveryFilterRefreshing && state.error == null
}

/** Reuse the reviewed question in every catalogue, including its native digit script. */
internal fun nativeWorldwidePromptText(localizedQuestion: String, maxDistance: Int): String {
    val number = Regex("\\p{Nd}+").find(localizedQuestion) ?: return localizedQuestion
    if (number.value.map { Character.digit(it, 10) }.joinToString("") != "100") return localizedQuestion
    val zero = number.value.first().code - 1
    val distance = maxDistance.coerceIn(1, 100).toString().map { (zero + it.digitToInt()).toChar() }.joinToString("")
    return localizedQuestion.replaceRange(number.range, distance)
}
