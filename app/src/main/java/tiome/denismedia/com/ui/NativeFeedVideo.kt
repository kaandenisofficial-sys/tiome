package tiome.denismedia.com.ui

import android.view.ViewTreeObserver
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner

internal fun nativeFeedVideoFocused(allowed: Boolean, resumed: Boolean, windowFocused: Boolean, visibleFraction: Float): Boolean =
    allowed && resumed && windowFocused && visibleFraction.isFinite() && visibleFraction >= .8f

/** Feed-only controls. Scrolling, overlays and leaving the app never keep its audio playing. */
@Composable
internal fun NativeFeedVideo(url: String, id: String, modifier: Modifier, playbackAllowed: Boolean = true) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val view = LocalView.current
    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var windowFocused by remember { mutableStateOf(view.hasWindowFocus()) }
    var visibleFraction by remember(url) { mutableFloatStateOf(0f) }
    var playing by remember(url) { mutableStateOf(false) }
    val focused = nativeFeedVideoFocused(playbackAllowed, resumed, windowFocused, visibleFraction)
    DisposableEffect(lifecycle, view) {
        val observer = object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) { resumed = true }
            override fun onPause(owner: LifecycleOwner) { resumed = false; playing = false }
        }
        val windowObserver = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            windowFocused = hasFocus
            if (!hasFocus) playing = false
        }
        lifecycle.addObserver(observer)
        val tree = view.viewTreeObserver
        tree.addOnWindowFocusChangeListener(windowObserver)
        onDispose {
            lifecycle.removeObserver(observer)
            if (tree.isAlive) tree.removeOnWindowFocusChangeListener(windowObserver)
        }
    }
    LaunchedEffect(focused) { if (!focused) playing = false }
    Box(modifier.onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInWindow()
        visibleFraction = if (coordinates.size.height == 0 || coordinates.size.width == 0) 0f
            else minOf(bounds.height / coordinates.size.height, bounds.width / coordinates.size.width).coerceIn(0f, 1f)
    }.testTag("feed-video-$id")) {
        NativeVideoPlayer(url, Modifier.fillMaxSize(), autoPlay = playing && focused,
            showControls = false, loop = true, paused = !playing || !focused)
        IconButton(onClick = { if (focused) playing = !playing }, enabled = focused,
            modifier = Modifier.align(Alignment.Center).size(48.dp).background(Color.Black.copy(alpha = .55f), CircleShape)
                .testTag("feed-video-toggle-$id")) {
            TiomeLucide(if (playing && focused) "pause" else "play", Modifier.size(24.dp), Color.White,
                description = tr(if (playing && focused) "Duraklat" else "Oynat"))
        }
    }
}
