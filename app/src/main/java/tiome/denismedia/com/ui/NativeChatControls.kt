package tiome.denismedia.com.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tiome.denismedia.com.NativeAppState
import tiome.denismedia.com.NativeAppViewModel
import tiome.denismedia.com.NativeModerationCopy
import tiome.denismedia.com.data.NativeChatSummary

@Composable
internal fun ChatIconPill(icon: String, label: String, size: Int = 36, iconSize: Int = 18, tint: Color = Color(0xFFA1A1AA), enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier = Modifier.size(size.dp).clip(CircleShape).background(Color(0xFF171717)).border(1.dp, Color(0xFF333333), CircleShape).clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        TiomeLucide(icon, Modifier.size(iconSize.dp), tint.copy(alpha = if (enabled) tint.alpha else .5f), description = label)
    }
}

@Composable
internal fun ChatActionDialog(action: String, state: NativeAppState, chat: NativeChatSummary, viewModel: NativeAppViewModel, onClose: () -> Unit) {
    var busy by remember(action) { mutableStateOf(false) }
    var details by remember(action) { mutableStateOf("") }
    var reason by remember(action) { mutableStateOf("Müstehcen görsel paylaşımı / Cinsel taciz") }
    var reasonsOpen by remember(action) { mutableStateOf(false) }
    var verdict by remember(action) { mutableStateOf("") }
    val report = action == "Şikayet Et" || action == "Şikayet Et (AI)"
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() }, containerColor = Color(0xFF18181B), shape = RoundedCornerShape(16.dp),
        title = { Text(if (report) tr("Tiome Moderatör") else tr(if (action == "Engelle") "Kullanıcıyı Engelle?" else "Sohbeti Temizle?"), fontSize = if (report) 20.sp else 18.sp, lineHeight = 26.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (report) {
                    if (verdict.isNotBlank()) Text(NativeModerationCopy.forDisplay(tr(verdict), tr("Tiome Moderatör")), fontSize = 13.sp)
                    else {
                        Text(tr("Kesin kanıt yoksa ban uygulanmaz. Küfür veya kaba hareketler tek başına otomatik ceza sebebi değildir."), fontSize = 12.sp, color = Color(0xFFA1A1AA))
                        Text(tr("Şikayet Nedeni Seçin"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Box {
                            OutlinedButton(onClick = { reasonsOpen = true }, shape = RoundedCornerShape(12.dp)) { Text(tr(reason), fontSize = 14.sp) }
                            DropdownMenu(reasonsOpen, { reasonsOpen = false }) {
                                listOf("Müstehcen görsel paylaşımı / Cinsel taciz", "Mesajlarda tehdit veya şantaj", "Saldırgan ve hakaret içerikli dil", "Sahte profil / Dolandırıcılık teşebbüsü", "Spam veya Reklam amaçlı sohbet").forEach { item -> DropdownMenuItem(text = { Text(tr(item)) }, onClick = { reason = item; reasonsOpen = false }) }
                            }
                        }
                        Text(tr("Detayları Açıklayın"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(details, { details = it.take(2000) }, minLines = 3, modifier = Modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.bodyMedium, shape = RoundedCornerShape(12.dp), placeholder = { Text(tr("Şikayetinizi kanıtlayacak olay detaylarını buraya yazın..."), fontSize = 14.sp) })
                    }
                } else Text(
                    if (action == "Engelle") tr("{{name}} kullanıcısını engellemek istediğinize emin misiniz? Engellendiğinde bu kişiyle sohbetiniz tamamen silinecek ve sizi göremeyecektir.", "name" to chat.otherName)
                    else tr("Bu sohbeti temizlemek istediğinize emin misiniz?"), fontSize = 14.sp, lineHeight = 20.sp, color = Color(0xFFA1A1AA),
                )
            }
        },
        confirmButton = {
            Button(enabled = !busy && (!report || details.isNotBlank() || verdict.isNotBlank()), shape = RoundedCornerShape(12.dp), onClick = {
                if (verdict.isNotBlank()) onClose() else {
                    busy = true
                    viewModel.performChatAction(action, reason, details) { success, result ->
                        busy = false
                        if (success) { if (report) verdict = result else onClose() }
                    }
                }
            }) {
                if (busy) FlameLoader(16.dp)
                else Text(tr(if (verdict.isNotBlank()) "Tamam" else if (report) "Raporla" else if (action == "Engelle") "Evet, Engelle" else "Temizle"))
            }
        },
        dismissButton = { TextButton(onClick = onClose, enabled = !busy) { Text(tr("Vazgeç")) } },
    )
}
