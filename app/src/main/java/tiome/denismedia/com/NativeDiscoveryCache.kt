package tiome.denismedia.com

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.gson.JsonParser
import com.google.gson.JsonObject
import tiome.denismedia.com.data.NativeProfile
import tiome.denismedia.com.data.fromJson
import tiome.denismedia.com.data.nativeDiscoveryFingerprint

/** Account-scoped swipe snapshot used while the network refresh is pending. */
class NativeDiscoveryCache(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("tiome-native-discovery-v1", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun read(uid: String): Set<String> {
        if (uid.isBlank()) return emptySet()
        val raw = preferences.getString(uid, null) ?: return emptySet()
        return runCatching {
            val type = object : TypeToken<List<String>>() {}.type
            gson.fromJson<List<String>>(raw, type).orEmpty()
                .filter(String::isNotBlank)
                .takeLast(MAX_IDS)
                .toCollection(linkedSetOf())
        }.getOrDefault(emptySet())
    }

    fun addAll(uid: String, ids: Collection<String>) = write(uid, read(uid) + ids)

    fun remove(uid: String, id: String) = write(uid, read(uid) - id)

    fun removeUser(uid: String) {
        if (uid.isNotBlank()) preferences.edit().remove(uid).remove("deck:$uid").apply()
    }

    fun readDeck(viewer: NativeProfile, excluded: Set<String>): List<NativeProfile> = runCatching {
        val raw = preferences.getString("deck:${viewer.id}", null) ?: return emptyList()
        val root = JsonParser.parseString(raw).asJsonObject
        if (root.get("fingerprint")?.asString != nativeDiscoveryFingerprint(viewer)) return emptyList()
        root.getAsJsonArray("profiles").map { NativeProfile.fromJson(it.asJsonObject) }
            .filter { it.id != viewer.id && it.id !in excluded && !it.isDiscoveryHidden }.distinctBy { it.id }.take(10)
    }.getOrDefault(emptyList())

    fun writeDeck(viewer: NativeProfile, deck: List<NativeProfile>) {
        if (viewer.id.isBlank()) return
        val root = JsonObject().apply {
            addProperty("fingerprint", nativeDiscoveryFingerprint(viewer))
            add("profiles", gson.toJsonTree(deck.distinctBy { it.id }.take(10)))
        }
        preferences.edit().putString("deck:${viewer.id}", root.toString()).apply()
    }

    fun write(uid: String, ids: Collection<String>) {
        if (uid.isBlank()) return
        val value = ids.filter(String::isNotBlank).distinct().takeLast(MAX_IDS)
        preferences.edit().putString(uid, gson.toJson(value)).apply()
    }

    private companion object {
        const val MAX_IDS = 2_000
    }
}
