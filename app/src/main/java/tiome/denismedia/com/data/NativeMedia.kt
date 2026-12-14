package tiome.denismedia.com.data

import android.content.Context
import android.media.MediaRecorder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class NativeUploadedMedia(
    val url: String,
    val path: String,
    val contentType: String,
    val messageType: String,
)

class NativeMediaStore(private val context: Context) {
    private val storage = FirebaseStorage.getInstance()

    suspend fun uploadUri(ownerUid: String, uri: Uri, ephemeral: Boolean = false): NativeUploadedMedia = withContext(Dispatchers.IO) {
        val contentType = context.contentResolver.getType(uri).orEmpty().lowercase().ifBlank { guessedContentType(uri) }
        upload(ownerUid, uri, contentType, ephemeral, "messages")
    }

    suspend fun uploadVoiceFile(ownerUid: String, file: File): NativeUploadedMedia = withContext(Dispatchers.IO) {
        require(file.exists() && file.length() > 0L) { "Voice recording is empty." }
        upload(ownerUid, Uri.fromFile(file), "audio/mp4", ephemeral = false, folder = "messages")
    }

    suspend fun uploadProfileImage(ownerUid: String, uri: Uri): NativeUploadedMedia = withContext(Dispatchers.IO) {
        val contentType = context.contentResolver.getType(uri).orEmpty().lowercase().ifBlank { guessedContentType(uri) }
        require(contentType.startsWith("image/")) { "Profile photo must be an image." }
        val extension = extensionFor(contentType, "image")
        val storagePath = "users/$ownerUid/profile/main_${System.currentTimeMillis()}.${extension}"
        val metadata = StorageMetadata.Builder()
            .setContentType(contentType)
            .setCacheControl("public,max-age=31536000,immutable")
            .setCustomMetadata("kind", "profile")
            .setCustomMetadata("ownerUid", ownerUid)
            .build()
        val reference = storage.reference.child(storagePath)
        val task = reference.putFile(uri, metadata)
        try { withTimeout(45_000L) { task.await() } } catch (error: Throwable) { task.cancel(); throw error }
        NativeUploadedMedia(
            url = withTimeout(15_000L) { reference.downloadUrl.await().toString() },
            path = "firebase-storage:$storagePath",
            contentType = contentType,
            messageType = "image",
        )
    }

    private suspend fun upload(ownerUid: String, uri: Uri, contentType: String, ephemeral: Boolean, folder: String): NativeUploadedMedia {
        val messageType = when {
            contentType.startsWith("image/") -> "image"
            contentType.startsWith("video/") -> "video"
            contentType.startsWith("audio/") -> "voice"
            else -> throw IllegalArgumentException("Only image, video, and audio files are supported.")
        }
        val extension = extensionFor(contentType, messageType)
        val storagePath = nativeMediaStoragePath(ownerUid, folder, messageType, extension)
        val metadata = StorageMetadata.Builder()
            .setContentType(contentType)
            .setCacheControl(if (ephemeral) "private,no-store,max-age=0" else "public,max-age=31536000,immutable")
            .setCustomMetadata("kind", if (ephemeral) "ephemeral-$messageType" else messageType)
            .setCustomMetadata("ownerUid", ownerUid)
            .build()
        val reference = storage.reference.child(storagePath)
        val task = reference.putFile(uri, metadata)
        try { withTimeout(45_000L) { task.await() } } catch (error: Throwable) { task.cancel(); throw error }
        return NativeUploadedMedia(
            url = withTimeout(15_000L) { reference.downloadUrl.await().toString() },
            path = "firebase-storage:$storagePath",
            contentType = contentType,
            messageType = messageType,
        )
    }

