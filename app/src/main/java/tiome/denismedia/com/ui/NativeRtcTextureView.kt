package tiome.denismedia.com.ui

import android.content.Context
import android.graphics.SurfaceTexture
import android.view.TextureView
import org.webrtc.EglBase
import org.webrtc.EglRenderer
import org.webrtc.GlRectDrawer
import org.webrtc.VideoTrack
import java.util.concurrent.atomic.AtomicBoolean

/** Part of the view hierarchy: video cannot end up behind the Compose/dialog window. */
internal class NativeRtcTextureView(context: Context, eglContext: EglBase.Context) :
    TextureView(context), TextureView.SurfaceTextureListener {
    private val renderer = EglRenderer("TiomeCallTexture")
    private var track: VideoTrack? = null
    private var released = false
    private var boundMirror: Boolean? = null
    private val firstFrame = AtomicBoolean(false)
    var onFirstFrame: (() -> Unit)? = null
    internal var renderBufferSize = 0 to 0
        private set

    init {
        // Every WebRTC frame is opaque. Transparent textures invite an extra
        // composition pass and reveal the black window during surface updates.
        isOpaque = true
        renderer.init(eglContext, EglBase.CONFIG_PLAIN, GlRectDrawer())
        renderer.addRenderListener {
            if (firstFrame.compareAndSet(false, true)) post { if (!released) onFirstFrame?.invoke() }
        }
        surfaceTextureListener = this
    }

    fun bind(next: VideoTrack, mirror: Boolean) {
        if (released) return
        if (boundMirror != mirror) {
            renderer.setMirror(mirror)
            boundMirror = mirror
        }
        if (track === next) return
        track?.let { runCatching { it.removeSink(renderer) } }
        firstFrame.set(false)
        // Keep the last rendered frame while rebinding/switching tracks. Clearing
        // here produces a black flash before the replacement's first frame.
        track = next
        next.addSink(renderer)
    }

    fun release() {
        if (released) return
        released = true
        track?.let { runCatching { it.removeSink(renderer) } }
        track = null
        onFirstFrame = null
        renderer.release()
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        if (!released) {
            resizeBuffer(surface, width, height)
            renderer.setLayoutAspectRatio(width.toFloat() / height.coerceAtLeast(1))
            renderer.createEglSurface(surface)
        }
    }
    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        if (!released) {
            resizeBuffer(surface, width, height)
            renderer.setLayoutAspectRatio(width.toFloat() / height.coerceAtLeast(1))
        }
    }
    private fun resizeBuffer(surface: SurfaceTexture, width: Int, height: Int) {
        val size = nativeRtcSurfaceSize(width, height)
        if (size == renderBufferSize) return
        surface.setDefaultBufferSize(size.first, size.second)
        renderBufferSize = size
    }
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        if (released) return true
        // Release after the render thread has stopped using this texture, without blocking UI.
        renderer.releaseEglSurface { surface.release() }
        return false
    }
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
}
