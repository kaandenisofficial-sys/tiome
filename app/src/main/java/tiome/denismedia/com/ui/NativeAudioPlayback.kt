@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
package tiome.denismedia.com.ui

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import java.util.UUID

private val activeVoicePlayback = MutableStateFlow<String?>(null)

/** One active voice player. Immutable bytes use Media3's shared disk cache. */
@Composable
internal fun NativeAudioMessagePlayer(url: String, modifier: Modifier, compact: Boolean, mine: Boolean, playbackAllowed: Boolean = true) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val id = remember(url) { UUID.randomUUID().toString() }
    var player by remember(url) { mutableStateOf<ExoPlayer?>(null) }
    var playing by remember(url) { mutableStateOf(false) }
    var loading by remember(url) { mutableStateOf(false) }
    var playbackError by remember(url) { mutableStateOf(false) }
    var position by remember(url) { mutableStateOf(0L) }
    var duration by remember(url) { mutableStateOf(0L) }
    val active by activeVoicePlayback.collectAsState()
    LaunchedEffect(active, player) { if (active != id) player?.pause() }
    LaunchedEffect(playbackAllowed) {
        if (!playbackAllowed) {
            player?.pause()
            if (activeVoicePlayback.value == id) activeVoicePlayback.value = null
            playing = false; loading = false
        }
    }
    DisposableEffect(player, lifecycle) {
        val instance = player
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlaybackStateChanged(state: Int) {
                loading = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) duration = instance?.duration?.coerceAtLeast(0L) ?: 0L
                if (state == Player.STATE_ENDED) { playing = false; position = 0; if (activeVoicePlayback.value == id) activeVoicePlayback.value = null }
            }
            override fun onPlayerError(error: PlaybackException) { loading = false; playing = false; playbackError = true }
        }
        val observer = object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) { instance?.pause(); if (activeVoicePlayback.value == id) activeVoicePlayback.value = null }
        }
        instance?.addListener(listener); lifecycle.addObserver(observer)
        if (instance != null) { playing = instance.isPlaying; loading = instance.playbackState == Player.STATE_BUFFERING; duration = instance.duration.coerceAtLeast(0L) }
        onDispose {
            instance?.removeListener(listener); instance?.release(); lifecycle.removeObserver(observer)
            // The initial null-player effect is replaced on first play. It does
            // not own a player and must not clear the newly claimed active ID.
            if (instance != null && activeVoicePlayback.value == id) activeVoicePlayback.value = null
        }
    }
    LaunchedEffect(player, playing) {
        while (isActive && playing) { position = player?.currentPosition?.coerceAtLeast(0L) ?: 0L; duration = player?.duration?.coerceAtLeast(0L) ?: 0L; delay(250L) }
    }
    Row(modifier.padding(vertical = if (compact) 6.dp else 0.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 8.dp)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(36.dp).clip(CircleShape).background(if (!compact) Color(0xFF737373) else if (mine) Color.White else Color.Black).clickable(enabled = playbackAllowed && !loading, role = androidx.compose.ui.semantics.Role.Button, onClick = {
            if (playing) { player?.pause(); if (activeVoicePlayback.value == id) activeVoicePlayback.value = null }
            else {
                playbackError = false; loading = true; activeVoicePlayback.value = id
                val instance = player ?: ExoPlayer.Builder(context).setMediaSourceFactory(NativePlaybackCache.mediaSourceFactory(context)).build().also { player = it }
                if (instance.mediaItemCount == 0 || instance.playerError != null) { instance.setMediaItem(MediaItem.fromUri(Uri.parse(url))); instance.prepare() }
                if (instance.playbackState == Player.STATE_ENDED) instance.seekTo(0)
                instance.play()
            }
        })) {
            val tint = if (compact && mine) Color.Black else Color.White
            if (loading) FlameLoader(16.dp, tint) else TiomeLucide(if (playing) "pause" else "play", Modifier.size(16.dp), tint, description = tr(if (playing) "Önizlemeyi duraklat" else "Ses kaydını önizle"))
        }
        Column(Modifier.weight(1f)) {
            if (playbackError) Text(tr("Ses kaydı oynatılamadı. Bağlantını kontrol edip tekrar dene."), fontSize = 10.sp, lineHeight = 14.sp)
            else {
                val progress = if (duration > 0) position.toFloat() / duration else 0f
                Canvas(Modifier.fillMaxWidth().height(28.dp)) {
                    for (bar in 0 until 30) {
                        val height = ((bar * 17 + 11) % 7 + 1) * 4.dp.toPx()
                        val x = bar * size.width / 30
                        drawLine(if (mine) Color.White.copy(alpha = if (bar / 30f < progress) 1f else .55f) else Color(0xFF71717A), Offset(x, (size.height - height) / 2), Offset(x, (size.height + height) / 2), 2.dp.toPx(), StrokeCap.Round)
                    }
                }
                Text("${(if (playing) position else duration) / 60_000}:${((if (playing) position else duration) / 1000 % 60).toString().padStart(2, '0')}", fontSize = 10.sp, lineHeight = 15.sp, color = if (mine) Color.White.copy(alpha = .75f) else Color(0xFFA1A1AA))
            }
        }
    }
}
