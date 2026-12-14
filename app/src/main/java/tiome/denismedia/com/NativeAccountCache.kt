package tiome.denismedia.com

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import tiome.denismedia.com.data.NativeBlock
import tiome.denismedia.com.data.NativeInteractions

class NativeAccountCache(context: Context) {
    private val store = context.applicationContext.getSharedPreferences("tiome-native-account-tools-v1", Context.MODE_PRIVATE)
    private val gson = Gson()
    fun interactions(uid: String): NativeInteractions? = runCatching { store.getString("interactions:$uid", null)?.let { gson.fromJson(it, NativeInteractions::class.java) } }.getOrNull()
    fun blocks(uid: String): List<NativeBlock>? = runCatching { store.getString("blocks:$uid", null)?.let { gson.fromJson<List<NativeBlock>>(it, object : TypeToken<List<NativeBlock>>() {}.type) } }.getOrNull()
    fun saveInteractions(uid: String, value: NativeInteractions) = save("interactions:$uid", gson.toJson(value))
    fun saveBlocks(uid: String, value: List<NativeBlock>) = save("blocks:$uid", gson.toJson(value))
    private fun save(key: String, json: String) { if (store.getString(key, null) != json) store.edit().putString(key, json).apply() }
}