    suspend fun uploadStoryUri(ownerUid: String, uri: Uri): NativeUploadedMedia = withContext(Dispatchers.IO) {
        val contentType = context.contentResolver.getType(uri).orEmpty().lowercase().ifBlank { guessedContentType(uri) }
        if (contentType.startsWith("video/")) {
            val duration = runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                } finally {
                    retriever.release()
                }
            }.getOrDefault(0L)
            require(duration in 1L..15_250L) { "Story videos must be 15 seconds or shorter." }
        }
        upload(ownerUid, uri, contentType, ephemeral = false, folder = "stories")
    }

    /** Delete only a Firebase Storage story file owned by the signed-in uploader. */
    suspend fun deleteStoryMedia(ownerUid: String, mediaPath: String) = withContext(Dispatchers.IO) {
        val path = mediaPath.removePrefix("firebase-storage:")
        if (!mediaPath.startsWith("firebase-storage:") || ownerUid.isBlank() ||
            '/' in ownerUid || !path.startsWith("users/$ownerUid/stories/") || path.count { it == '/' } != 3) return@withContext
        storage.reference.child(path).delete().await()
    }

    /**
     * The final allowed view must survive the atomic record cleanup. Download it
     * first, then play from this short-lived private cache file.
     */
    suspend fun cacheFinalView(url: String, contentType: String): File = withContext(Dispatchers.IO) {
        require(url.startsWith("https://") || url.startsWith("http://")) { "Media address is invalid." }
        val extension = extensionFor(contentType.lowercase(), if (contentType.startsWith("video/")) "video" else "image")
        val output = File(context.cacheDir, "tiome-final-view-${UUID.randomUUID()}.$extension")
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            useCaches = false
            setRequestProperty("Cache-Control", "no-store")
        }
        try {
            connection.connect()
            require(connection.responseCode in 200..299) { "Media could not be downloaded (${connection.responseCode})." }
            connection.inputStream.use { input -> output.outputStream().use(input::copyTo) }
            require(output.length() > 0L) { "Media is empty." }
            output
        } catch (error: Throwable) {
            output.delete()
            throw error
        } finally {
            connection.disconnect()
        }
    }

    private fun extensionFor(contentType: String, kind: String): String = when (contentType) {
        "image/jpeg", "image/jpg" -> "jpg"
        "image/png" -> "png"
        "image/webp" -> "webp"
        "video/mp4" -> "mp4"
        "video/webm" -> "webm"
        "audio/mp4", "audio/aac" -> "m4a"
        "audio/mpeg" -> "mp3"
        else -> when (kind) {
            "image" -> "jpg"
            "video" -> "mp4"
            else -> "m4a"
        }
    }

    private fun guessedContentType(uri: Uri): String {
        val path = uri.lastPathSegment.orEmpty().lowercase()
        return when {
            path.endsWith(".m4a") || path.endsWith(".mp4a") -> "audio/mp4"
            path.endsWith(".aac") -> "audio/aac"
            path.endsWith(".mp3") -> "audio/mpeg"
            path.endsWith(".mp4") -> "video/mp4"
            path.endsWith(".webm") -> "video/webm"
            path.endsWith(".png") -> "image/png"
            path.endsWith(".webp") -> "image/webp"
            else -> "image/jpeg"
        }
    }
}

class NativeVoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var output: File? = null
    @Volatile private var stoppedByLimit = false

    val isRecording: Boolean get() = recorder != null

    fun start(maximumMillis: Int = 0): File {
        check(recorder == null) { "A voice recording is already active." }
        val file = File(context.cacheDir, "tiome-voice-${System.currentTimeMillis()}.m4a")
        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        stoppedByLimit = false
        try { mediaRecorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(80_000)
            setAudioSamplingRate(44_100)
            setOutputFile(file.absolutePath)
            if (maximumMillis > 0) {
                setMaxDuration(maximumMillis)
                setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) stoppedByLimit = true }
            }
            prepare()
            start()
        } } catch (failure: Exception) {
            runCatching { mediaRecorder.release() }
            file.delete()
            throw failure
        }
        recorder = mediaRecorder
        output = file
        return file
    }

    fun stop(): File? {
        val active = recorder ?: return null
        return try {
            active.stop()
            output?.takeIf { it.exists() && it.length() > 0L }
        } catch (_: RuntimeException) {
            if (stoppedByLimit) output?.takeIf { it.exists() && it.length() > 0L }
            else { output?.delete(); null }
        } finally {
            active.reset()
            active.release()
            recorder = null
            output = null
        }
    }

    fun cancel() {
        val active = recorder
        try {
            active?.reset()
        } finally {
            active?.release()
            recorder = null
            output?.delete()
            output = null
        }
    }
}
