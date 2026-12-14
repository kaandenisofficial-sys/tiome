package tiome.denismedia.com.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class NativeFeedPost(
    val id: String, val ownerUid: String, val authorName: String, val authorUsername: String,
    val authorPhoto: String, val text: String, val type: String = "text", val mediaUrl: String = "",
    val mediaPath: String = "", val contentType: String = "", val durationMs: Long = 0L,
    val uploadId: String = "", val createdAt: Long = 0L, val updatedAt: Long = 0L, val version: Int = 1,
    val likeCount: Long = 0L, val liked: Boolean = false,
)
data class NativeFeedPage(val posts: List<NativeFeedPost>, val nextCursor: String, val hasMore: Boolean)
data class NativeFeedUpload(val id: String, val url: String, val type: String)
data class NativeContentRef(val kind: String, val id: String)
internal const val NATIVE_FEED_UPLOAD_MAX_BYTES = 8L * 1024 * 1024

internal fun mergeNativeFeedPosts(previous: List<NativeFeedPost>, page: List<NativeFeedPost>): List<NativeFeedPost> =
    (previous + page).associateBy { it.id }.values.sortedWith(compareByDescending<NativeFeedPost> { it.createdAt }.thenByDescending { it.id })

internal fun nativeFeedDurationAllowed(type: String, durationMs: Long): Boolean = when (type) {
    "voice" -> durationMs in 1L..30_250L
    "video" -> durationMs in 1L..15_250L
    "image", "text" -> true
    else -> false
}

interface NativeFeedBackend {
    suspend fun storySocial(uid: String, story: NativeStory): NativeStory = throw UnsupportedOperationException()
    suspend fun likeStory(uid: String, story: NativeStory, liked: Boolean): NativeStory = throw UnsupportedOperationException()
    suspend fun highlightStory(uid: String, story: NativeStory, title: String = ""): NativeStory = throw UnsupportedOperationException()
    suspend fun removeHighlight(uid: String, story: NativeStory): Unit = throw UnsupportedOperationException()
    suspend fun socialProfile(uid: String, owner: String): NativeSocialProfile = throw UnsupportedOperationException()
    suspend fun listOwner(uid: String, owner: String, type: String, cursor: String = ""): NativeFeedPage = throw UnsupportedOperationException()
    suspend fun setPostLike(uid: String, id: String, liked: Boolean): NativeFeedPost = throw UnsupportedOperationException()
    suspend fun list(uid: String, mine: Boolean, cursor: String = ""): NativeFeedPage
    suspend fun get(uid: String, id: String): NativeFeedPost
    suspend fun upload(uid: String, uri: Uri, voice: Boolean): NativeFeedUpload
    suspend fun discardUpload(uid: String, id: String)
    suspend fun publish(uid: String, id: String, text: String, uploadId: String?, previous: NativeFeedPost?): NativeFeedPost
    suspend fun delete(uid: String, post: NativeFeedPost)
    suspend fun share(uid: String, ref: NativeContentRef, recipients: List<String>, operationId: String): List<NativeChatMessage>
    suspend fun resolve(uid: String, ref: NativeContentRef): JsonObject
}

class NativeFeedApi(private val context: Context, private val daily: NativeApi = NativeApi()) : NativeFeedBackend {
    private val gson = Gson()
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(65, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS).callTimeout(80, TimeUnit.SECONDS).build()
    private val base = tiome.denismedia.com.BuildConfig.TIOME_FEED_API_URL
    override suspend fun storySocial(uid: String, story: NativeStory): NativeStory = withContext(Dispatchers.IO) {
        NativeStory.fromJson(JsonParser.parseString(request(uid, "GET", if (story.isHighlight) "/api/feed/highlights/${story.id}" else "/api/feed/stories/${story.id}/social")).asJsonObject)
    }
    override suspend fun likeStory(uid: String, story: NativeStory, liked: Boolean): NativeStory = withContext(Dispatchers.IO) {
        val body = JsonObject().apply { addProperty("liked", liked) }
        NativeStory.fromJson(JsonParser.parseString(request(uid, "PUT", "/api/feed/${if (story.isHighlight) "highlights" else "stories"}/${story.id}/like", body.toString().toRequestBody("application/json".toMediaType()))).asJsonObject)
    }
    override suspend fun highlightStory(uid: String, story: NativeStory, title: String): NativeStory = withContext(Dispatchers.IO) {
        val body = JsonObject().apply { addProperty("title", title) }
        NativeStory.fromJson(JsonParser.parseString(request(uid, "POST", "/api/feed/stories/${story.id}/highlight", body.toString().toRequestBody("application/json".toMediaType()))).asJsonObject)
    }
    override suspend fun removeHighlight(uid: String, story: NativeStory) { request(uid, "DELETE", "/api/feed/highlights/${story.id}") }

