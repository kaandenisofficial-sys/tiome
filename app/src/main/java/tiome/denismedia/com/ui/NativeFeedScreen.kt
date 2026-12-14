@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package tiome.denismedia.com.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import kotlinx.coroutines.*
import tiome.denismedia.com.NativeFeedController
import tiome.denismedia.com.data.NativeFeedPost
import tiome.denismedia.com.data.NativeProfile
import tiome.denismedia.com.data.NativeVoiceRecorder
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NativeFeedScreen(profile: NativeProfile?, controller: NativeFeedController, onShare: (NativeFeedPost) -> Unit, popup: Boolean = false, visible: Boolean = true, stories: (@Composable () -> Unit)? = null, onAuthor: (NativeFeedPost) -> Unit = {}, onNewPost: (() -> Unit)? = null) {
    val state by controller.state.collectAsState()
    val list = rememberLazyListState()
    val lifecycle = LocalLifecycleOwner.current
    var composing by rememberSaveable { mutableStateOf(false) }
    var editingJson by rememberSaveable { mutableStateOf<String?>(null) }
    val editing = remember(editingJson) { editingJson?.let { com.google.gson.Gson().fromJson(it, NativeFeedPost::class.java) } }
    var menu by remember { mutableStateOf<NativeFeedPost?>(null) }
    var deleting by remember { mutableStateOf<NativeFeedPost?>(null) }
    LaunchedEffect(profile?.id) { profile?.id?.let(controller::activate) }
    DisposableEffect(controller, lifecycle, visible) {
        val observer = object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) { controller.setVisible(visible) }
            override fun onPause(owner: LifecycleOwner) { controller.setVisible(false) }
        }
        lifecycle.lifecycle.addObserver(observer)
        controller.setVisible(visible && lifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
        onDispose { lifecycle.lifecycle.removeObserver(observer); controller.setVisible(false) }
    }
    BackHandler(enabled = state.own && !popup && !composing) { controller.setOwn(false) }
    LaunchedEffect(list, state.own) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { index ->
            if (index >= list.layoutInfo.totalItemsCount - 3) controller.loadMore()
        }
    }
    Box(Modifier.fillMaxSize().testTag(if (popup) "own-posts-list" else "feed-page")) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = if (popup) 94.dp else 160.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!popup && stories != null) item("stories") { stories() }
            if (state.loading && state.posts.isEmpty()) item("loading") { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { FlameLoader(44.dp) } }
            if (!state.loading && state.posts.isEmpty()) item("empty") {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TiomeLucide("newspaper", Modifier.size(36.dp))
                    Text(tr(if (state.own) "Henüz bir gönderin yok" else "Henüz gönderi yok"), textAlign = TextAlign.Center)
                }
            }
            items(state.posts, key = { it.id }) { post ->
                NativeFeedPostCard(post, onMenu = { menu = post }, onShare = { onShare(post) },
                    playbackAllowed = visible && !composing && menu == null && deleting == null,
                    onLike = { controller.toggleLike(post) }, likeBusy = post.id in state.likingIds, onAuthor = { onAuthor(post) })
            }
            if (state.loadingMore) item("next-page") { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { FlameLoader(24.dp) } }
            if (state.hasMore && state.posts.isEmpty() && !state.loadingMore && !state.loading) item("continue") {
                TextButton(onClick = controller::loadMore, modifier = Modifier.fillMaxWidth()) { Text(tr("Daha fazla göster")) }
            }
            if (state.error != null) item("error") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(tr(state.error.orEmpty()), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    TextButton(onClick = { controller.refresh() }) { Text(tr("Tekrar Dene")) }
                }
            }
        }
        Row(Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = if (popup) 22.dp else 98.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallFloatingActionButton(onClick = { controller.refresh() }, containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface, modifier = Modifier.testTag("feed-refresh")) { TiomeLucide("refresh-cw", Modifier.size(19.dp), description = tr("Yenile")) }
            FloatingActionButton(onClick = { if (onNewPost != null) onNewPost() else { editingJson = null; composing = true } }, containerColor = Color.White, contentColor = Color.Black, shape = CircleShape, modifier = Modifier.testTag("feed-add")) { TiomeLucide("plus", Modifier.size(24.dp), Color.Black, description = tr("Gönderi ekle")) }
        }
    }
    if (menu != null) {
        val post = menu!!
        ModalBottomSheet(onDismissRequest = { menu = null }, containerColor = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)) {
            Column(Modifier.fillMaxWidth().semantics { testTagsAsResourceId = true }.padding(horizontal = 24.dp).padding(bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("Gönderi"), style = MaterialTheme.typography.headlineSmall)
                TextButton(onClick = { menu = null; onShare(post) }, modifier = Modifier.fillMaxWidth().testTag("feed-share")) { Text(tr("Paylaş")) }
                if (post.ownerUid == profile?.id) {
                    TextButton(onClick = { menu = null; editingJson = com.google.gson.Gson().toJson(post); composing = true }, modifier = Modifier.fillMaxWidth().testTag("feed-edit")) { Text(tr("Düzenle")) }
                    TextButton(onClick = { menu = null; deleting = post }, modifier = Modifier.fillMaxWidth().testTag("feed-delete")) { Text(tr("Sil")) }
                }
            }
        }
    }
    if (deleting != null) AlertDialog(modifier = Modifier.semantics { testTagsAsResourceId = true }, onDismissRequest = { if (!state.sending) deleting = null }, title = { Text(tr("Gönderiyi sil?")) }, text = { Text(tr("Bu gönderi kalıcı olarak silinecek.")) },
        confirmButton = { TextButton(enabled = !state.sending, onClick = { deleting?.let { controller.delete(it) { deleting = null } } }, modifier = Modifier.testTag("feed-confirm-delete")) { if (state.sending) FlameLoader(18.dp) else Text(tr("Sil")) } },
        dismissButton = { TextButton(enabled = !state.sending, onClick = { deleting = null }) { Text(tr("İptal")) } })
    if (composing) NativeFeedComposer(editing, state.sending, state.error, onClose = { if (!state.sending) { controller.discardDraft(); composing = false; editingJson = null } },
        onPublish = { text, uri, voice, removed -> controller.publish(text, editing, uri, voice, removed) { composing = false; editingJson = null } })
}

