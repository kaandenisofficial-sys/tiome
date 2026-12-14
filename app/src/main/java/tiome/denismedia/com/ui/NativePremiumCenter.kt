package tiome.denismedia.com.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.Collator
import java.util.Locale
import tiome.denismedia.com.NativeAppState
import tiome.denismedia.com.NativeAppViewModel

@Composable
internal fun NativePremiumCenterOverlay(state: NativeAppState, viewModel: NativeAppViewModel, initialPage: String = "home") {
    val profile = state.profile ?: return
    val context = LocalContext.current
    val premium = profile.isPremium
    var page by rememberSaveable { mutableStateOf(initialPage) }
    var countryPicker by rememberSaveable { mutableStateOf(false) }
    val countries = remember(state.languageTag) {
        val locale = Locale.forLanguageTag(tiome.denismedia.com.NativeI18n.resolvedTag(state.languageTag))
        val collator = Collator.getInstance(locale)
        (Locale.getISOCountries().toList() + "XK").distinct().map { it to Locale("", it).getDisplayCountry(locale) }.sortedWith { left, right -> collator.compare(left.second, right.second) }
    }
    val onBack = { if (countryPicker) countryPicker = false else if (page == "home") viewModel.closeOverlay() else page = "home" }
    BackHandler(onBack = onBack)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            SettingsSubpageHeader(if (countryPicker) "Passport ülkesi" else when (page) { "liked" -> "Beğendiğim Profiller"; "missed" -> "Kaçırdığın Profiller"; else -> "Tiome Premium" }, onBack) {
                if (premium || page != "home") PremiumCenterPillIcon(if (premium) "badge-check" else "lock-keyhole", false, 20.dp)
            }
            if (countryPicker) {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(14.dp)) {
                    item { CountryRow("", tr("Passport kapalı"), !profile.passportEnabled) { viewModel.setPassportCountry("", ""); countryPicker = false } }
                    items(countries, key = { it.first }) { (code, name) -> CountryRow(code, name, profile.passportEnabled && profile.passportCountryCode == code) { viewModel.setPassportCountry(code, name); countryPicker = false } }
                }
            } else if (page != "home") {
                val items = if (page == "liked") state.likedProfiles else state.passedProfiles
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    if (!premium) item {
                        PremiumCenterSurface {
                            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                TiomeLucide("lock-keyhole", Modifier.size(32.dp))
                                Text(tr("Premium ile açılır"), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 16.sp, lineHeight = 24.sp))
                                Text(tr("Kartları görebilirsin, yönetmek için Premium plan gerekir."), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, lineHeight = 22.75.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            }
                        }
                    }
                    item {
                        PremiumCenterSurface {
                            if (items.isEmpty()) {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    TiomeLucide(if (page == "liked") "heart" else "undo-2", Modifier.size(28.dp), MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .45f))
                                    Text(tr(if (page == "liked") "Henüz beğendiğin bir profil yok." else "Geri alınabilecek pas geçmiş profil yok."), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                }
                            } else items.forEachIndexed { index, target ->
                                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                                    Row(Modifier.fillMaxWidth().then(if (!premium) Modifier.alpha(.45f).blur(1.5.dp) else Modifier), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        ProfileImage(target.primaryImage, target.displayName, Modifier.size(56.dp).clip(CircleShape))
                                        Column(Modifier.weight(1f)) {
                                            Text("${target.displayName}${if (target.age > 0) ", ${target.age}" else ""}", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            val location = if (target.passportEnabled) target.passportCountryName else target.distanceKm?.let { "${it.toInt()} km" } ?: tr("Beğenildi")
                                            Text(if (page == "liked") location else tr("Tekrar Keşfet listene alınabilir."), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Spacer(Modifier.width(40.dp))
                                    }
                                    if (premium) Box(Modifier.align(Alignment.CenterEnd).size(40.dp).background(MaterialTheme.colorScheme.surface, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape).clickable(enabled = !state.isSending) { viewModel.removeSwipe(target, page == "missed") }, contentAlignment = Alignment.Center) {
                                        if (state.isSending) FlameLoader(16.dp) else TiomeLucide(if (page == "liked") "heart" else "undo-2", Modifier.size(16.dp), description = tr(if (page == "liked") "Beğeniyi Geri Çek" else "Keşfet’e Geri Al"))
                                    } else Row(Modifier.align(Alignment.CenterEnd).background(MaterialTheme.colorScheme.surface, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape).clickable(onClick = viewModel::openPremium).padding(horizontal = 13.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        TiomeLucide("lock-keyhole", Modifier.size(14.dp)); Text("Premium", style = MaterialTheme.typography.bodyLarge)
                                    }
                                }
                                if (index < items.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                    item {
                        PremiumCenterSurface(strong = true) {
                            Column(Modifier.padding(20.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (tiomeIsDark()) .1f else .05f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) { TiomeLucide("crown", Modifier.size(24.dp)) }
                                    Column(Modifier.weight(1f)) {
                                        Text(tr(if (premium) "Premium Aktif" else "Premium Satın Al"), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 18.sp, lineHeight = 28.sp, letterSpacing = (-.27).sp))
                                        Text(tr(if (premium) "Tüm Premium araçların hesabında kullanıma hazır." else "Daha fazla kontrol, gizlilik ve keşif seçeneğini aç."), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.75.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Box(Modifier.fillMaxWidth().padding(top = 20.dp).height(54.dp).background(if (premium) MaterialTheme.colorScheme.surface else Color.Black, CircleShape).border(1.dp, if (premium) MaterialTheme.colorScheme.outline else Color.Black, CircleShape).clickable {
                                    if (premium) context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions?sku=tiome_premium&package=tiome.denismedia.com"))) else viewModel.openPremium()
                                }, contentAlignment = Alignment.Center) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        TiomeLucide("sparkles", Modifier.size(16.dp), if (premium) MaterialTheme.colorScheme.onSurface else Color.White)
                                        Text(tr(if (premium) "Aboneliği Yönet" else "Premium Satın Al"), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = if (premium) MaterialTheme.colorScheme.onSurface else Color.White)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Column {
                            PremiumCenterSectionTitle("Profil Araçları")
                            PremiumCenterSurface {
                                PremiumCenterActionRow(if (premium) "heart" else "lock-keyhole", "Beğendiğim Profiller", "Beğendiğin kişileri görüntüle ve istersen beğeniyi geri çek.", state.likedProfiles.size) { page = "liked" }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                PremiumCenterActionRow(if (premium) "undo-2" else "lock-keyhole", "Kaçırdığın Profiller", "Pas geçtiğin profilleri Keşfet listene geri al.", state.passedProfiles.size) { page = "missed" }
                            }
                        }
                    }
                    item {
                        Column {
                            PremiumCenterSectionTitle("Gizlilik ve Konum")
                            PremiumCenterSurface {
                                Row(Modifier.fillMaxWidth().clickable(enabled = !state.isSending) { if (premium) viewModel.setDiscoveryHidden(!profile.isDiscoveryHidden) else viewModel.openPremium() }.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    PremiumCenterPillIcon("lock-keyhole")
                                    Column(Modifier.weight(1f)) { PremiumCenterRowText("Gizli Profil", "Profilin ve gönderilerin yalnızca eşleşmelerine görünür.") }
                                    Box(Modifier.size(48.dp, 28.dp).background(if (profile.isDiscoveryHidden) Color.Black else Color(if (tiomeIsDark()) 0xFF3F3F46 else 0xFFD4D4D8), CircleShape)) {
                                        Box(Modifier.offset(x = if (profile.isDiscoveryHidden) 24.dp else 4.dp, y = 4.dp).size(20.dp).background(Color.White, CircleShape))
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    PremiumCenterPillIcon("map-pinned")
                                    Column(Modifier.weight(1f)) {
                                        PremiumCenterRowText("Passport", "Kilometre yerine seçtiğin ülke profilinde görünür.")
                                        Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)).clickable(enabled = !state.isSending) { if (premium) countryPicker = true else viewModel.openPremium() }.padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(if (profile.passportEnabled) profile.passportCountryName else tr("Passport kapalı"), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            TiomeLucide("chevron-down", Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Column {
                            PremiumCenterSectionTitle("Keşfet Araçları")
                            PremiumCenterSurface {
                                PremiumCenterActionRow("undo-2", "Son Profili Geri Al", "Yanlışlıkla pas geçtiğin son profili Keşfet'e döndür.", enabled = state.lastPassedProfile != null && !state.isSending) { viewModel.rewindLastPassedProfile() }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PremiumCenterSurface(strong: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth().tiomeCssShadow(28.dp, if (strong) 28.dp else 12.dp, if (strong) 8.dp else 3.dp, Color.Black.copy(alpha = if (tiomeIsDark()) .16f else if (strong) .04f else .03f)), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) { Column(Modifier.padding(1.dp), content = content) }
}

@Composable
private fun PremiumCenterSectionTitle(source: String) {
    Text(tr(source).uppercase(Locale.forLanguageTag(tiome.denismedia.com.NativeI18n.resolvedTag(LocalTiomeLanguage.current))), Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = (-.18).sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PremiumCenterPillIcon(name: String, circle: Boolean = true, size: androidx.compose.ui.unit.Dp = 40.dp) {
    Box(Modifier.size(size).then(if (circle) Modifier.background(MaterialTheme.colorScheme.surface, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape) else Modifier), contentAlignment = Alignment.Center) { TiomeLucide(name, Modifier.size(if (circle) 20.dp else size)) }
}

@Composable
private fun PremiumCenterRowText(title: String, subtitle: String) {
    Text(tr(title), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, lineHeight = 24.sp))
    Text(tr(subtitle), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.5.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PremiumCenterActionRow(icon: String, title: String, subtitle: String, count: Int? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().alpha(if (enabled) 1f else .45f).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PremiumCenterPillIcon(icon)
        Column(Modifier.weight(1f)) { PremiumCenterRowText(title, subtitle) }
        if (count != null) Box(Modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (tiomeIsDark()) .1f else .05f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp)) { Text(count.toString(), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)) }
        TiomeLucide("chevron-right", Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CountryRow(code: String, name: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp).clickable(onClick = onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (selected) TiomeLucide("check", Modifier.size(20.dp)) else if (code.isNotBlank()) Text(code, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
