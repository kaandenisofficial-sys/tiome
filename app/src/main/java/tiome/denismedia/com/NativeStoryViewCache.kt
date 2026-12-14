package tiome.denismedia.com

import android.content.Context

/** Keeps the read-state grayscale effect locally until each story expires. */
class NativeStoryViewCache(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tiome_story_views", Context.MODE_PRIVATE)

    fun activeIds(uid: String, now: Long = System.currentTimeMillis()): Set<String> {
        if (uid.isBlank()) return emptySet()
        val prefix = "$uid:"
        val active = linkedSetOf<String>()
        val expired = mutableListOf<String>()
        prefs.all.forEach { (key, raw) ->
            if (!key.startsWith(prefix)) return@forEach
            val expiresAt = raw as? Long ?: 0L
            if (expiresAt > now) active += key.removePrefix(prefix) else expired += key
        }
        if (expired.isNotEmpty()) prefs.edit().apply { expired.forEach(::remove) }.apply()
        return active
    }

    fun mark(uid: String, storyId: String, expiresAt: Long) {
        if (uid.isBlank() || storyId.isBlank()) return
        val expiry = expiresAt.takeIf { it > System.currentTimeMillis() } ?: (System.currentTimeMillis() + 24L * 60L * 60L * 1000L)
        prefs.edit().putLong("$uid:$storyId", expiry).apply()
    }
}
