@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package tiome.denismedia.com.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import tiome.denismedia.com.data.prepareNativeComposerMedia
import java.io.File

/** Shared 1.8.93 story/message camera, shutter gestures and media preview. */
@Composable
internal fun NativeMediaComposer(
    chatName: String? = null,
    busy: Boolean,
    onClose: () -> Unit,
    onShare: (Uri, Int, (Boolean) -> Unit) -> Unit,
    initialMedia: Uri? = null,
    offlinePreview: Boolean = false,
    shareLabel: String? = null,
    feed: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(initialMedia) }
    var video by remember { mutableStateOf(false) }
    var preparing by remember { mutableStateOf(false) }
    var cameraGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var ready by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(0) }
    var start by remember { mutableIntStateOf(0) }
    var stop by remember { mutableIntStateOf(0) }
    var photo by remember { mutableIntStateOf(0) }
    var front by remember { mutableStateOf(false) }
    var mirrored by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var attempt by remember { mutableIntStateOf(0) }
    var viewLimit by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    var preparationJob by remember { mutableStateOf<Job?>(null) }
    val currentRecording by rememberUpdatedState(recording)
    val currentReady by rememberUpdatedState(ready)
    val currentZoom by rememberUpdatedState(zoom)
    val currentClose by rememberUpdatedState(onClose)
    val currentShare by rememberUpdatedState(onShare)
    val currentBusy by rememberUpdatedState(busy)
    BackHandler(enabled = !busy) { currentClose() }

    fun choose(uri: Uri) {
        preparationJob?.cancel()
        preparationJob = scope.launch {
            preparing = true; error = ""
            try {
                val prepared = prepareNativeComposerMedia(context, uri)
                selected = prepared.uri; video = prepared.video
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = failure.message ?: "Video kaydı tamamlanamadı." }
            finally { preparing = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::choose) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        cameraGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!cameraGranted) error = "Kamera/Mikrofon cihaz erişimi reddedildi veya hata oluştu."
        else { ready = false; attempt += 1; error = "" }
    }
    LaunchedEffect(Unit) {
        if (offlinePreview) ready = true
        if (!offlinePreview && selected == null && !cameraGranted) permission.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        if (initialMedia != null) video = context.contentResolver.getType(initialMedia).orEmpty().startsWith("video/") || initialMedia.lastPathSegment.orEmpty().endsWith(".mp4")
    }
    DisposableEffect(Unit) {
        onDispose {
            val local = selected
            if (local?.scheme == "file" && !submitted) local.path?.let(::File)?.takeIf { it.parentFile == context.cacheDir && it.name.startsWith("tiome-") }?.delete()
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).testTag("media-composer").semantics { testTagsAsResourceId = true }) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xE627272A), Color.Black))))
        if (selected != null) {
            if (video) {
                if (feed) NativeFeedVideo(selected.toString(), "camera-preview", Modifier.fillMaxSize(), playbackAllowed = !busy)
                else NativeVideoPlayer(selected.toString(), Modifier.fillMaxSize(), autoPlay = true, showControls = false, muted = false, loop = true, paused = busy)
            }
            else {
                AsyncImage(selected, null, Modifier.fillMaxSize().blur(24.dp), contentScale = ContentScale.Crop, alpha = .45f)
                AsyncImage(selected, tr("Medya önizlemesi"), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        } else if (offlinePreview) {
            AsyncImage("android.resource://${context.packageName}/drawable/parity_portrait", null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        } else if (cameraGranted) {
            key(attempt) {
                NativeStoryVideoCamera(
                    modifier = Modifier.fillMaxSize().pointerInput(recording) { detectTapGestures(onDoubleTap = { if (!currentRecording) { ready = false; front = !front } }) }
                        .pointerInput(Unit) { detectTransformGestures { _, _, scale, _ -> zoom = (currentZoom * scale).coerceIn(1f, 8f) } },
                    startRequest = start, stopRequest = stop, capturePhotoRequest = photo, frontFacing = front, mirrored = mirrored, zoom = zoom,
                    onReady = { ready = true }, onRecordingChanged = { recording = it }, onDurationChanged = { seconds = it },
                    onRecorded = ::choose, onPhotoCaptured = ::choose, onError = { error = it; ready = false },
                )
            }
        }
        if (!ready && selected == null && !preparing) Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (error.isEmpty()) FlameLoader(48.dp, Color.White)
            Text(tr(error.ifBlank { "Kamera hazırlanıyor..." }), color = Color(0xFFD4D4D8), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
            if (error.isNotBlank()) Text(tr("Yeniden Çek"), Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .15f)).clickable {
                permission.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
            }.padding(horizontal = 20.dp, vertical = 12.dp), color = Color.White)
        }
        Row(Modifier.fillMaxWidth().testTag("media-composer-header").background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .7f), Color.Transparent)))
            .then(if (feed) Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top)) else Modifier)
            .padding(start = 20.dp, end = 20.dp, top = if (feed) 0.dp else 40.dp, bottom = 96.dp), verticalAlignment = Alignment.CenterVertically) {
            ComposerIcon("arrow-left", tr("Geri"), 44, 20, .35f, enabled = !busy) { currentClose() }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr(if (feed) "Akış" else if (chatName == null) "Hikaye" else "Mesaj").uppercase(tiomeUiLocale()), style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.2.sp), color = Color.White.copy(alpha = .6f))
                Text(tr(if (chatName == null) "Fotoğraf veya Video Paylaş" else "Fotoğraf veya Video Gönder"), style = MaterialTheme.typography.headlineSmall.copy(fontSize = 18.sp, lineHeight = 28.sp, letterSpacing = (-.27).sp), color = Color.White, textAlign = TextAlign.Center)
                if (recording) Text("$seconds / 15 ${tr("sn")}", color = Color(0xFFD4D4D4), fontSize = 12.sp)
            }
            ComposerIcon(if (selected != null) "x" else "switch-camera", tr(if (selected != null) "Önizlemeyi kapat" else "Kamerayı değiştir"), 44, 20, .35f, enabled = !busy && !recording) {
                if (selected != null) { selected = null; video = false; error = ""; ready = false; attempt += 1 }
                else { ready = false; front = !front; zoom = 1f }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (selected != null) {
                if (error.isNotBlank()) Text(tr(error), color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = .85f)).padding(16.dp))
                if (chatName != null) {
                    Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = .48f)).border(1.dp, Color.White.copy(alpha = .15f), CircleShape).padding(7.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 0).forEach { limit ->
                            val active = viewLimit == limit
                            Box(Modifier.size(44.dp).clip(CircleShape).background(if (active) Color.White else Color.White.copy(alpha = .1f)).border(1.dp, Color.White.copy(alpha = if (active) 1f else .1f), CircleShape).clickable(enabled = !busy, role = Role.Button) { viewLimit = limit }, contentAlignment = Alignment.Center) {
                                if (limit == 0) TiomeLucide("infinity", Modifier.size(20.dp), if (active) Color.Black else Color.White, description = tr("Sınırsız görüntüleme"))
                                else Text("$limit", color = if (active) Color.Black else Color.White, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp))
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                Row(Modifier.fillMaxWidth().height(54.dp).clip(CircleShape).background(Color.Black).border(1.dp, Color(0xFF525252), CircleShape).clickable(enabled = !busy && !preparing, role = Role.Button) {
                    selected?.let { uri -> currentShare(uri, viewLimit) { success -> if (success) { submitted = true; currentClose() } else error = "Gönderilemedi, tekrar dene." } }
                }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    if (busy) FlameLoader(20.dp, Color.White) else TiomeLucide("send", Modifier.size(20.dp), Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(if (shareLabel != null) tr(shareLabel) else if (chatName == null) tr("Hikayende Paylaş") else tr("{{name}} adlı kişiye gönder", "name" to chatName), color = Color.White, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, lineHeight = 24.sp))
                }
            } else {
                Text(tr("Dokun: fotoğraf • Basılı tut: en fazla 15 sn video • Yukarı/aşağı: zoom"), color = Color.White.copy(alpha = .75f), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(36.dp)).background(Color.Black.copy(alpha = .42f)).border(1.dp, Color.White.copy(alpha = .15f), RoundedCornerShape(36.dp)).padding(horizontal = 17.dp, vertical = 21.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
                    ComposerIcon("image", tr("Galeriden medya seç"), 56, 24, .15f, enabled = !recording && !preparing) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
                    Box(Modifier.size(80.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape).padding(8.dp).pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            var held = false
                            val originY = down.position.y
                            val originZoom = currentZoom
                            val hold = scope.launch { delay(280L); if (currentReady && !currentBusy) { held = true; start += 1 } }
                            try {
                                do {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (held) zoom = (originZoom + (originY - change.position.y) / 260.dp.toPx() * 7f).coerceIn(1f, 8f)
                                    change.consume()
                                } while (event.changes.any { it.id == down.id && it.pressed })
                            } finally {
                                hold.cancel()
                                if (held) stop += 1 else if (currentReady && !currentBusy) photo += 1
                            }
                        }
                    }, contentAlignment = Alignment.Center) {
                        Box(if (recording) Modifier.size(32.dp).background(Color(0xFF737373), RoundedCornerShape(9.dp)) else Modifier.fillMaxSize().background(Color.White, CircleShape))
                    }
                    ComposerIcon("switch-camera", tr("Kamerayı değiştir"), 56, 24, .15f, enabled = !recording && !preparing) { ready = false; front = !front; zoom = 1f }
                    ComposerIcon("flip-horizontal-2", tr(if (mirrored) "Aynayı kapat" else "Ayna görüntüsünü aç"), 56, 24, .15f, selected = mirrored, enabled = !recording && !preparing) { mirrored = !mirrored }
                }
            }
        }
        if (preparing || (busy && video)) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .7f)).pointerInput(Unit) { awaitEachGesture { do { val event = awaitPointerEvent(); event.changes.forEach { it.consume() } } while (event.changes.any { it.pressed }) } }, contentAlignment = Alignment.Center) {
            Column(Modifier.clip(RoundedCornerShape(28.dp)).background(Color(0xFF171717)).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                FlameLoader(44.dp, Color.White)
                Text(tr(if (preparing) "Video ve ses hazırlanıyor..." else "Video gönderiliyor..."), color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ComposerIcon(icon: String, label: String, size: Int, iconSize: Int, alpha: Float, selected: Boolean = false, enabled: Boolean = true, action: () -> Unit) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(if (selected) Color.White else if (size == 44) Color.Black.copy(alpha = alpha) else Color.White.copy(alpha = alpha)).then(if (size == 44) Modifier.border(1.dp, Color.White.copy(alpha = .1f), CircleShape) else Modifier).clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = action), contentAlignment = Alignment.Center) {
        TiomeLucide(icon, Modifier.size(iconSize.dp), if (selected) Color.Black else Color.White, description = label)
    }
}
