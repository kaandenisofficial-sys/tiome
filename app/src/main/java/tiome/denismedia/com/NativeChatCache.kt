package tiome.denismedia.com

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.JsonParser
import tiome.denismedia.com.data.NativeChatMessage
import tiome.denismedia.com.data.NativeChatSummary
import tiome.denismedia.com.data.NativeHiddenChat
import tiome.denismedia.com.data.fromJson
import tiome.denismedia.com.data.mergeNativeMessages
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/** All downloaded history persists; only one small page is read into the UI. */
class NativeChatCache(context: Context) {
    private val messagePreferences = context.applicationContext.getSharedPreferences("tiome-native-chat-messages-v1", Context.MODE_PRIVATE)
    private val listPreferences = context.applicationContext.getSharedPreferences("tiome-native-chat-list-v1", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val database = ChatDatabase.get(context.applicationContext)
    private var listOwner: String? = null
    private var loadedList: List<NativeChatSummary> = emptyList()
    private var hiddenOwner: String? = null
    private var loadedHidden: Map<String, NativeHiddenChat> = emptyMap()

    suspend fun readMessages(uid: String, chatId: String): List<NativeChatMessage> = withContext(io) {
        migrate(uid, chatId)
        query(uid, chatId, limit = 24)
    }

    suspend fun readOlder(uid: String, chatId: String, before: NativeChatMessage): List<NativeChatMessage> = withContext(io) {
        migrate(uid, chatId)
        query(uid, chatId, before, 24)
    }

    suspend fun writeMessages(uid: String, chatId: String, messages: List<NativeChatMessage>) = withContext(io) {
        if (uid.isBlank() || chatId.isBlank()) return@withContext
        migrate(uid, chatId)
        transaction { writeRecords(uid, chatId, messages) }
    }

    /** A complete downloaded server page can be reused without another HTTP request. */
    suspend fun savePage(uid: String, chatId: String, before: NativeChatMessage?, messages: List<NativeChatMessage>, hasMore: Boolean) = withContext(io) {
        migrate(uid, chatId)
        transaction {
            writeRecords(uid, chatId, messages)
            val boundary = clearBoundary(uid, chatId)
            val valid = messages.filter { it.chatId == chatId && (it.systemEvent == "chat_cleared" || it.timestamp >= boundary) }
            database.writableDatabase.insertWithOnConflict("pages", null, ContentValues().apply {
                put("owner", uid); put("chat", chatId); put("cursor", cursorKey(before))
                put("ids", gson.toJson(valid.map { it.id })); put("has_more", if (hasMore) 1 else 0)
            }, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    suspend fun readPage(uid: String, chatId: String, before: NativeChatMessage): Pair<List<NativeChatMessage>, Boolean>? = withContext(io) {
        migrate(uid, chatId)
        database.readableDatabase.query("pages", arrayOf("ids", "has_more"), "owner=? AND chat=? AND cursor=?", arrayOf(uid, chatId, cursorKey(before)), null, null, null).use { cursor ->
            if (!cursor.moveToFirst()) return@withContext null
            val ids = JsonParser.parseString(cursor.getString(0)).asJsonArray.map { it.asString }
            val records = ids.mapNotNull { readRecord(uid, chatId, it) }
            if (records.size != ids.size) return@withContext null
            records.sortedWith(tiome.denismedia.com.data.nativeChatOrder) to (cursor.getInt(1) == 1)
        }
    }

    private fun query(uid: String, chat: String, before: NativeChatMessage? = null, limit: Int): List<NativeChatMessage> {
        val condition = "owner=? AND chat=?" + if (before != null) " AND (ts<? OR (ts=? AND id<?))" else ""
        val args = if (before != null) arrayOf(uid, chat, before.timestamp.toString(), before.timestamp.toString(), before.id) else arrayOf(uid, chat)
        return database.readableDatabase.query("messages", arrayOf("payload"), condition, args, null, null, "ts DESC,id DESC", limit.toString()).use { cursor ->
            buildList { while (cursor.moveToNext()) parse(cursor.getString(0))?.let { add(it) } }.reversed()
        }
    }

    private fun readRecord(uid: String, chat: String, id: String): NativeChatMessage? = database.readableDatabase.query(
        "messages", arrayOf("payload"), "owner=? AND chat=? AND id=?", arrayOf(uid, chat, id), null, null, null,
    ).use { if (it.moveToFirst()) parse(it.getString(0)) else null }

    private fun parse(raw: String): NativeChatMessage? = runCatching { NativeChatMessage.fromJson(JsonParser.parseString(raw).asJsonObject) }.getOrNull()

    private fun clearBoundary(uid: String, chat: String): Long = database.readableDatabase.query(
        "clears", arrayOf("cutoff"), "owner=? AND chat=?", arrayOf(uid, chat), null, null, null,
    ).use { if (it.moveToFirst()) it.getLong(0) else 0L }

    private fun writeRecords(uid: String, chat: String, messages: List<NativeChatMessage>) {
        val db = database.writableDatabase
        val previousBoundary = clearBoundary(uid, chat)
        val boundary = maxOf(previousBoundary, messages.filter { it.chatId == chat && it.systemEvent == "chat_cleared" }.maxOfOrNull { maxOf(it.timestamp, it.clearBefore) } ?: 0L)
        if (boundary > previousBoundary) {
            db.insertWithOnConflict("clears", null, ContentValues().apply { put("owner", uid); put("chat", chat); put("cutoff", boundary) }, SQLiteDatabase.CONFLICT_REPLACE)
            db.delete("messages", "owner=? AND chat=? AND ts<?", arrayOf(uid, chat, boundary.toString()))
            db.delete("pages", "owner=? AND chat=?", arrayOf(uid, chat))
        }
        messages.filter { it.id.isNotBlank() && it.chatId == chat && (it.systemEvent == "chat_cleared" || it.timestamp >= boundary) }.forEach { incoming ->
            val previous = readRecord(uid, chat, incoming.id)
            val selected = mergeNativeMessages(listOfNotNull(previous), listOf(incoming)).lastOrNull() ?: return@forEach
            if (selected == previous) return@forEach
            db.insertWithOnConflict("messages", null, ContentValues().apply {
                put("owner", uid); put("chat", chat); put("id", selected.id); put("ts", selected.timestamp); put("payload", gson.toJson(selected))
            }, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    private fun migrate(uid: String, chat: String) {
        val legacyKey = key(uid, chat)
        val raw = messagePreferences.getString(legacyKey, null) ?: return
        val records = runCatching { JsonParser.parseString(raw).asJsonArray.mapNotNull { parse(it.toString()) } }.getOrDefault(emptyList())
        transaction { writeRecords(uid, chat, records) }
        messagePreferences.edit().remove(legacyKey).apply()
    }

    private fun transaction(block: () -> Unit) {
        val db = database.writableDatabase
        db.beginTransaction()
        try { block(); db.setTransactionSuccessful() } finally { db.endTransaction() }
    }

    private fun cursorKey(before: NativeChatMessage?): String = before?.let { "${it.timestamp}|${it.id}" } ?: "latest"

    fun readChatList(uid: String): List<NativeChatSummary> {
        if (listOwner == uid) return loadedList
        val raw = listPreferences.getString(key(uid, "chat-list"), null) ?: return emptyList()
        val result = runCatching {
            JsonParser.parseString(raw).asJsonArray.mapNotNull { item ->
                val value = item.asJsonObject
                val last = value.getAsJsonObject("lastMessage") ?: return@mapNotNull null
                val chatId = value.get("chatId")?.asString.orEmpty()
                val otherUserId = value.get("otherUserId")?.asString.orEmpty()
                if (chatId.isBlank() || otherUserId.isBlank()) return@mapNotNull null
                NativeChatSummary(
                    chatId = chatId,
                    otherUserId = otherUserId,
                    otherName = value.get("otherName")?.asString.orEmpty().ifBlank { "Tiome" },
                    otherPhoto = value.get("otherPhoto")?.asString.orEmpty(),
                    lastMessage = NativeChatMessage.fromJson(last),
                    unreadCount = value.get("unreadCount")?.asInt ?: 0,
                )
            }.sortedByDescending { it.lastMessage.timestamp }
        }.getOrDefault(emptyList())
        listOwner = uid; loadedList = result
        return result
    }

    fun writeChatList(uid: String, chats: List<NativeChatSummary>) {
        if (uid.isBlank()) return
        val snapshot = chats.distinctBy { it.chatId }.sortedByDescending { it.lastMessage.timestamp }.take(120)
        if (listOwner == uid && loadedList == snapshot) return
        listOwner = uid; loadedList = snapshot
        listPreferences.edit()
            .putString(key(uid, "chat-list"), gson.toJson(snapshot))
            .apply()
    }

    internal fun hiddenChats(uid: String): Map<String, NativeHiddenChat> {
        if (hiddenOwner == uid) return loadedHidden
        loadedHidden = runCatching {
            val raw = listPreferences.getString(key(uid, "hidden-chats"), "{}")
            JsonParser.parseString(raw).asJsonObject.entrySet().associate { (id, item) ->
                id to gson.fromJson(item, NativeHiddenChat::class.java)
            }
        }.getOrDefault(emptyMap())
        hiddenOwner = uid
        return loadedHidden
    }

    fun hideChat(uid: String, chat: NativeChatSummary) {
        if (uid.isBlank() || chat.chatId.isBlank()) return
        val hidden = hiddenChats(uid) + (chat.chatId to NativeHiddenChat(chat.otherUserId, chat.lastMessage.id, chat.lastMessage.timestamp))
        hiddenOwner = uid; loadedHidden = hidden
        listPreferences.edit().putString(key(uid, "hidden-chats"), gson.toJson(hidden)).apply()
    }

    fun visibleChats(uid: String, chats: List<NativeChatSummary>): List<NativeChatSummary> {
        val previous = hiddenChats(uid)
        val hidden = previous.filter { (id, marker) -> chats.find { it.chatId == id }?.let { !marker.restoredBy(it.lastMessage) } ?: true }
        if (hidden != previous) {
            hiddenOwner = uid; loadedHidden = hidden
            listPreferences.edit().putString(key(uid, "hidden-chats"), gson.toJson(hidden)).apply()
        }
        return chats.filterNot { it.chatId in hidden }
    }

    suspend fun removeUser(uid: String) = withContext(io) {
        if (uid.isBlank()) return@withContext
        transaction { for (table in listOf("messages", "pages", "clears")) database.writableDatabase.delete(table, "owner=?", arrayOf(uid)) }
        val prefix = "$uid|"
        messagePreferences.all.keys.filter { decodedKey(it).startsWith(prefix) }.forEach {
            messagePreferences.edit().remove(it).apply()
        }
        listPreferences.edit().remove(key(uid, "chat-list")).remove(key(uid, "hidden-chats")).apply()
        if (listOwner == uid) { listOwner = null; loadedList = emptyList() }
        if (hiddenOwner == uid) { hiddenOwner = null; loadedHidden = emptyMap() }
    }

    private fun key(uid: String, value: String): String = Base64.encodeToString(
        "$uid|$value".toByteArray(Charsets.UTF_8),
        Base64.NO_WRAP or Base64.URL_SAFE,
    )

    private fun decodedKey(value: String): String = runCatching {
        String(Base64.decode(value, Base64.NO_WRAP or Base64.URL_SAFE), Charsets.UTF_8)
    }.getOrDefault("")

    private class ChatDatabase(context: Context) : SQLiteOpenHelper(context, "tiome-downloaded-chat-v2.db", null, 1) {
        init { setWriteAheadLoggingEnabled(true) }
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE messages (owner TEXT NOT NULL,chat TEXT NOT NULL,id TEXT NOT NULL,ts INTEGER NOT NULL,payload TEXT NOT NULL,PRIMARY KEY(owner,chat,id))")
            db.execSQL("CREATE INDEX history_page ON messages(owner,chat,ts,id)")
            db.execSQL("CREATE TABLE pages (owner TEXT NOT NULL,chat TEXT NOT NULL,cursor TEXT NOT NULL,ids TEXT NOT NULL,has_more INTEGER NOT NULL,PRIMARY KEY(owner,chat,cursor))")
            db.execSQL("CREATE TABLE clears (owner TEXT NOT NULL,chat TEXT NOT NULL,cutoff INTEGER NOT NULL,PRIMARY KEY(owner,chat))")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        companion object {
            @Volatile private var instance: ChatDatabase? = null
            fun get(context: Context): ChatDatabase = instance ?: synchronized(this) { instance ?: ChatDatabase(context).also { instance = it } }
        }
    }

    companion object {
        private val io = Executors.newSingleThreadExecutor { task -> Thread(task, "TiomeChatCache").apply { isDaemon = true } }.asCoroutineDispatcher()
    }
}
