@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
package tiome.denismedia.com.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import tiome.denismedia.com.*
import tiome.denismedia.com.data.*

/** One full-page profile. Private data is requested only after the server grants access. */
@Composable
internal fun NativeSocialProfileScreen(state: NativeAppState, viewModel: NativeAppViewModel) {
    val controller = viewModel.socialProfile
    val profileState by controller.state.collectAsState()
    val feed by controller.posts.state.collectAsState()
    val info = profileState.info
    val own = profileState.owner == state.profile?.id
    val grid = rememberLazyGridState()
    val lifecycle = LocalLifecycleOwner.current
    var selectedId by rememberSaveable(profileState.owner) { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf<NativeFeedPost?>(null) }
    var deleting by remember { mutableStateOf<NativeFeedPost?>(null) }
    var editing by remember { mutableStateOf<NativeFeedPost?>(null) }
    var composing by rememberSaveable { mutableStateOf(false) }
    val selected = feed.posts.find { it.id == selectedId }
    fun back() { if (selectedId != null) selectedId = null else viewModel.closeOverlay() }
    BackHandler(enabled = !composing && menu == null && deleting == null) { back() }
    DisposableEffect(controller, lifecycle) {
        val observer = object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) { controller.setVisible(true); controller.refresh() }
            override fun onPause(owner: LifecycleOwner) { controller.setVisible(false) }
        }
        lifecycle.lifecycle.addObserver(observer)
        controller.setVisible(lifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
        onDispose { lifecycle.lifecycle.removeObserver(observer); controller.setVisible(false) }
    }
    LaunchedEffect(grid, feed.category, feed.cursor) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= grid.layoutInfo.totalItemsCount - 5) controller.posts.loadMore()
        }
    }
    Surface(Modifier.fillMaxSize().testTag("social-profile-page"), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(68.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = ::back, modifier = Modifier.testTag("profile-page-back")) { TiomeLucide("arrow-left", Modifier.size(23.dp), description = tr("Geri")) }
                Text(info?.profile?.username?.let { if (it.isBlank()) tr("Profil") else "@$it" } ?: tr("Profil"),
                    Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                if (own) IconButton(onClick = { if (viewModel.allowPostCreation()) { editing = null; composing = true } }, modifier = Modifier.testTag("profile-add-post")) { TiomeLucide("plus", Modifier.size(24.dp), description = tr("Gönderi ekle")) }
                IconButton(onClick = controller::refresh, modifier = Modifier.testTag("profile-refresh")) { TiomeLucide("refresh-cw", Modifier.size(20.dp), description = tr("Yenile")) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (info == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (profileState.loading) FlameLoader(58.dp) else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tr(profileState.error ?: "Profile could not be loaded"), textAlign = TextAlign.Center)
                        TextButton(onClick = controller::refresh) { Text(tr("Tekrar Dene")) }
                    }
                }
            } else if (selected != null) {
                LazyVerticalGrid(GridCells.Fixed(1), Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                    item { NativeFeedPostCard(selected, onMenu = { menu = selected }, onShare = { viewModel.sharePost(selected) },
                        playbackAllowed = !composing && menu == null && deleting == null && state.contentShareRef == null && state.activeCall == null,
                        onLike = { controller.posts.toggleLike(selected) }, likeBusy = selected.id in feed.likingIds) }
                }
            } else {
                LazyVerticalGrid(GridCells.Fixed(3), state = grid, modifier = Modifier.weight(1f).fillMaxWidth().testTag("profile-content"),
                    contentPadding = PaddingValues(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    item("identity", span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                if (info.locked) Box(Modifier.size(88.dp).background(MaterialTheme.colorScheme.surface, CircleShape), contentAlignment = Alignment.Center) { TiomeLucide("lock", Modifier.size(32.dp)) }
                                else ProfileImage(info.profile.primaryImage, info.profile.displayName, Modifier.size(88.dp).clip(CircleShape).testTag("profile-avatar"))
                                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    ProfileCount(info.postCount, "Gönderiler", "posts", Modifier.weight(1f))
                                    ProfileCount(info.matchCount, "Eşleşmeler", "matches", Modifier.weight(1f))
                                    ProfileCount(info.likeCount, "Beğeniler", "likes", Modifier.weight(1f))
                                }
                            }
                            if (!info.locked) {
                                Text(info.profile.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("profile-display-name"))
                                if (info.profile.bio.isNotBlank()) Text(info.profile.bio, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("profile-bio"))
                            }
                            if (own) OutlinedButton(onClick = viewModel::openProfileEditor, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().testTag("profile-edit")) { Text(tr("Profili Düzenle")) }
                            else Button(onClick = viewModel::likeSocialProfile, enabled = !info.profileLiked && !info.matched, shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onBackground, contentColor = MaterialTheme.colorScheme.background),
                                modifier = Modifier.fillMaxWidth().testTag("profile-like")) {
                                TiomeLucide("heart", Modifier.size(19.dp)); Spacer(Modifier.width(8.dp)); Text(tr(if (info.profileLiked || info.matched) "Beğenildi" else "Beğen"))
                            }
                        }
                    }
                    if (info.locked) item("private", span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 50.dp).testTag("profile-private"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            TiomeLucide("lock-keyhole", Modifier.size(40.dp))
                            Text(tr("Bu profil gizli"), style = MaterialTheme.typography.titleLarge)
                            Text(tr("Profil ve gönderiler yalnızca eşleşmelere görünür."), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        if (info.highlights.isNotEmpty()) item("highlights", span = { GridItemSpan(maxLineSpan) }) {
                            LazyRow(Modifier.fillMaxWidth().testTag("profile-highlights"), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(info.highlights, key = { it.id }) { story ->
                                    Column(Modifier.width(78.dp).testTag("profile-highlight-${story.id}").clickable { viewModel.openProfileHighlight(story) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Surface(shape = CircleShape, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.size(72.dp)) {
                                            Box(Modifier.padding(4.dp).clip(CircleShape)) {
                                                if (story.isVideo) NativeVideoThumbnail(story.mediaUrl, Modifier.fillMaxSize())
                                                else AsyncImage(story.mediaUrl, tr("Öne çıkanlar"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                            }
                                        }
                                        Text(story.highlightTitle.ifBlank { tr("Öne çıkanlar") }, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                        item("tabs", span = { GridItemSpan(maxLineSpan) }) {
                            Column {
                                Row(Modifier.fillMaxWidth()) {
                                    nativeProfilePostTypes.forEach { type ->
                                        val active = feed.category == type
                                        Column(Modifier.weight(1f).testTag("profile-type-$type").clickable { selectedId = null; controller.posts.setCategory(type) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                            TiomeLucide(when (type) { "image" -> "grid-3x3"; "video" -> "clapperboard"; "voice" -> "mic"; else -> "text" },
                                                Modifier.padding(14.dp).size(24.dp), if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                description = tr(when (type) { "image" -> "Fotoğraflar"; "video" -> "Videolar"; "voice" -> "Ses Kayıtları"; else -> "Yazılar" }))
                                            Box(Modifier.fillMaxWidth().height(2.dp).background(if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant))
                                        }
                                    }
                                }
                            }
                        }
                        items(feed.posts, key = { it.id }, span = { if (feed.category in listOf("text", "voice")) GridItemSpan(maxLineSpan) else GridItemSpan(1) }) { post ->
                            if (feed.category in listOf("image", "video")) Box(Modifier.aspectRatio(1f).testTag("profile-grid-${post.id}").clickable { selectedId = post.id }) {
                                if (post.type == "video") NativeVideoThumbnail(post.mediaUrl, Modifier.fillMaxSize())
                                else AsyncImage(post.mediaUrl, tr("Fotoğraf"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                if (post.type == "video") TiomeLucide("play", Modifier.align(Alignment.TopEnd).padding(8.dp).size(19.dp))
                            } else Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                NativeFeedPostCard(post, { menu = post }, { viewModel.sharePost(post) },
                                    playbackAllowed = !composing && menu == null && deleting == null && state.contentShareRef == null && state.activeCall == null,
                                    onLike = { controller.posts.toggleLike(post) }, likeBusy = post.id in feed.likingIds)
                            }
                        }
                        if (feed.loading || feed.loadingMore) item("loading", span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.fillMaxWidth().padding(36.dp), contentAlignment = Alignment.Center) { FlameLoader(32.dp) } }
                        if (!feed.loading && feed.posts.isEmpty()) item("empty", span = { GridItemSpan(maxLineSpan) }) { Text(tr("Henüz gönderi yok"), Modifier.fillMaxWidth().padding(36.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        if (feed.error != null) item("error", span = { GridItemSpan(maxLineSpan) }) { TextButton(onClick = { controller.posts.refresh() }, modifier = Modifier.fillMaxWidth()) { Text(tr("Tekrar Dene")) } }
                    }
                }
            }
        }
    }
    menu?.let { post -> ModalBottomSheet(onDismissRequest = { menu = null }, shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)) {
        Column(Modifier.fillMaxWidth().semantics { testTagsAsResourceId = true }.padding(horizontal = 24.dp).padding(bottom = 30.dp)) {
            Text(tr("Gönderi"), style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = { menu = null; viewModel.sharePost(post) }, modifier = Modifier.fillMaxWidth()) { Text(tr("Paylaş")) }
            if (post.ownerUid == state.profile?.id) {
                TextButton(onClick = { menu = null; editing = post; composing = true }, modifier = Modifier.fillMaxWidth().testTag("profile-post-edit")) { Text(tr("Düzenle")) }
                TextButton(onClick = { menu = null; deleting = post }, modifier = Modifier.fillMaxWidth().testTag("profile-post-delete")) { Text(tr("Sil")) }
            }
        }
    } }
    deleting?.let { post -> AlertDialog(modifier = Modifier.semantics { testTagsAsResourceId = true }, onDismissRequest = { if (!feed.sending) deleting = null }, title = { Text(tr("Gönderiyi sil?")) },
        confirmButton = { TextButton(enabled = !feed.sending, onClick = { controller.posts.delete(post) { deleting = null; selectedId = null } }, modifier = Modifier.testTag("profile-confirm-delete")) { Text(tr("Sil")) } },
        dismissButton = { TextButton(onClick = { deleting = null }, enabled = !feed.sending) { Text(tr("İptal")) } }) }
    if (composing) NativeFeedComposer(editing, feed.sending, feed.error, onClose = { if (!feed.sending) { controller.posts.discardDraft(); composing = false; editing = null } },
        onPublish = { text, uri, voice, removed -> controller.posts.publish(text, editing, uri, voice, removed) {
            controller.posts.lastPublishedPost?.let { controller.posts.setCategory(it.type) }; composing = false; editing = null; selectedId = null
        } })
}

@Composable
private fun ProfileCount(count: Long, label: String, tag: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(count.toString(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("profile-count-$tag"))
        Text(tr(label), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}
