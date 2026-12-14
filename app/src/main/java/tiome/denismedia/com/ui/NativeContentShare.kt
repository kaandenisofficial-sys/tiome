@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
package tiome.denismedia.com.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import tiome.denismedia.com.*
import tiome.denismedia.com.data.NativeFeedPost

internal fun nativeShareMatches(profiles: List<tiome.denismedia.com.data.NativeProfile>, blocked: Set<String>, query: String) =
    profiles.distinctBy { it.id }.filter { it.id !in blocked && (query.isBlank() || nativeTranslationKey(it.displayName).contains(nativeTranslationKey(query)) || nativeTranslationKey(it.username).contains(nativeTranslationKey(query.removePrefix("@")))) }

@Composable
internal fun NativeContentShareLayers(state: NativeAppState, viewModel: NativeAppViewModel) {
    val ref = state.contentShareRef
    if (ref != null) {
        var query by rememberSaveable(ref.kind, ref.id) { mutableStateOf("") }
        var selected by rememberSaveable(ref.kind, ref.id) { mutableStateOf(emptyList<String>()) }
        val blocked = state.blockedUsers.mapTo(hashSetOf()) { it.toId }
        val matches = nativeShareMatches(state.matches, blocked, query)
        val valid = nativeShareMatches(state.matches, blocked, "").mapTo(hashSetOf()) { it.id }
        LaunchedEffect(valid) { selected = selected.filter { it in valid } }
        ModalBottomSheet(onDismissRequest = viewModel::closeContentShare, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp)) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(.85f).semantics { testTagsAsResourceId = true }.testTag("content-share-sheet").padding(horizontal = 22.dp).imePadding().navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(tr("Eşleşmelerine gönder"), style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(query, onValueChange = { query = it.take(80) }, singleLine = true, placeholder = { Text(tr("Eşleşmelerde ara")) },
                    leadingIcon = { TiomeLucide("search", Modifier.size(21.dp)) }, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth().testTag("share-search"), enabled = !state.contentShareSending)
                if (matches.isEmpty()) Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { Text(tr("Paylaşılacak eşleşme yok"), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                else LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                    items(matches, key = { it.id }) { profile ->
                        val chosen = profile.id in selected
                        Column(Modifier.testTag("share-match-${profile.id}").clickable(enabled = !state.contentShareSending) { selected = if (chosen) selected - profile.id else if (selected.size < 10) selected + profile.id else selected }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Box {
                                ProfileImage(profile.primaryImage, profile.displayName, Modifier.size(76.dp).clip(CircleShape).then(if (chosen) Modifier.border(2.dp, Color.White, CircleShape) else Modifier))
                                if (chosen) Box(Modifier.align(Alignment.BottomEnd).size(25.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) { TiomeLucide("check", Modifier.size(16.dp), Color.Black) }
                            }
                            Text(profile.displayName, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                state.contentShareError?.let { Text(tr(it), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
                Button(enabled = selected.isNotEmpty() && !state.contentShareSending, onClick = { viewModel.sendContentShare(selected) }, modifier = Modifier.fillMaxWidth().height(54.dp).testTag("share-send"), shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                    if (state.contentShareSending) FlameLoader(22.dp, Color.Black)
                    else { TiomeLucide("send", Modifier.size(19.dp), Color.Black); Spacer(Modifier.width(10.dp)); Text(tr("Gönder") + " (${selected.size})") }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
    if (state.sharedContentLoading) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .4f)), contentAlignment = Alignment.Center) { FlameLoader(40.dp) }
    if (state.sharedContentError != null) AlertDialog(onDismissRequest = viewModel::closeSharedContentError, title = { Text(tr(state.sharedContentError)) },
        confirmButton = { TextButton(onClick = viewModel::closeSharedContentError) { Text(tr("Tamam")) } })
}

@Composable
internal fun NativeSharedPostOverlay(post: NativeFeedPost, viewModel: NativeAppViewModel) {
    val state by viewModel.state.collectAsState()
    BackHandler(onBack = viewModel::closeOverlay)
    Dialog(onDismissRequest = viewModel::closeOverlay, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }.testTag("shared-post-view").systemBarsPadding(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = viewModel::closeOverlay) { TiomeLucide("arrow-left", Modifier.size(22.dp), description = tr("Geri")) }
                    Text(tr("Gönderi"), style = MaterialTheme.typography.headlineSmall)
                }
                LazyColumn { item { NativeFeedPostCard(post, onMenu = { viewModel.sharePost(post) }, onShare = { viewModel.sharePost(post) },
                    playbackAllowed = state.contentShareRef == null && state.activeCall == null,
                    onLike = viewModel::likeSharedPost, likeBusy = state.isSending, onAuthor = { viewModel.openPostAuthor(post) }) } }
            }
        }
    }
}
