@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package tiome.denismedia.com.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tiome.denismedia.com.NativeAppState
import tiome.denismedia.com.NativeAppViewModel
import tiome.denismedia.com.NativePremiumBilling
import tiome.denismedia.com.NativePremiumPlan
import tiome.denismedia.com.NativePremiumPurchase
import tiome.denismedia.com.data.NativeDailyFeature
import tiome.denismedia.com.ui.theme.Playfair

@Composable
internal fun NativePremiumPaywall(state: NativeAppState, viewModel: NativeAppViewModel) {
    val context = LocalContext.current
    val activity = remember(context) { premiumActivity(context) }
    val billing = remember(context) { NativePremiumBilling(context) }
    var plans by remember { mutableStateOf(emptyList<NativePremiumPlan>()) }
    var selectedId by remember { mutableStateOf("monthly") }
    var loading by remember { mutableStateOf(true) }
    var buying by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    DisposableEffect(billing) { onDispose { billing.close() } }
    LaunchedEffect(billing, reload) {
        loading = true
        error = ""
        billing.loadPlans { result -> activity?.runOnUiThread {
            loading = false
            result.onSuccess {
                plans = it
                if (it.none { plan -> plan.id == selectedId }) selectedId = it.firstOrNull()?.id.orEmpty()
            }.onFailure { error = "Fiyatlar şu anda yüklenemedi. Tekrar dene." }
        } }
        if (activity == null) { loading = false; error = "Fiyatlar şu anda yüklenemedi. Tekrar dene." }
    }
    fun activate(purchase: NativePremiumPurchase) {
        if (purchase.purchased) viewModel.recordPremiumPurchase(purchase) { success ->
            if (success) viewModel.closeOverlay() else error = "Google Play satın alma tamamlanmadı."
        } else error = "Google Play ödeme işlemi beklemede. Ödeme tamamlandığında Premium erişimin etkinleşir."
    }
    NativePremiumPaywallContent(
        state, plans, selectedId, loading, buying || state.premiumVerifying, error,
        onSelect = { selectedId = it }, onClose = viewModel::closeOverlay, onReload = { reload++ },
        onPurchase = { plan -> activity?.let { host ->
            buying = true; error = ""
            billing.purchase(host, basePlanId = plan.id, accountId = state.profile?.id.orEmpty(), displayedPlan = plan) { result ->
                host.runOnUiThread {
                    buying = false
                    result.onSuccess(::activate).onFailure {
                        error = if (it.message == "Fiyat değişti. Planları yeniden yükle.") it.message.orEmpty() else "Google Play satın alma tamamlanmadı."
                    }
                }
            }
        } },
        onRestore = { activity?.let { host ->
            buying = true; error = ""
            billing.restore { result -> host.runOnUiThread {
                buying = false
                result.onSuccess { purchase -> if (purchase != null) activate(purchase) else error = "Google Play satın alma tamamlanmadı." }
                    .onFailure { error = "Google Play satın alma tamamlanmadı." }
            } }
        } },
    )
}