    private suspend fun request(uid: String, method: String, path: String, body: RequestBody? = null): String = withContext(Dispatchers.IO) {
        val user = FirebaseAuth.getInstance().currentUser
        if (user?.uid != uid) throw NativeApiException(401, "Sign in again")
        val token = withTimeout(10_000L) { user.getIdToken(false).await() }.token.orEmpty()
        if (token.isBlank()) throw NativeApiException(401, "Sign in again")
        val builder = Request.Builder().url(base + path).header("Authorization", "Bearer $token").header("Accept", "application/json")
        builder.method(method, if (method == "POST" || method == "PUT") body ?: "{}".toRequestBody("application/json".toMediaType()) else body)
        suspendCancellableCoroutine { continuation ->
            val call = http.newCall(builder.build())
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, error: IOException) { if (continuation.isActive) continuation.resumeWithException(error) }
                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        try {
                            val value = it.body?.string().orEmpty()
                            if (!it.isSuccessful) {
                                val json = runCatching { JsonParser.parseString(value).asJsonObject }.getOrNull()
                                if (it.code == 402 && json?.string("code") == "daily_limit") {
                                    NativeDailyFeature.fromKey(json.string("feature"))?.let { feature ->
                                        if (FirebaseAuth.getInstance().currentUser?.uid == uid) daily.onDailyLimit(uid, feature)
                                        throw NativeDailyLimitException(feature)
                                    }
                                }
                                throw NativeApiException(it.code, json?.string("error").orEmpty().ifBlank { "Feed could not be loaded. Please try again." })
                            }
                            if (continuation.isActive) continuation.resume(value)
                        } catch (error: Exception) { if (continuation.isActive) continuation.resumeWithException(error) }
                    }
                }
            })
        }
    }
    override suspend fun list(uid: String, mine: Boolean, cursor: String): NativeFeedPage = withContext(Dispatchers.IO) {
        val result = JsonParser.parseString(request(uid, "GET", "/api/feed/posts?limit=10&mine=$mine&cursor=${URLEncoder.encode(cursor, "UTF-8")}")).asJsonObject
        NativeFeedPage(result.getAsJsonArray("posts").map { gson.fromJson(it, NativeFeedPost::class.java) }, result.string("nextCursor"), result.boolean("hasMore"))
    }
    override suspend fun get(uid: String, id: String): NativeFeedPost = withContext(Dispatchers.IO) { gson.fromJson(request(uid, "GET", "/api/feed/posts/$id"), NativeFeedPost::class.java) }
    override suspend fun socialProfile(uid: String, owner: String): NativeSocialProfile = withContext(Dispatchers.IO) {
        NativeSocialProfile.fromJson(JsonParser.parseString(request(uid, "GET", "/api/feed/profiles/${URLEncoder.encode(owner, "UTF-8")}")).asJsonObject)
    }
    override suspend fun listOwner(uid: String, owner: String, type: String, cursor: String): NativeFeedPage = withContext(Dispatchers.IO) {
        val value = JsonParser.parseString(request(uid, "GET", "/api/feed/profiles/${URLEncoder.encode(owner, "UTF-8")}/posts?limit=10&type=${nativeProfilePostType(type)}&cursor=${URLEncoder.encode(cursor, "UTF-8")}")).asJsonObject
        NativeFeedPage(value.getAsJsonArray("posts").map { gson.fromJson(it, NativeFeedPost::class.java) }, value.string("nextCursor"), value.boolean("hasMore"))
    }
    override suspend fun setPostLike(uid: String, id: String, liked: Boolean): NativeFeedPost = withContext(Dispatchers.IO) {
        val body = JsonObject().apply { addProperty("liked", liked) }
        gson.fromJson(request(uid, "PUT", "/api/feed/posts/$id/like", body.toString().toRequestBody("application/json".toMediaType())), NativeFeedPost::class.java)
    }
    override suspend fun upload(uid: String, uri: Uri, voice: Boolean): NativeFeedUpload = withContext(Dispatchers.IO) {
        val mime = if (voice) "audio/mp4" else context.contentResolver.getType(uri)
            ?: when (uri.lastPathSegment.orEmpty().substringAfterLast('.').lowercase()) { "mp4" -> "video/mp4"; "png" -> "image/png"; "webp" -> "image/webp"; else -> "image/jpeg" }
        val type = if (voice) "voice" else if (mime.startsWith("video/")) "video" else "image"
        if (type != "image") {
            val retriever = MediaMetadataRetriever()
            val duration = try { retriever.setDataSource(context, uri); retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L } finally { retriever.release() }
            require(nativeFeedDurationAllowed(type, duration)) { if (voice) "Audio must be 30 seconds or shorter" else "Video must be 15 seconds or shorter" }
        }
        // Keep binary requests below the Gen-1 function's non-increasable 10 MB cap.
        val maximum = NATIVE_FEED_UPLOAD_MAX_BYTES
        val size = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        require(size <= maximum) { "Media size exceeds limit" }
        val body = object : RequestBody() {
            override fun contentType() = mime.toMediaType()
            override fun contentLength() = size
            override fun writeTo(sink: BufferedSink) {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(8192); var sent = 0L
                    while (true) { val count = input.read(buffer); if (count < 0) break; sent += count; if (sent > maximum) throw IOException("Media size exceeds limit"); sink.write(buffer, 0, count) }
                } ?: throw IOException("Media could not be opened")
            }
        }
        gson.fromJson(request(uid, "POST", "/api/feed/uploads", body), NativeFeedUpload::class.java)
    }
    override suspend fun discardUpload(uid: String, id: String) { request(uid, "DELETE", "/api/feed/uploads/$id") }
    override suspend fun publish(uid: String, id: String, text: String, uploadId: String?, previous: NativeFeedPost?): NativeFeedPost = withContext(Dispatchers.IO) {
        val body = JsonObject().apply { addProperty("id", id); addProperty("text", text); if (uploadId != null) addProperty("uploadId", uploadId); previous?.let { addProperty("version", it.version) } }
        val publish: suspend () -> NativeFeedPost = {
            gson.fromJson(request(uid, if (previous == null) "POST" else "PUT", "/api/feed/posts${if (previous != null) "/$id" else ""}", body.toString().toRequestBody("application/json".toMediaType())), NativeFeedPost::class.java)
        }
        if (previous == null) daily.withDailyUsage(NativeDailyFeature.Posts, id, action = publish) else publish()
    }
    override suspend fun delete(uid: String, post: NativeFeedPost) { request(uid, "DELETE", "/api/feed/posts/${post.id}") }
    override suspend fun share(uid: String, ref: NativeContentRef, recipients: List<String>, operationId: String): List<NativeChatMessage> = withContext(Dispatchers.IO) {
        val json = JsonObject().apply { addProperty("kind", ref.kind); addProperty("contentId", ref.id); addProperty("operationId", operationId); add("recipients", gson.toJsonTree(recipients)) }
        daily.withDailyUsage(NativeDailyFeature.Messages, operationId, recipients.distinct().map { nativeShareMessageId(operationId, it) }) {
            JsonParser.parseString(request(uid, "POST", "/api/feed/share", json.toString().toRequestBody("application/json".toMediaType()))).asJsonObject.getAsJsonArray("messages").map { NativeChatMessage.fromJson(it.asJsonObject) }
        }
    }
    override suspend fun resolve(uid: String, ref: NativeContentRef): JsonObject = withContext(Dispatchers.IO) {
        JsonParser.parseString(request(uid, "GET", "/api/feed/shared/${ref.kind}/${ref.id}")).asJsonObject.getAsJsonObject("content")
    }
}

class NativeFeedCache(context: Context) {
    private val directory = File(context.filesDir, "tiome-feed-v1").apply { mkdirs() }
    private val gson = Gson()
    private fun file(uid: String, own: Boolean) = File(directory, "${uid.toByteArray().joinToString("") { "%02x".format(it) }}-$own.json")
    suspend fun read(uid: String, own: Boolean): List<NativeFeedPost> = withContext(Dispatchers.IO) {
        runCatching { val target = file(uid, own); if (target.length() > 512_000L) emptyList() else gson.fromJson(target.readText(), Array<NativeFeedPost>::class.java).toList().take(30) }.getOrDefault(emptyList())
    }
    suspend fun write(uid: String, own: Boolean, posts: List<NativeFeedPost>) = withContext(Dispatchers.IO) {
        val target = file(uid, own); val temporary = File(target.path + ".tmp")
        // A full device must not turn an already-committed post into a failed send.
        runCatching {
            temporary.writeText(gson.toJson(posts.take(30)))
            if (!temporary.renameTo(target)) { target.writeText(temporary.readText()); temporary.delete() }
        }.onFailure { runCatching { temporary.delete() } }
        Unit
    }
}
