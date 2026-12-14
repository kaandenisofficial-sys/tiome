package tiome.denismedia.com

import android.content.Context
import tiome.denismedia.com.data.NativeLocation

/** Only acknowledged server GPS is committed. Failed uploads retry on the next foreground read. */
internal class NativeLocationCommitCache(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("tiome-native-location-commits", Context.MODE_PRIVATE)
    fun read(uid: String): NativeLocation? {
        val pair = preferences.getString(uid, null)?.split('|') ?: return null
        return if (pair.size == 2) pair[0].toDoubleOrNull()?.let { lat -> pair[1].toDoubleOrNull()?.let { lng -> NativeLocation(lat, lng) } } else null
    }
    fun write(uid: String, point: NativeLocation) { preferences.edit().putString(uid, "${point.lat}|${point.lng}").apply() }
    fun remove(uid: String) { preferences.edit().remove(uid).apply() }
}
