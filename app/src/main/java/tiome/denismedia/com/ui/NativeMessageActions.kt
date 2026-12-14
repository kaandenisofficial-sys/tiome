package tiome.denismedia.com.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tiome.denismedia.com.data.NativeChatMessage
import tiome.denismedia.com.data.nativeMessageEmojis

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NativeMessageActions(
    message: NativeChatMessage,
    mine: Boolean,
    preview: String,
    onReaction: (String) -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onRecall: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onClose, shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!mine && !message.recalled && !message.deleted) {
                Row(Modifier.fillMaxWidth().testTag("message-emojis"), horizontalArrangement = Arrangement.SpaceEvenly) {
                    nativeMessageEmojis.forEach { emoji ->
                        TextButton(onClick = { onReaction(emoji) }, modifier = Modifier.weight(1f).testTag("reaction-$emoji"), contentPadding = PaddingValues(0.dp)) {
                            Text(emoji, fontSize = 25.sp)
                        }
                    }
                }
            }
            Text(tr("Seçilen Mesaj"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(preview, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (mine && !message.recalled && !message.deleted) {
                TextButton(onClick = onRecall, modifier = Modifier.fillMaxWidth().testTag("message-recall")) {
                    Text(tr("Gönderimi Herkesten Sil"), color = MaterialTheme.colorScheme.error)
                }
            }
            TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth().testTag("message-delete-me")) { Text(tr("Benden Sil")) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TextButton(onClick = onReply, modifier = Modifier.fillMaxWidth()) { Text(tr("Mesaja Yanıt Ver")) }
            if (mine && message.type == "text" && !message.recalled && !message.deleted) {
                TextButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) { Text(tr("Mesajı Düzelt")) }
            }
            TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth().testTag("message-cancel")) { Text(tr("İptal")) }
            Spacer(Modifier.height(14.dp))
        }
    }
}