@Composable
internal fun NativeCreatePostPopup(controller: NativeFeedController, onClose: () -> Unit) {
    val state by controller.state.collectAsState()
    NativeFeedComposer(previous = null, busy = state.sending, serverError = state.error,
        onClose = { if (!state.sending) { controller.discardDraft(); onClose() } },
        onPublish = { text, uri, voice, removed -> controller.publish(text, null, uri, voice, removed, onClose) })
}

@Composable
internal fun NativeOwnPostsPopup(profile: NativeProfile?, controller: NativeFeedController, onClose: () -> Unit, onShare: (NativeFeedPost) -> Unit, visible: Boolean = true) {
    val state by controller.state.collectAsState()
    BackHandler { if (!state.sending) onClose() }
    Box(Modifier.fillMaxSize().testTag("own-posts-popup").semantics { testTagsAsResourceId = true }, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .48f)).testTag("own-posts-scrim").clickable { if (!state.sending) onClose() })
        Surface(Modifier.padding(horizontal = 16.dp).widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight(.88f), shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.background, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
            Column(Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {}) {
                Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Gönderilerim"), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    IconButton(enabled = !state.sending, onClick = onClose, modifier = Modifier.testTag("own-posts-close")) { TiomeLucide("x", Modifier.size(22.dp), description = tr("Kapat")) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(Modifier.weight(1f)) { NativeFeedScreen(profile, controller, onShare, popup = true, visible = visible) }
            }
        }
    }
}

