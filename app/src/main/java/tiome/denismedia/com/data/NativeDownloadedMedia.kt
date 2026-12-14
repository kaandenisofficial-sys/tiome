package tiome.denismedia.com.data

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import coil.imageLoader
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import tiome.denismedia.com.ui.NativePlaybackCache

/** Account-private immutable downloads. Never called for one/two-view media. */
class NativeDownloadedMedia private constructor(private val context: Context) {
    private val directory = File(context.filesDir, "tiome-downloaded-media").apply { mkdirs() }
    private val metadata = context.getSharedPreferences("tiome-downloaded-media-v1", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val slots = Semaphore(2)
    private val galleryLock = Mutex()
    private val inFlight = mutableMapOf<String, Deferred<File>>()

    fun cachedFile(owner: String, url: String, mime: String): File? {
        if (owner.isBlank() || url.isBlank()) return null
        val key = key(owner, url)
        val expiry = metadata.getLong("expiry:$key", 0L)
        if (expiry > 0L && expiry <= System.currentTimeMillis()) return null
        return file(key, mime).takeIf { it.isFile && it.length() > 0L }
    }

    suspend fun ensureFile(owner: String, url: String, mime: String, gallery: Boolean, expiresAt: Long = 0L): File {
        require(owner.isNotBlank() && (url.startsWith("https://") || url.startsWith("http://")))
        require(expiresAt <= 0L || expiresAt > System.currentTimeMillis()) { "Story expired." }
        val key = key(owner, url)
        val output = cachedFile(owner, url, mime) ?: run {
            val task = synchronized(inFlight) {
                inFlight[key] ?: scope.async(start = CoroutineStart.LAZY) {
                    slots.withPermit {
                        cachedFile(owner, url, mime) ?: download(key, url, mime, expiresAt)
                    }
                }.also { inFlight[key] = it }
            }
            task.start()
            try { task.await() } finally { if (task.isCompleted) synchronized(inFlight) { if (inFlight[key] === task) inFlight.remove(key) } }
        }
        if (gallery && (mime.startsWith("image/") || mime.startsWith("video/"))) withContext(Dispatchers.IO) {
            galleryLock.withLock { exportOnce(key, output, mime) }
        }
        return output
    }

    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    private suspend fun download(key: String, url: String, mime: String, expiresAt: Long): File {
        val output = file(key, mime)
        val pending = File(directory, "$key.partial")
        try {
            // Coil may already own the original photo bytes; copy them without a new request.
            val photo = if (mime.startsWith("image/")) context.imageLoader.diskCache?.openSnapshot(url) else null
            if (photo != null) photo.use { it.data.toFile().inputStream().use { input -> pending.outputStream().use { stream -> input.copyTo(stream) } } }
            else NativePlaybackCache.copyDownloadedBytes(url, context, pending)
            require(pending.length() > 0L) { "Downloaded media is empty." }
            require(expiresAt <= 0L || expiresAt > System.currentTimeMillis()) { "Story expired." }
            check(pending.renameTo(output)) { "Downloaded media could not be saved." }
            metadata.edit().putLong("expiry:$key", expiresAt).apply()
            return output
        } finally { pending.delete() }
    }

    private fun exportOnce(key: String, file: File, mime: String) {
        if (metadata.contains("gallery:$key")) return // Also respects a user's later manual gallery deletion.
        if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) return
        val name = "Tiome_${key.take(24)}.${extension(mime)}"
        if (Build.VERSION.SDK_INT >= 29) {
            val collection = if (mime.startsWith("video/")) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val resolver = context.contentResolver
            val uri = resolver.insert(collection, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Tiome")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }) ?: return
            try {
                resolver.openOutputStream(uri)?.use { output -> file.inputStream().use { it.copyTo(output) } } ?: error("Gallery output unavailable.")
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                metadata.edit().putString("gallery:$key", uri.toString()).apply()
            } catch (error: Throwable) { resolver.delete(uri, null, null); throw error }
        } else {
            @Suppress("DEPRECATION") val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Tiome").apply { mkdirs() }
            val target = File(folder, name)
            file.copyTo(target, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(mime), null)
            metadata.edit().putString("gallery:$key", Uri.fromFile(target).toString()).apply()
        }
    }

    fun galleryUri(owner: String, url: String): Uri? = metadata.getString("gallery:${key(owner, url)}", null)?.let(Uri::parse)

    suspend fun remove(owner: String, url: String, mime: String) = withContext(Dispatchers.IO) {
        val key = key(owner, url)
        synchronized(inFlight) { inFlight.remove(key)?.cancel() }
        file(key, mime).delete()
        metadata.edit().remove("expiry:$key").apply()
    }

    private fun key(owner: String, url: String): String = sha("$owner|$url")
    private fun file(key: String, mime: String): File = File(directory, "$key.${extension(mime)}")
    private fun extension(mime: String) = when (mime) {
        "image/png" -> "png"; "image/webp" -> "webp"; "video/webm" -> "webm"; "audio/mpeg" -> "mp3"
        else -> if (mime.startsWith("video/")) "mp4" else if (mime.startsWith("audio/")) "m4a" else "jpg"
    }
    private fun sha(value: String): String = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        @Volatile private var instance: NativeDownloadedMedia? = null
        fun get(context: Context): NativeDownloadedMedia = instance ?: synchronized(this) { instance ?: NativeDownloadedMedia(context.applicationContext).also { instance = it } }
    }
}
