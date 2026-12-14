package tiome.denismedia.com.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import tiome.denismedia.com.data.NativeChatSummary
import tiome.denismedia.com.data.NativeProfile

@Composable
internal fun NativeSwipeChatRow(chat: NativeChatSummary?, profile: NativeProfile?, viewerId: String,
    onOpen: () -> Unit, onClear: ((Boolean) -> Unit) -> Unit, onDeleteRow: ((Boolean) -> Unit) -> Unit) {
    if (chat == null) { ChatRow(null, profile, viewerId, onOpen); return }
    val reveal = with(LocalDensity.current) { 72.dp.toPx() }
    var target by remember(chat.chatId) { mutableFloatStateOf(0f) }
    var dragging by remember(chat.chatId) { mutableStateOf(false) }
    var confirm by remember(chat.chatId) { mutableStateOf(false) }
    var busy by remember(chat.chatId) { mutableStateOf(false) }
    val x by animateFloatAsState(target, if (dragging) snap() else tween(180), label = "chat-history-reveal")
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).testTag("swipe-chat-${chat.chatId}")
        .pointerInput(chat.chatId, reveal, busy) {
            if (!busy) detectHorizontalDragGestures(
                onDragStart = { dragging = true },
                onHorizontalDrag = { change, amount -> change.consume(); target = (target + amount).coerceIn(-reveal, 0f) },
                onDragEnd = { dragging = false; target = if (target < -reveal / 2) -reveal else 0f },
                onDragCancel = { dragging = false; target = 0f },
            )
        }) {
        if (target < 0f) Box(Modifier.matchParentSize().background(Color(0xFF262626)), contentAlignment = Alignment.CenterEnd) {
            IconButton(onClick = { confirm = true }, enabled = !busy, modifier = Modifier.width(72.dp).fillMaxHeight().testTag("delete-chat-${chat.chatId}")) {
                TiomeLucide("trash-2", Modifier.size(24.dp), Color.White, description = tr("Geçmişi Sil"))
            }
        }
        Box(Modifier.graphicsLayer { translationX = x }) {
            ChatRow(chat, profile, viewerId) { if (target < 0f) target = 0f else onOpen() }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { if (!busy) { confirm = false; target = 0f } },
        title = { Text(tr("Mesajlar")) },
        confirmButton = {
            Row {
                TextButton(enabled = !busy, modifier = Modifier.weight(1f).testTag("confirm-clear-chat"), onClick = {
                    busy = true
                    onClear { ok -> busy = false; if (ok) { confirm = false; target = 0f } }
                }) { if (busy) FlameLoader(16.dp) else Text(tr("Sohbeti Temizle")) }
                TextButton(enabled = !busy, modifier = Modifier.weight(1f).testTag("confirm-hide-chat"), onClick = {
                    busy = true
                    onDeleteRow { ok -> busy = false; if (ok) { confirm = false; target = 0f } }
                }) { Text(tr("Sohbet Kutucuğunu Sil")) }
            }
        },
        dismissButton = { TextButton(enabled = !busy, modifier = Modifier.testTag("cancel-clear-chat"), onClick = { confirm = false; target = 0f }) { Text(tr("İptal")) } },
    )
}
