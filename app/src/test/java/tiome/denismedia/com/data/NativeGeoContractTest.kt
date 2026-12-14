package tiome.denismedia.com.data

import org.junit.Assert.*
import org.junit.Test

class NativeGeoContractTest {
    @Test fun canonicalPreciseGpsWinsOverLegacyAliasesWithoutMixingPairs() {
        fun profile(json: String) = NativeProfile.fromJson(com.google.gson.JsonParser.parseString(json).asJsonObject)
        val current = profile("""{"id":"owner","lat":40,"lng":28,"location":{"lat":41.012345678912,"lng":29.098765432198,"accuracyMeters":3,"measuredAt":123}}""")
        assertEquals(41.012345678912, current.location!!.lat, 0.0)
        assertEquals(29.098765432198, current.location.lng, 0.0)
        assertEquals(123L, current.location.measuredAt)
        assertNull(profile("""{"id":"owner","lat":40,"location":{"lng":29}}""").location)
        assertEquals(40.0, profile("""{"id":"owner","lat":40,"lng":28,"location":{"lat":91,"lng":29}}""").location!!.lat, 0.0)
    }
    @Test fun identicalCoordinatesDoNotRequireAnotherWrite() {
        val first = NativeLocation(41.012345678912, 29.098765432198, 4.0, 100)
        assertTrue(nativeSameGps(first, first.copy(accuracyMeters = 2.0, measuredAt = 200)))
        assertFalse(nativeSameGps(first, first.copy(lat = 41.012345678913)))
        assertFalse(nativeSameGps(first, null))
    }
    @Test fun invalidAndMissingCoordinatesNeverBecomeZeroLocation() {
        assertFalse(nativeValidGps(null))
        assertFalse(nativeValidGps(NativeLocation(Double.NaN, 29.0)))
        assertFalse(nativeValidGps(NativeLocation(91.0, 29.0)))
        assertTrue(nativeValidGps(NativeLocation(0.0, 0.0)))
    }
    @Test fun tenCardBufferHasExactlyOneMissingAfterConsumption() {
        assertEquals(10, nativeDiscoveryMissing(0))
        assertEquals(1, nativeDiscoveryMissing(9))
        assertEquals(0, nativeDiscoveryMissing(10))
        assertEquals(0, nativeDiscoveryMissing(11))
    }
    @Test fun filterChangeImmediatelyKeepsOnlyCompatibleCachedCards() {
        fun profile(json: String) = NativeProfile.fromJson(com.google.gson.JsonParser.parseString(json).asJsonObject)
        val viewer = profile("""{"id":"me","gender":"Erkek","interestedIn":"Kadın","maxDistance":100,"globalDiscoveryEnabled":false}""")
        val near = profile("""{"id":"near","gender":"Kadın","interestedIn":"Erkek","distanceKm":4.0}""")
        val far = profile("""{"id":"far","gender":"Kadın","interestedIn":"Erkek","distanceKm":180.0}""")
        val wrongGender = profile("""{"id":"wrong","gender":"Erkek","interestedIn":"Her İkisi","distanceKm":2.0}""")
        val rejectsViewer = profile("""{"id":"rejects","gender":"Kadın","interestedIn":"Kadın","distanceKm":2.0}""")
        assertTrue(nativeDiscoveryCardAllowed(viewer, near))
        assertFalse(nativeDiscoveryCardAllowed(viewer, far))
        assertFalse(nativeDiscoveryCardAllowed(viewer, wrongGender))
        assertFalse(nativeDiscoveryCardAllowed(viewer, rejectsViewer))
        assertTrue(nativeDiscoveryCardAllowed(viewer.copy(globalDiscoveryEnabled = true), far))
        assertFalse(nativeDiscoveryCardAllowed(viewer.copy(maxDistance = 1), near))
    }
}
