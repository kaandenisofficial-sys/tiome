package tiome.denismedia.com.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import tiome.denismedia.com.data.NativeProfile

/** 1.8.93 SwipeCards' double-tap detail panel. It leaves both navigation bars visible. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NativeDiscoveryPreview(profile: NativeProfile, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val arrival = remember(profile.id) { Animatable(0f) }
    LaunchedEffect(profile.id) { arrival.animateTo(1f, tween(300, easing = CubicBezierEasing(.22f, 1f, .36f, 1f))) }
    val muted = if (tiomeIsDark()) Color(0xFFA1A1AA) else Color(0xFF52525B)
    val categoryColor = if (tiomeIsDark()) Color(0xFF71717A) else Color(0xFFA1A1AA)
    val groups = remember(profile.interests, profile.interestCategories) {
        profile.interestCategories.ifEmpty {
            profile.interests.groupBy { interest ->
                interestGroups.firstOrNull { group -> group.options.any { it.equals(interest, ignoreCase = true) } }?.label ?: "Diger"
            }
        }
    }
    Box(Modifier.fillMaxSize().padding(top = 68.dp, bottom = 96.dp)) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = arrival.value }.background(Color.Black.copy(alpha = .55f)).clickable(onClick = onClose))
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            Surface(
                Modifier.fillMaxWidth().widthIn(max = 384.dp)
                    .graphicsLayer { alpha = arrival.value; translationY = (1f - arrival.value) * 24.dp.toPx(); scaleX = .96f + .04f * arrival.value; scaleY = scaleX }
                    .tiomeCssShadow(30.dp, 28.dp, 8.dp, Color.Black.copy(alpha = if (tiomeIsDark()) .12f else .04f)),
                shape = RoundedCornerShape(30.dp), color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(Modifier.padding(1.dp).verticalScroll(rememberScrollState())) {
                    Box(Modifier.fillMaxWidth().aspectRatio(4f / 5f)) {
                        ProfileImage(profile.primaryImage, profile.displayName, Modifier.fillMaxSize())
                        Box(Modifier.align(Alignment.TopEnd).padding(16.dp).size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = .45f)).clickable(onClickLabel = tr("Profil ön izlemesini kapat"), onClick = onClose), contentAlignment = Alignment.Center) {
                            TiomeLucide("x", Modifier.size(20.dp), Color.White)
                        }
                        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .8f)))).padding(20.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("${profile.displayName}, ${profile.age}", Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium.copy(fontSize = 30.sp, lineHeight = 36.sp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (profile.isPremium) NativePremiumBadge(24.dp, onPhoto = true)
                            }
                            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                TiomeLucide("map-pin", Modifier.size(16.dp), Color.White.copy(alpha = .9f))
                                Text(if (profile.passportEnabled) profile.passportCountryName else profile.distanceKm?.let { "${it.toInt()} km" } ?: tr("Konum bilgisi yok"), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = .9f))
                            }
                        }
                    }
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        Column {
                            DiscoveryPreviewHeading("Hakkında")
                            Text(profile.bio.ifBlank { tr("Henüz hakkında bilgisi eklenmemiş.") }, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.75.sp), color = muted)
                        }
                        val details = listOf("Tanışma Amacı" to profile.relationshipGoal, "Meslek" to profile.occupation, "Eğitim" to profile.education).filter { it.second.isNotBlank() }
                        if (details.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            details.forEach { (title, value) ->
                                Surface(Modifier.fillMaxWidth().tiomeCssShadow(22.dp, 12.dp, 3.dp, Color.Black.copy(alpha = .03f)), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                                    Column(Modifier.padding(horizontal = 15.dp, vertical = 13.dp)) {
                                        Text(tr(title).uppercase(tiomeUiLocale()), style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = .5.sp), color = categoryColor)
                                        Text(if (title == "Tanışma Amacı") tr(value) else value, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                                    }
                                }
                            }
                        }
                        Column {
                            DiscoveryPreviewHeading("Hobiler")
                            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                groups.forEach { (category, interests) ->
                                    Column {
                                        Text(tr(category).uppercase(tiomeUiLocale()), style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = .5.sp), color = categoryColor)
                                        FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            interests.forEach { interest ->
                                                Text(tr(interest), Modifier.background(MaterialTheme.colorScheme.surfaceVariant, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape).padding(horizontal = 13.dp, vertical = 7.dp), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = if (tiomeIsDark()) Color(0xFFD4D4D8) else Color(0xFF3F3F46))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (profile.images.size > 1) Column {
                            DiscoveryPreviewHeading("Fotoğraflar")
                            profile.images.drop(1).chunked(3).forEach { row ->
                                Row(Modifier.padding(top = 8.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { url -> ProfileImage(url, "", Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp))) }
                                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveryPreviewHeading(title: String) {
    Text(tr(title), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = (-.21).sp))
}