/** Stateless content also used by the offline visual preview; release prices only come from Billing. */
@Composable
internal fun NativePremiumPaywallContent(
    state: NativeAppState, plans: List<NativePremiumPlan>, selectedId: String, loading: Boolean,
    busy: Boolean, error: String, onSelect: (String) -> Unit, onClose: () -> Unit,
    onReload: () -> Unit, onPurchase: (NativePremiumPlan) -> Unit, onRestore: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.onBackground
    val line = colors.outlineVariant
    val plan = plans.firstOrNull { it.id == selectedId && it.available }
    CompositionLocalProvider(LocalContentColor provides ink) {
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background).semantics { testTagsAsResourceId = true }.testTag("premium-page"), contentAlignment = Alignment.TopCenter) {
        val compact = maxHeight < 580.dp
        Column(Modifier.fillMaxHeight().widthIn(max = 560.dp).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().height(if (compact) 52.dp else 64.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClose, enabled = !busy) { TiomeLucide("arrow-left", Modifier.size(22.dp), description = tr("Geri")) }
                Text("tiome", Modifier.weight(1f), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 26.sp, textAlign = TextAlign.Center)
                IconButton(onClose, enabled = !busy) { TiomeLucide("x", Modifier.size(21.dp), description = tr("Kapat")) }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("premium-content"), contentPadding = PaddingValues(horizontal = 22.dp, vertical = 16.dp)) {
                item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(if (compact) 58.dp else 76.dp).background(ink, RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
                            TiomeFlameMark(Modifier.size(28.dp, 36.dp), colors.background)
                        }
                        Text("PREMIUM", Modifier.padding(top = 10.dp), fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                        val heading = state.premiumFeature?.invitation ?: if (state.premiumWelcome) "Tiome'a hoş geldin!" else "Daha fazlasını keşfet."
                        Text(tr(heading), Modifier.fillMaxWidth().padding(top = 14.dp).testTag("premium-title"), fontFamily = Playfair,
                            fontWeight = FontWeight.SemiBold, fontSize = if (compact) 26.sp else 32.sp,
                            lineHeight = if (compact) 31.sp else 38.sp, textAlign = TextAlign.Center)
                        Text(tr(if (state.premiumFeature != null) "Günlük ücretsiz hakkın doldu." else "Tiome deneyimini bir adım ileri taşı."),
                            Modifier.padding(top = 10.dp, bottom = 24.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                    Text(tr("Premium ile sınırları kaldır."), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    NativeDailyFeature.entries.sortedBy { it != state.premiumFeature }.forEach { feature ->
                        PremiumAllowanceRow(feature, state.dailyUsage?.remaining?.get(feature), feature == state.premiumFeature)
                    }
                    Text(tr("Günlük haklar gece yarısı (Türkiye saati) yenilenir."), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Text(tr("Hikayelerde her gün bir başka kişinin hikayelerini izleyebilirsin. Kendi hikayelerin sınırsızdır."), Modifier.padding(top = 7.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Text(tr("Bir mesaj paylaşımı her alıcı için bir hak kullanır."), Modifier.padding(top = 7.dp, bottom = 24.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Text(tr("Planını seç").uppercase(tiomeUiLocale()), fontSize = 10.sp, letterSpacing = 1.5.sp, color = colors.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("weekly", "monthly").forEach { id ->
                            val value = plans.firstOrNull { it.id == id && it.available }
                            val selected = value != null && id == selectedId
                            val textColor = if (selected) colors.background else ink
                            Column(Modifier.weight(1f).background(if (selected) ink else colors.surface, RoundedCornerShape(20.dp))
                                .border(1.dp, if (selected) ink else line, RoundedCornerShape(20.dp))
                                .clickable(enabled = value != null && !busy && !loading) { onSelect(id) }
                                .padding(14.dp).testTag("premium-plan-$id")) {
                                Text(tr(if (id == "weekly") "1 haftalık" else "1 aylık"), style = MaterialTheme.typography.titleMedium, color = textColor)
                                Text(value?.formattedPrice ?: tr(if (loading) "Fiyat yükleniyor..." else "Kullanılamıyor"), Modifier.padding(top = 10.dp), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = textColor)
                                Text(tr(value?.renewalLabel ?: if (id == "weekly") "Haftalık olarak otomatik yenilenir." else "Aylık olarak otomatik yenilenir."), Modifier.padding(top = 9.dp), style = MaterialTheme.typography.bodySmall, color = textColor.copy(alpha = .72f))
                            }
                        }
                    }
                    if (error.isNotBlank()) Text(tr(error), Modifier.padding(top = 14.dp).testTag("premium-billing-error"), color = colors.error, style = MaterialTheme.typography.bodySmall)
                    if ((!loading && plans.isEmpty()) || error == "Fiyat değişti. Planları yeniden yükle.") TextButton(onReload, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(tr("Tekrar dene")) }
                    TextButton(onRestore, enabled = !busy && !loading, modifier = Modifier.fillMaxWidth().testTag("premium-restore")) { Text(tr("Satın almaları geri yükle")) }
                }
            }
            HorizontalDivider(color = line)
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 12.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (plan != null) Text("${plan.formattedPrice} · ${tr(plan.renewalLabel)}", Modifier.testTag("premium-price"), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                Button(onClick = { plan?.let(onPurchase) }, enabled = plan != null && !busy && !loading,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp).testTag("premium-buy"), shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = colors.background)) {
                    if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = colors.background, strokeWidth = 2.dp)
                    else { Text(tr("Premium ile devam et"), Modifier.weight(1f), fontWeight = FontWeight.Bold); TiomeLucide("arrow-right", Modifier.size(20.dp), colors.background) }
                }
                TextButton(onClose, enabled = !busy, modifier = Modifier.testTag("premium-skip")) { Text(tr("Ücretsiz devam et"), color = colors.onSurfaceVariant) }
                if (!compact) Text(tr("Aboneliğini Google Play üzerinden istediğin zaman yönetebilirsin."), Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
    }
    }
}

@Composable
private fun PremiumAllowanceRow(feature: NativeDailyFeature, remaining: Int?, focused: Boolean) {
    val icon = when (feature) {
        NativeDailyFeature.Calls -> "phone"
        NativeDailyFeature.Discovery -> "heart"
        NativeDailyFeature.QuickVideo -> "video"
        NativeDailyFeature.Messages -> "message-circle"
        NativeDailyFeature.Stories -> "eye"
        NativeDailyFeature.Posts -> "plus"
    }
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().testTag("premium-feature-${feature.key}")
        .background(if (focused) colors.surfaceVariant.copy(alpha = .6f) else Color.Transparent, RoundedCornerShape(16.dp))
        .padding(vertical = 10.dp, horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(42.dp).background(colors.surfaceVariant, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) { TiomeLucide(icon, Modifier.size(23.dp)) }
        Column(Modifier.weight(1f)) {
            Text(tr(feature.title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(tr("Günlük ücretsiz: {{count}}", "count" to feature.freeLimit) + (remaining?.let { " · " + tr("Bugün kalan: {{count}}", "count" to it) } ?: ""),
                Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Text(tr("Premium ile sınırsız"), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall)
        }
        TiomeLucide("infinity", Modifier.size(22.dp))
    }
}

private tailrec fun premiumActivity(context: Context): Activity? = when (context) {
    is Activity -> context
    is ContextWrapper -> premiumActivity(context.baseContext)
    else -> null
}
