package tiome.denismedia.com.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import java.io.File

private object ThumbnailCache {
    private var loader: ImageLoader? = null
    @Synchronized fun get(context: Context): ImageLoader = loader ?: ImageLoader.Builder(context.applicationContext)
        .components { add(VideoFrameDecoder.Factory()) }
        .memoryCache { MemoryCache.Builder(context).maxSizeBytes(8 * 1024 * 1024).build() }
        .diskCache { DiskCache.Builder().directory(File(context.cacheDir, "tiome-video-thumbnails")).maxSizeBytes(192L * 1024L * 1024L).build() }
        .decoderDispatcher(Dispatchers.IO.limitedParallelism(1))
        .fetcherDispatcher(Dispatchers.IO.limitedParallelism(2))
        .crossfade(false).build().also { loader = it }
}

/** A cached still frame, not an active decoder/player behind every chat bubble. */
@Composable
internal fun NativeVideoThumbnail(url: String, modifier: Modifier) {
    val context = LocalContext.current
    val request = remember(url) { ImageRequest.Builder(context).data(url).size(240, 320).memoryCacheKey("video-still:$url").diskCacheKey(url).build() }
    AsyncImage(model = request, contentDescription = tr("Video"), modifier = modifier, imageLoader = ThumbnailCache.get(context), contentScale = ContentScale.Crop)
}
