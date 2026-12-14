package tiome.denismedia.com

import android.content.Context

/** Prevents the same mutual-match celebration from reopening after process restarts. */
class NativeMatchCache(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("tiome-native-matches-v1", Context.MODE_PRIVATE)

    fun contains(uid: String, matchId: String): Boolean =
        uid.isNotBlank() && matchId.isNotBlank() && read(uid).contains(matchId)

    fun markSeen(uid: String, matchId: String) {
        if (uid.isBlank() || matchId.isBlank()) return
        val next = (read(uid) + matchId).takeLast(MAX_IDS).toSet()
        preferences.edit().putStringSet(uid, next).apply()
    }

    fun removeUser(uid: String) {
        if (uid.isNotBlank()) preferences.edit().remove(uid).apply()
    }

    private fun read(uid: String): List<String> =
        preferences.getStringSet(uid, emptySet()).orEmpty().filter(String::isNotBlank)

    private companion object {
        const val MAX_IDS = 250
    }
}
