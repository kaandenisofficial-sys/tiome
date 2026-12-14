package tiome.denismedia.com.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import tiome.denismedia.com.*

@Composable
internal fun NativeTranslationScreen(state: NativeAppState, viewModel: NativeAppViewModel) {
    val profile = state.profile ?: return
    val revision by viewModel.translations.revision.collectAsState()
    val settings = remember(profile.id, revision) { viewModel.translations.settings(profile.id) }
    val premium = profile.isPremium
    val switchColors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Color.White,
        uncheckedThumbColor = Color(0xFFA1A1AA), uncheckedTrackColor = Color(0xFF242424),
        disabledUncheckedThumbColor = Color(0xFF666666), disabledUncheckedTrackColor = Color(0xFF242424))
    BackHandler(onBack = viewModel::closeOverlay)
    Surface(Modifier.fillMaxSize().testTag("translation-settings"), color = MaterialTheme.colorScheme.background) {
        Column {
            SettingsSubpageHeader(tr("Otomatik Çeviri"), viewModel::closeOverlay)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Text(tr("Gelen mesajları kendi dilinde oku."), style = MaterialTheme.typography.headlineMedium)
                Text(tr("Yalnızca farklı dildeki gelen yazılı mesajlar çevrilir. Fotoğraf, video ve ses kayıtları gönderilmez."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                    Row(Modifier.padding(20.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tr("Otomatik Çeviri"), style = MaterialTheme.typography.titleMedium)
                            Text(tr("Premium"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(settings.enabled && premium, { viewModel.translations.saveSettings(profile.id, settings.copy(enabled = it)) }, enabled = premium, colors = switchColors, modifier = Modifier.testTag("translation-enable"))
                    }
                }
                if (!premium) Button(viewModel::openPremium, Modifier.fillMaxWidth().testTag("translation-premium")) { Text(tr("Premium ile devam et")) }
                Text(tr("Öncelikli metin"), style = MaterialTheme.typography.titleMedium)
                NativeTranslationDisplay.entries.forEach { mode ->
                    Row(Modifier.fillMaxWidth().clickable(enabled = premium) { viewModel.translations.saveSettings(profile.id, settings.copy(display = mode)) }
                        .testTag("translation-mode-${mode.name}").semantics { selected = settings.display == mode }, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        RadioButton(settings.display == mode, { viewModel.translations.saveSettings(profile.id, settings.copy(display = mode)) }, enabled = premium)
                        Text(tr(if (mode == NativeTranslationDisplay.TranslationFirst) "Çeviriyi göster" else "Orijinali göster"), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(tr("Diğer metni altta göster"), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(settings.showSecondary, { viewModel.translations.saveSettings(profile.id, settings.copy(showSecondary = it)) }, enabled = premium, colors = switchColors, modifier = Modifier.testTag("translation-secondary"))
                }
                Text(tr("Çeviri dili, uygulamanın seçili dilidir."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(tr("Bu özelliği açtığında, çeviri için mesaj metni Groq hizmetine gönderilir. Çeviriler yalnızca bu cihazda önbelleğe alınır. İstediğin zaman kapatabilirsin."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(tr("Ücretsiz hizmet kotası dolduğunda orijinal mesaj gösterilir."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
