package tiome.denismedia.com

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonParser
import tiome.denismedia.com.data.NativeProfile
import tiome.denismedia.com.data.fromJson
import tiome.denismedia.com.data.isUsableAccount

/** Per-account profile snapshot for instant native startup while Firebase refreshes. */
class NativeProfileCache(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("tiome-native-profile-cache", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun read(uid: String): NativeProfile? {
        if (uid.isBlank()) return null
        val raw = preferences.getString(uid, null) ?: return null
        return runCatching {
            NativeProfile.fromJson(JsonParser.parseString(raw).asJsonObject)
        }.getOrNull()?.takeIf { it.id == uid && it.isUsableAccount() }
    }

    fun write(profile: NativeProfile) {
        if (!profile.isUsableAccount()) return
        preferences.edit().putString(profile.id, gson.toJson(profile)).apply()
    }

    fun remove(uid: String) {
        if (uid.isNotBlank()) preferences.edit().remove(uid).apply()
    }
}
