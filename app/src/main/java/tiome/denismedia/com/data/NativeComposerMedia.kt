@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
package tiome.denismedia.com.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.coroutineContext

data class NativePreparedMedia(val uri: Uri, val video: Boolean)

/** Long gallery clips retain encoded frames/audio, trimmed together to 15 seconds. */
suspend fun prepareNativeComposerMedia(context: Context, uri: Uri): NativePreparedMedia = withContext(Dispatchers.IO) {
    val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
    val video = mime.startsWith("video/") || uri.lastPathSegment.orEmpty().lowercase().let { it.endsWith(".mp4") || it.endsWith(".webm") || it.endsWith(".mov") }
    if (!video) return@withContext NativePreparedMedia(uri, false)
    // Manufacturer profiles can contain AMR or HEVC. Normalize only incompatible
    // tracks; H.264 frames are copied without decoding when only audio needs AAC.
    val normalized = if (requiresCompatibleTracks(context, uri)) normalizeCompatibleTracks(context, uri) else uri
    try {
        prepareCompatibleVideo(context, normalized)
    } catch (error: Throwable) {
        if (normalized != uri) File(normalized.path.orEmpty()).delete()
        throw error
    }
}

private fun requiresCompatibleTracks(context: Context, uri: Uri): Boolean {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(context, uri, null)
        return (0 until extractor.trackCount).any { index ->
            val mime = extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME).orEmpty()
            (mime.startsWith("video/") && mime != MimeTypes.VIDEO_H264) ||
                (mime.startsWith("audio/") && mime != MimeTypes.AUDIO_AAC)
        }
    } finally { extractor.release() }
}

private suspend fun normalizeCompatibleTracks(context: Context, uri: Uri): Uri = withContext(Dispatchers.Main.immediate) {
    val output = File(context.cacheDir, "tiome-compatible-${UUID.randomUUID()}.mp4")
    val handler = Handler(Looper.getMainLooper())
    try {
        withTimeout(30_000L) {
            suspendCancellableCoroutine { continuation ->
                val transformer = Transformer.Builder(context.applicationContext)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setEncoderFactory(DefaultEncoderFactory.Builder(context.applicationContext)
                        .setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(80_000).build())
                        .build())
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (continuation.isActive) continuation.resume(Uri.fromFile(output)) else output.delete()
                        }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            output.delete()
                            if (continuation.isActive) continuation.resumeWithException(IllegalStateException("Video kaydı tamamlanamadı.", exportException))
                        }
                    }).build()
                continuation.invokeOnCancellation {
                    val cancel = Runnable { transformer.cancel(); output.delete() }
                    if (Looper.myLooper() == Looper.getMainLooper()) cancel.run() else handler.post(cancel)
                }
                // Do not decode minutes of a gallery clip when only 15 seconds are shared.
                val item = MediaItem.Builder().setUri(uri).setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder().setEndPositionMs(15_000L).build()
                ).build()
                // At 8 kHz AAC encoder padding is hundreds of milliseconds.
                // Resample to the existing app's 44.1 kHz target; no video effects
                // means compatible H.264 samples stay encoded and retain their PTS.
                val resampler = SonicAudioProcessor().apply { setOutputSampleRateHz(44_100) }
                val edited = EditedMediaItem.Builder(item).setEffects(Effects(listOf(resampler), emptyList())).build()
                try { transformer.start(edited, output.absolutePath) }
                catch (error: Exception) { transformer.cancel(); output.delete(); if (continuation.isActive) continuation.resumeWithException(error) }
            }
        }
    } catch (error: Throwable) { output.delete(); throw error }
}

private suspend fun prepareCompatibleVideo(context: Context, uri: Uri): NativePreparedMedia {
    val retriever = MediaMetadataRetriever()
    val duration: Long
    val rotation: Int
    try {
        retriever.setDataSource(context, uri)
        duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
    } finally { retriever.release() }
    require(duration > 0) { "Video kaydı tamamlanamadı." }
    val size = if (uri.scheme == "file") File(uri.path.orEmpty()).length() else context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
    if (duration <= 15_250L) {
        require(size <= 12L * 1024L * 1024L) { "Video 12 MB sınırını aşıyor." }
        return NativePreparedMedia(uri, true)
    }
    val output = File(context.cacheDir, "tiome-trim-${UUID.randomUUID()}.mp4")
    val extractor = MediaExtractor()
    var muxer: MediaMuxer? = null
    var started = false
    try {
        extractor.setDataSource(context, uri, null)
        muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).apply { setOrientationHint(rotation) }
        val tracks = mutableMapOf<Int, Int>()
        var maxInputSize = 2 * 1024 * 1024
        for (index in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(index)
            val type = format.getString(MediaFormat.KEY_MIME).orEmpty()
            if (type.startsWith("video/") || type.startsWith("audio/")) {
                tracks[index] = muxer.addTrack(format)
                extractor.selectTrack(index)
                if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) maxInputSize = maxOf(maxInputSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
            }
        }
        require(tracks.isNotEmpty()) { "Video kaydı tamamlanamadı." }
        muxer.start(); started = true
        val buffer = ByteBuffer.allocateDirect(maxInputSize.coerceAtMost(16 * 1024 * 1024))
        val info = MediaCodec.BufferInfo()
        val sampleCounts = mutableMapOf<Int, Int>()
        while (extractor.sampleTrackIndex >= 0) {
            coroutineContext.ensureActive()
            val time = extractor.sampleTime
            if (time >= 15_000_000L) break
            // AAC encoder priming commonly starts before zero. Skip priming,
            // not the whole file: its negative PTS is not an end-of-stream.
            if (time < 0L) { extractor.advance(); continue }
            buffer.clear()
            val count = extractor.readSampleData(buffer, 0)
            if (count < 0) break
            info.set(0, count, extractor.sampleTime, if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
            tracks[extractor.sampleTrackIndex]?.let { muxer.writeSampleData(it, buffer, info) }
            sampleCounts[extractor.sampleTrackIndex] = (sampleCounts[extractor.sampleTrackIndex] ?: 0) + 1
            extractor.advance()
        }
        muxer.stop(); started = false
        require(tracks.keys.all { (sampleCounts[it] ?: 0) > 0 }) { "Video kaydı tamamlanamadı." }
        require(output.length() in 1L..12L * 1024L * 1024L) { "Video 12 MB sınırını aşıyor." }
        return NativePreparedMedia(Uri.fromFile(output), true)
    } catch (error: Throwable) { output.delete(); throw error }
    finally { if (started) runCatching { muxer?.stop() }; muxer?.release(); extractor.release() }
}
