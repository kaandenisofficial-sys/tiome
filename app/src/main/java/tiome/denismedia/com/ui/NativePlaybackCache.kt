package tiome.denismedia.com.ui

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/** Media3 cache: playback starts from the network immediately and fills local cache in parallel. */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
object NativePlaybackCache {
    @Volatile private var cache: SimpleCache? = null

    private fun cache(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(context.applicationContext.cacheDir, "tiome-media-playback"),
            LeastRecentlyUsedCacheEvictor(240L * 1024L * 1024L),
        ).also { cache = it }
    }

    private fun cacheDataSourceFactory(context: Context): CacheDataSource.Factory {
        val upstream = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(20_000)
            .setAllowCrossProtocolRedirects(true)
        val localAwareUpstream = DefaultDataSource.Factory(context.applicationContext, upstream)
        return CacheDataSource.Factory()
            .setCache(cache(context))
            .setUpstreamDataSourceFactory(localAwareUpstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun mediaSourceFactory(context: Context): DefaultMediaSourceFactory {
        return DefaultMediaSourceFactory(cacheDataSourceFactory(context))
    }

    /** Reuses already streamed bytes rather than starting a second uncached HTTP download. */
    suspend fun copyDownloadedBytes(url: String, context: Context, destination: File) = withContext(Dispatchers.IO) {
        val source = cacheDataSourceFactory(context).createDataSource()
        try {
            val length = source.open(DataSpec.Builder().setUri(url).build())
            val available = android.os.StatFs(destination.parentFile!!.absolutePath).availableBytes
            require(length < 0L || available > length + 20L * 1024L * 1024L) { "Insufficient local storage." }
            destination.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    coroutineContext.ensureActive()
                    val count = source.read(buffer, 0, buffer.size)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
            }
        } finally { source.close() }
    }

    suspend fun prefetch(url: String, context: Context, bytes: Long = 2L * 1024L * 1024L) = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return@withContext
        runCatching {
            val dataSpec = DataSpec.Builder()
                .setUri(url)
                .setLength(bytes.coerceAtLeast(256L * 1024L))
                .build()
            CacheWriter(cacheDataSourceFactory(context).createDataSource(), dataSpec, null, null).cache()
        }
    }
}