@Composable
internal fun NativeFeedPostCard(post: NativeFeedPost, onMenu: () -> Unit, onShare: () -> Unit, playbackAllowed: Boolean = true,
    onLike: (() -> Unit)? = null, likeBusy: Boolean = false, onAuthor: (() -> Unit)? = null) {
    Surface(modifier = Modifier.fillMaxWidth().testTag("feed-post-${post.id}"), shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileImage(post.authorPhoto, post.authorName, Modifier.size(42.dp).clip(CircleShape).then(if (onAuthor != null) Modifier.clickable(onClick = onAuthor) else Modifier))
                Column(Modifier.weight(1f).testTag("feed-author-${post.id}").then(if (onAuthor != null) Modifier.clickable(onClick = onAuthor) else Modifier)) {
                    Text(post.authorName, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text((if (post.authorUsername.isBlank()) "" else "@${post.authorUsername} · ") + SimpleDateFormat("dd MMM HH:mm", tiomeUiLocale()).format(Date(post.createdAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onMenu, modifier = Modifier.size(38.dp).testTag("feed-menu-${post.id}")) { TiomeLucide("ellipsis", Modifier.size(22.dp), description = tr("Gönderi seçenekleri")) }
            }
            if (post.text.isNotBlank()) Text(post.text, style = MaterialTheme.typography.bodyMedium)
            if (post.type == "image") AsyncImage(post.mediaUrl, tr("Fotoğraf"), Modifier.fillMaxWidth().heightIn(max = 380.dp).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.FillWidth)
            if (post.type == "video") NativeFeedVideo(post.mediaUrl, post.id, Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(18.dp)), playbackAllowed)
            if (post.type == "voice") NativeAudioMessagePlayer(post.mediaUrl, Modifier.fillMaxWidth(), compact = false, mine = false)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (onLike != null) {
                    IconToggleButton(checked = post.liked, enabled = !likeBusy, onCheckedChange = { onLike() }, modifier = Modifier.testTag("feed-like-${post.id}")) {
                        if (post.liked) androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Favorite, tr("Beğenmekten vazgeç"))
                        else TiomeLucide("heart", Modifier.size(23.dp), description = tr("Beğen"))
                    }
                    Text(post.likeCount.toString(), style = MaterialTheme.typography.labelMedium, modifier = Modifier.testTag("feed-like-count-${post.id}"))
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onShare) { TiomeLucide("send", Modifier.size(17.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Paylaş")) }
            }
        }
    }
}

@Composable
internal fun NativeFeedComposer(previous: NativeFeedPost?, busy: Boolean, serverError: String?, onClose: () -> Unit, onPublish: (String, Uri?, Boolean, Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current
    val recorder = remember { NativeVoiceRecorder(context) }
    var text by rememberSaveable(previous?.id) { mutableStateOf(previous?.text.orEmpty()) }
    var attachment by rememberSaveable { mutableStateOf<String?>(null) }
    var voice by rememberSaveable { mutableStateOf(false) }
    var removed by rememberSaveable { mutableStateOf(false) }
    var camera by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var preparing by remember { mutableStateOf(false) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var seconds by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    fun deleteOwnedFile() { attachment?.let(Uri::parse)?.takeIf { it.scheme == "file" }?.path?.let(::File)?.takeIf { it.parentFile == context.cacheDir && it.name.startsWith("tiome-") }?.delete() }
    fun stopRecording() {
        if (!recording || preparing) return
        preparing = true
        scope.launch {
            val file = withContext(Dispatchers.IO) { recorder.stop() }
            recording = false; preparing = false
            if (file != null) { deleteOwnedFile(); attachment = Uri.fromFile(file).toString(); voice = true; removed = false }
            else error = "Ses kaydı tamamlanamadı."
        }
    }
    fun startRecording() {
        if (recording || preparing || busy) return
        preparing = true; error = null
        scope.launch {
            try { withContext(Dispatchers.IO) { recorder.start(30_000) }; startedAt = android.os.SystemClock.elapsedRealtime(); seconds = 0; recording = true }
            catch (cancelled: CancellationException) { withContext(NonCancellable + Dispatchers.IO) { recorder.cancel() }; throw cancelled }
            catch (failure: Exception) { error = failure.message ?: "Ses kaydı başlatılamadı." }
            finally { preparing = false }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) startRecording() else error = "Mikrofon izni gerekli." }
    LaunchedEffect(recording) { while (recording) { seconds = ((android.os.SystemClock.elapsedRealtime() - startedAt) / 1000).toInt().coerceAtMost(30); if (seconds >= 30) { stopRecording(); break }; delay(100) } }
    val latestStop by rememberUpdatedState(::stopRecording)
    DisposableEffect(lifecycle) {
        val observer = object : DefaultLifecycleObserver { override fun onStop(owner: LifecycleOwner) { latestStop() } }
        lifecycle.lifecycle.addObserver(observer)
        // A full-screen incoming call can temporarily remove this composition.
        // Preserve its attached draft; only an explicit discard removes the file.
        onDispose { lifecycle.lifecycle.removeObserver(observer); recorder.cancel() }
    }
    BackHandler(enabled = !busy) { if (recording) stopRecording() else onClose() }
    Dialog(onDismissRequest = { if (!busy) { deleteOwnedFile(); onClose() } }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val dialogView = androidx.compose.ui.platform.LocalView.current
        DisposableEffect(dialogView) {
            val window = (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            window?.let {
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(it, false)
                if (android.os.Build.VERSION.SDK_INT >= 28) it.attributes = it.attributes.apply {
                    layoutInDisplayCutoutMode = if (android.os.Build.VERSION.SDK_INT >= 30)
                        android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    else android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                androidx.core.view.WindowCompat.getInsetsController(it, dialogView).hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            }
            onDispose { }
        }
        Surface(Modifier.fillMaxSize().testTag("feed-compose-screen").semantics { testTagsAsResourceId = true }.statusBarsPadding().navigationBarsPadding().imePadding(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = !busy, onClick = { deleteOwnedFile(); onClose() }) { TiomeLucide("x", Modifier.size(22.dp), description = tr("İptal")) }
                    Text(tr(if (previous == null) "Yeni gönderi" else "Gönderiyi düzenle"), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    TextButton(enabled = !busy && !recording && !preparing && (text.isNotBlank() || attachment != null || (!removed && previous?.uploadId?.isNotBlank() == true)),
                        onClick = { onPublish(text, attachment?.let(Uri::parse), voice, removed) }, modifier = Modifier.testTag("feed-publish")) { if (busy) FlameLoader(20.dp) else Text(tr("Paylaş"), fontWeight = FontWeight.Bold) }
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(text, onValueChange = { if (it.length <= 2000) text = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp).testTag("feed-text"),
                    placeholder = { Text(tr("Ne paylaşmak istersin?")) }, shape = RoundedCornerShape(22.dp), enabled = !busy)
                val mediaUrl = attachment ?: if (!removed) previous?.mediaUrl else null
                val mediaType = if (attachment == null) previous?.type else if (voice) "voice" else if (context.contentResolver.getType(Uri.parse(attachment)).orEmpty().startsWith("video/") || attachment!!.endsWith(".mp4")) "video" else "image"
                if (!mediaUrl.isNullOrBlank()) {
                    Box(Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                        when (mediaType) { "image" -> AsyncImage(mediaUrl, tr("Fotoğraf"), Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Fit)
                            "video" -> NativeFeedVideo(mediaUrl, "draft", Modifier.fillMaxWidth().height(240.dp), playbackAllowed = !busy && !camera)
                            "voice" -> NativeAudioMessagePlayer(mediaUrl, Modifier.fillMaxWidth(), compact = false, mine = false) }
                    }
                    TextButton(enabled = !busy, onClick = { deleteOwnedFile(); attachment = null; removed = true; voice = false }, modifier = Modifier.testTag("feed-remove-media")) { Text(tr("Kaldır")) }
                }
                if (recording) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { FlameLoader(24.dp); Spacer(Modifier.width(12.dp)); Text("0:${seconds.toString().padStart(2, '0')} / 0:30"); TextButton(onClick = ::stopRecording) { Text(tr("Kaydı Durdur")) } }
                Text(tr(error ?: serverError.orEmpty()), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
                Text(tr("Video: en fazla 15 sn · Ses: en fazla 30 sn"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(enabled = !busy && !recording && !preparing, onClick = { camera = true }, modifier = Modifier.weight(1f).testTag("feed-media")) { TiomeLucide("image", Modifier.size(19.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Fotoğraf / Video")) }
                    OutlinedButton(enabled = !busy && !preparing, onClick = { if (recording) stopRecording() else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording() else permission.launch(Manifest.permission.RECORD_AUDIO) }, modifier = Modifier.weight(1f).testTag("feed-voice")) { TiomeLucide(if (recording) "square" else "mic", Modifier.size(19.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Ses Kaydı")) }
                }
            }
        }
    }
    if (camera) Dialog(onDismissRequest = { camera = false }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val dialogView = androidx.compose.ui.platform.LocalView.current
        DisposableEffect(dialogView) {
            val window = (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            window?.let {
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(it, false)
                if (android.os.Build.VERSION.SDK_INT >= 28) it.attributes = it.attributes.apply {
                    layoutInDisplayCutoutMode = if (android.os.Build.VERSION.SDK_INT >= 30)
                        android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    else android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                androidx.core.view.WindowCompat.getInsetsController(it, dialogView).hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            }
            onDispose { }
        }
        NativeMediaComposer(busy = false, feed = true, onClose = { camera = false }, shareLabel = "Gönderiye ekle", onShare = { uri, _, done -> deleteOwnedFile(); attachment = uri.toString(); voice = false; removed = false; done(true); camera = false })
    }
}
