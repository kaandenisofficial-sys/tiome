package tiome.denismedia.com.data

const val NATIVE_DISCOVERY_DECK_SIZE = 10

fun nativeValidGps(point: NativeLocation?): Boolean = point != null && point.lat.isFinite() && point.lng.isFinite() &&
    point.lat in -90.0..90.0 && point.lng in -180.0..180.0

/** Keep full sensor precision; a changed accuracy/timestamp alone is not a moved user. */
fun nativeSameGps(first: NativeLocation?, second: NativeLocation?): Boolean = nativeValidGps(first) && nativeValidGps(second) &&
    first!!.lat == second!!.lat && first.lng == second.lng

fun nativeDiscoveryFingerprint(profile: NativeProfile): String = listOf(profile.id, profile.location?.lat, profile.location?.lng,
    profile.gender, profile.interestedIn, profile.maxDistance, profile.globalDiscoveryEnabled,
    profile.passportEnabled, profile.passportCountryCode).joinToString("|")

fun nativeDiscoveryMissing(size: Int): Int = (NATIVE_DISCOVERY_DECK_SIZE - size).coerceIn(0, NATIVE_DISCOVERY_DECK_SIZE)

private fun nativeDiscoveryGender(value: String): String = when (value.trim().lowercase(java.util.Locale.forLanguageTag("tr-TR"))) {
    "kadın", "kadin", "female", "woman", "women" -> "female"
    "erkek", "male", "man", "men" -> "male"
    else -> ""
}

private fun nativeDiscoveryAccepts(preference: String, gender: String): Boolean =
    nativeDiscoveryGender(preference).let { it.isBlank() || it == nativeDiscoveryGender(gender) }

/** Keep only already-downloaded cards compatible with newly applied settings. */
fun nativeDiscoveryCardAllowed(viewer: NativeProfile, card: NativeProfile): Boolean =
    card.id != viewer.id && !card.isDiscoveryHidden &&
        nativeDiscoveryAccepts(viewer.interestedIn, card.gender) && nativeDiscoveryAccepts(card.interestedIn, viewer.gender) &&
        (viewer.globalDiscoveryEnabled || (card.distanceKm?.let { it <= viewer.maxDistance.toDouble() } == true))
