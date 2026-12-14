package tiome.denismedia.com.ui

import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.semantics.selected
import kotlinx.coroutines.flow.collectLatest

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.lifecycle.repeatOnLifecycle

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import org.webrtc.VideoTrack
import tiome.denismedia.com.NativeAppState
import tiome.denismedia.com.NativeAppViewModel
import tiome.denismedia.com.NativeForegroundLocation
import tiome.denismedia.com.NativePremiumBilling
import tiome.denismedia.com.data.NativeDailyFeature
import tiome.denismedia.com.NativeOverlay
import tiome.denismedia.com.NativeRoot
import tiome.denismedia.com.NativeTab
import tiome.denismedia.com.NativeThemeMode
import tiome.denismedia.com.data.NativeChatMessage
import tiome.denismedia.com.data.NativeChatSummary
import tiome.denismedia.com.data.nativeMessageNotice
import tiome.denismedia.com.data.NativeProfile
import tiome.denismedia.com.data.NativeStory
import tiome.denismedia.com.data.NativeVoiceRecorder
import tiome.denismedia.com.ui.theme.TiomeNativeTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.distinctUntilChanged
import tiome.denismedia.com.data.shouldAutoScrollNativeChat

internal fun nativeRootTransition(initialRoot: NativeRoot, targetRoot: NativeRoot): ContentTransform =
    if (initialRoot == NativeRoot.Splash || targetRoot == NativeRoot.Splash) {
        // Loading ends at readiness, not after a timed overlay or exit animation.
        EnterTransition.None togetherWith ExitTransition.None
    } else {
        (fadeIn(tween(380)) + scaleIn(tween(380), initialScale = .985f)) togetherWith
            (fadeOut(tween(700)) + scaleOut(tween(700), targetScale = .97f))
    }

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun TiomeNativeApp(
    viewModel: NativeAppViewModel,
    onGoogleSignIn: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val mainPageState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()

    TiomeLanguageProvider(state.languageTag) {
        TiomeNativeTheme(state.themeMode) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                    if (!tiome.denismedia.com.nativeCallCoversPage(state)) {
                    mainPageState.SaveableStateProvider("main-page:${state.session?.uid.orEmpty()}") {
                    AnimatedContent(
                        targetState = state.root,
                        transitionSpec = {
                            nativeRootTransition(initialState, targetState)
                        },
                        label = "native-root",
                    ) { root ->
                        when (root) {
                            NativeRoot.Splash -> NativeSplash()
                            NativeRoot.Login -> LoginScreen(onGoogleSignIn = onGoogleSignIn, loading = state.isLoading, error = state.error)
                            NativeRoot.ProfileRecovery -> ProfileRecoveryScreen()
                            NativeRoot.Onboarding -> NativeOnboardingScreen(state, viewModel)
                            NativeRoot.Home -> NativeHome(state, viewModel)
                        }
                    }
                    if (!state.callLaunchRequested && state.activeCall == null) NativeRuntimePermissions(state, viewModel, allowPermissionPrompt = state.root != NativeRoot.Splash)
                    }
                    }
                    NativeGlobalCallLayer(state, viewModel)
                }
            }
        }
    }
}

/** Entry point used only by the debug screenshot activity. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun TiomeParityPreview(page: String, state: NativeAppState, viewModel: NativeAppViewModel) {
    Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, color = MaterialTheme.colorScheme.background) {
        if (!tiome.denismedia.com.nativeCallCoversPage(state)) {
        when {
            page == "splash" -> NativeSplash()
            page == "login" -> LoginScreen({}, false, null)
            page == "language" -> SettingsScreen(state, viewModel, initialShowLanguages = true)
            page == "moderation" -> state.selectedChat?.let { ChatActionDialog("Şikayet Et", state, it, viewModel) {} }
            page == "premium-liked" -> NativePremiumCenterOverlay(state, viewModel, "liked")
            page == "premium-missed" -> NativePremiumCenterOverlay(state, viewModel, "missed")
            page == "voice-preview" -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                val context = androidx.compose.ui.platform.LocalContext.current
                NativeAudioMessagePlayer(Uri.fromFile(java.io.File(context.cacheDir, "parity-voice.m4a")).toString(), Modifier.fillMaxWidth(), compact = false, mine = false)
            }
            page.startsWith("media-") || page == "story-camera" || page == "story-preview" -> NativeMediaComposer(
                chatName = if (page.startsWith("media-")) "Deniz" else null, busy = false, onClose = {}, onShare = { _, _, _ -> },
                initialMedia = if (page.endsWith("preview")) Uri.parse("android.resource://tiome.denismedia.com/drawable/parity_portrait") else null,
                offlinePreview = true,
            )
            page.startsWith("onboarding-") -> NativeOnboardingScreen(state, viewModel, page.substringAfterLast('-').toInt())
            else -> NativeHome(state, viewModel)
        }
        }
        NativeGlobalCallLayer(state, viewModel)
    }
}

/** App-only location: notification permission is asked first, then foreground location. */
@Composable
private fun NativeRuntimePermissions(state: NativeAppState, viewModel: NativeAppViewModel, allowPermissionPrompt: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var permissionRevision by rememberSaveable(state.session?.uid) { mutableStateOf(0) }
    var permissionFlowStarted by rememberSaveable(state.session?.uid) { mutableStateOf(false) }
    var permissionSequenceDone by rememberSaveable(state.session?.uid) { mutableStateOf(false) }
    var showCallAccess by rememberSaveable(state.session?.uid) { mutableStateOf(false) }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionRevision += 1
        permissionSequenceDone = true
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (!NativeForegroundLocation.hasPermission(context)) {
            locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else permissionSequenceDone = true
        permissionRevision += 1
    }

    LaunchedEffect(state.root, state.session?.uid, permissionRevision, allowPermissionPrompt) {
        if (!allowPermissionPrompt || state.root != NativeRoot.Home || permissionFlowStarted) return@LaunchedEffect
        permissionFlowStarted = true
        val notificationsMissing = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        when {
            notificationsMissing -> notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            !NativeForegroundLocation.hasPermission(context) -> locationPermission.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
            else -> { permissionSequenceDone = true }
        }
    }

    LaunchedEffect(state.root, state.session?.uid, permissionSequenceDone) {
        if (state.root != NativeRoot.Home || !permissionSequenceDone || Build.VERSION.SDK_INT < 34) return@LaunchedEffect
        val preferences = context.getSharedPreferences("tiome-native-call-permissions", android.content.Context.MODE_PRIVATE)
        val key = "explained:${state.session?.uid.orEmpty()}"
        if (!preferences.getBoolean(key, false) && androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            !tiome.denismedia.com.NativeNotificationCenter.canShowFullScreen(context)) {
            preferences.edit().putBoolean(key, true).apply()
            showCallAccess = true
        }
    }
    if (showCallAccess) AlertDialog(
        onDismissRequest = { showCallAccess = false },
        icon = { TiomeLucide("phone", Modifier.size(28.dp)) },
        title = { Text(tr("Gelen sesli ve görüntülü aramalar")) },
        text = { Text(tr("Gelen Tiome sesli ve görüntülü aramaları")) },
        confirmButton = { TextButton(onClick = { showCallAccess = false; tiome.denismedia.com.NativeCallPermissions.openSettings(context) }) { Text(tr("Aç")) } },
        dismissButton = { TextButton(onClick = { showCallAccess = false }) { Text(tr("Daha Sonra")) } },
    )

    LaunchedEffect(state.root, state.profile?.id, permissionRevision, lifecycleOwner) {
        if (state.root != NativeRoot.Home || state.profile == null || !NativeForegroundLocation.hasPermission(context)) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (isActive) {
                try { NativeForegroundLocation.read(context)?.let(viewModel::updateForegroundLocation) }
                catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (_: Exception) { /* Retain the last valid location, never replace it with invented GPS. */ }
                delay(15L * 60L * 1000L)
            }
        }
    }
}

@Composable
private fun NativeSplash() {
    var arrived by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { arrived = true }
    val arrivalProgress by animateFloatAsState(
        targetValue = if (arrived) 1f else 0f,
        animationSpec = tween(380, easing = CubicBezierEasing(.22f, 1f, .36f, 1f)),
        label = "tiome-splash-arrival",
    )
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        TiomeSplashFlame(
            size = 132.dp,
            tint = Color.White,
            modifier = Modifier.graphicsLayer {
                alpha = arrivalProgress
                translationY = with(density) { 7.dp.toPx() } * (1f - arrivalProgress)
                val arrivalScale = .93f + .07f * arrivalProgress
                scaleX = arrivalScale
                scaleY = arrivalScale
            },
        )
    }
}

@Composable
internal fun FlameLoader(size: androidx.compose.ui.unit.Dp = 40.dp, tint: Color = MaterialTheme.colorScheme.onBackground) {
    TiomeSplashFlame(size = size, tint = tint)
}

@Composable
private fun LoginScreen(onGoogleSignIn: () -> Unit, loading: Boolean, error: String?) {
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 28.dp).padding(top = 52.dp, bottom = 34.dp)) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                modifier = Modifier.size(80.dp),
                shape = RoundedCornerShape(28.dp),
                color = Color.Black,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    TiomeFlameMark(Modifier.size(width = 41.6.dp, height = 51.2.dp), Color.White)
                }
            }
            Spacer(Modifier.height(24.dp))
            Box(Modifier.height(42.dp), contentAlignment = Alignment.Center) {
                Text("Tiome", modifier = Modifier.wrapContentHeight(unbounded = true), style = MaterialTheme.typography.displayMedium.copy(fontSize = 42.sp, lineHeight = 42.sp, letterSpacing = 0.sp), color = if (tiomeIsDark()) Color.White else Color(0xFF0A0A0A))
            }
            Spacer(Modifier.height(16.dp))
            Text(
                tr("Gerçek bağlantılar, güvenli tanışmalar."),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium, lineHeight = 22.75.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 280.dp),
            )
          }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OutlinedButton(
                onClick = onGoogleSignIn,
                enabled = !loading,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = CircleShape,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface),
            ) {
                if (loading) FlameLoader(size = 22.dp)
                else {
                    Icon(painterResource(tiome.denismedia.com.R.drawable.tiome_google), null, Modifier.size(22.dp), tint = Color.Unspecified)
                    Spacer(Modifier.width(12.dp))
                    Text(tr("Google ile devam et"), style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.height(16.5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TiomeLucide("shield-check", Modifier.size(16.dp))
                Text(tr("Güvenli Google hesap seçimi"), style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, lineHeight = 16.5.sp), color = if (tiomeIsDark()) Color(0xFF737373) else Color(0xFFA3A3A3))
            }
            if (!error.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(tr(error), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ProfileRecoveryScreen() {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp).systemBarsPadding(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FlameLoader(size = 68.dp)
        Spacer(Modifier.height(24.dp))
        Text(tr("Veri Yükleniyor"), style = MaterialTheme.typography.displayMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(
            tr("Mevcut hesap bilgilerin güvenli şekilde hazırlanıyor."),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ChoiceRow(label: String, selected: String, options: List<String>, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr(label), style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(options) { option ->
                val active = option == selected
                OutlinedButton(
                    onClick = { onSelect(option) },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                        contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
                    ),
                ) { Text(tr(option)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun NativeHome(state: NativeAppState, viewModel: NativeAppViewModel) {
    val backAction = tiome.denismedia.com.nativeHomeBackAction(state)
    BackHandler(enabled = (state.activeCall == null || state.callMinimized) && backAction != tiome.denismedia.com.NativeHomeBackAction.Exit) {
        // Never finish the activity while an upload/save is still being committed.
        if (!state.isSending) when (backAction) {
            tiome.denismedia.com.NativeHomeBackAction.CloseOverlay -> viewModel.closeOverlay()
            tiome.denismedia.com.NativeHomeBackAction.StopVideoSearch -> viewModel.leaveQuickVideo()
            tiome.denismedia.com.NativeHomeBackAction.Discover -> when (state.tab) {
                NativeTab.Settings -> viewModel.closeSettings()
                NativeTab.Video -> viewModel.closeVideoPage()
                else -> viewModel.selectTab(NativeTab.Discover)
            }
            tiome.denismedia.com.NativeHomeBackAction.Exit -> Unit
        }
    }
    val layoutDensity = androidx.compose.ui.platform.LocalDensity.current
    var bottomBarHeightPx by remember { mutableIntStateOf(with(layoutDensity) { 82.dp.roundToPx() }) }
    var settingsSubpageVisible by remember { mutableStateOf(false) }
    var lastTab by remember { mutableStateOf(state.tab) }
    var pageTransitionVisible by remember { mutableStateOf(false) }
    val pageTransitionProgress = remember { Animatable(1f) }
    LaunchedEffect(state.tab) {
        if (lastTab == state.tab) return@LaunchedEffect
        lastTab = state.tab
        pageTransitionVisible = true
        pageTransitionProgress.snapTo(0f)
        pageTransitionProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(360, easing = CubicBezierEasing(.22f, 1f, .36f, 1f)),
        )
        pageTransitionVisible = false
    }
    val loadingPage = state.isLoading && state.overlay == NativeOverlay.None || state.storyGateLoading
    val discoveryPreview = false
    val ownPostsOpen = state.overlay in setOf(NativeOverlay.OwnPosts, NativeOverlay.ProfilePreview)
    val bottomBarVisible = tiome.denismedia.com.nativeBottomBarVisible(state.tab, state.overlay)
    val blurWholePage = (pageTransitionVisible || loadingPage) && state.tab == NativeTab.Settings
    val filterBlur = state.overlay == NativeOverlay.DiscoveryFilters && state.tab != NativeTab.Settings
    Box(modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        TiomeScreenBackdrop(Modifier.fillMaxSize())
        Scaffold(
            modifier = Modifier.blur(if (blurWholePage) 24.dp else if (filterBlur) 4.dp else 0.dp)
                .then(if (ownPostsOpen) Modifier.clearAndSetSemantics {} else Modifier),
            containerColor = Color.Transparent,
            topBar = {
                if (state.tab == NativeTab.Settings && !settingsSubpageVisible) SettingsSubpageHeader("Ayarlar", viewModel::closeSettings)
                if (state.tab != NativeTab.Settings) {
                    val topbarLine = MaterialTheme.colorScheme.outlineVariant
                    Row(Modifier.fillMaxWidth().height(68.dp).testTag("native-header").tiomeCssShadow(0.dp, 26.dp, 10.dp, Color.Black.copy(alpha = if (tiomeIsDark()) .16f else .035f)).background(MaterialTheme.colorScheme.background).drawBehind { drawLine(topbarLine, Offset(0f, size.height - .5.dp.toPx()), Offset(size.width, size.height - .5.dp.toPx()), 1.dp.toPx()) }.padding(bottom = 1.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            if (state.tab == NativeTab.Video) {
                                IconButton(onClick = viewModel::closeVideoPage, modifier = Modifier.size(40.dp).testTag("video-back")) {
                                    TiomeLucide("arrow-left", Modifier.size(22.dp), description = tr("Geri"))
                                }
                                Spacer(Modifier.width(12.dp))
                            }
                            Text(
                                when (state.tab) { NativeTab.Discover -> tr("Keşfet"); NativeTab.Feed -> tr("Akış"); NativeTab.Chats -> tr("Sohbetler"); else -> tr("Görüntülü") },
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.headlineMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (state.tab == NativeTab.Feed) {
                                ProfileImage(state.profile?.primaryImage.orEmpty(), state.profile?.displayName.orEmpty(), Modifier.size(40.dp).clip(CircleShape).testTag("feed-own-posts").clickable { viewModel.openOwnPosts() })
                            } else if (state.tab == NativeTab.Discover) Surface(
                                modifier = Modifier.size(40.dp),
                                shape = CircleShape,
                                color = tiomeGlassColor(strong = true),
                                border = androidx.compose.foundation.BorderStroke(1.dp, tiomeGlassLine()),
                                shadowElevation = 2.dp,
                            ) {
                                IconButton(onClick = viewModel::openDiscoveryFilters) {
                                    TiomeLucide("sliders-horizontal", Modifier.size(20.dp), description = tr("Arama Ayarları"))
                                }
                            }
                            Surface(modifier = Modifier.size(40.dp), shape = CircleShape, color = tiomeGlassColor(strong = true), border = androidx.compose.foundation.BorderStroke(1.dp, tiomeGlassLine())) {
                                IconButton(onClick = viewModel::openSettings, modifier = Modifier.testTag("header-settings")) { TiomeLucide("settings", Modifier.size(20.dp), description = tr("Ayarlar")) }
                            }
                            }
                    }
                }
            },
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding).nativeEmptyTabSwipe(
                state.tab, state.overlay == NativeOverlay.None && state.activeCall == null && !settingsSubpageVisible &&
                    !pageTransitionVisible && !loadingPage && state.quickVideoAssignment == null,
                bottomBarHeightPx, viewModel::selectTab)) {
                Box(
                    modifier = Modifier.fillMaxSize().blur(
                        if (discoveryPreview) 12.dp else if ((pageTransitionVisible || loadingPage) && state.tab != NativeTab.Settings) 24.dp else 0.dp,
                    ),
                ) {
                    AnimatedContent(
                        targetState = state.tab,
                        transitionSpec = {
                            val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                            (fadeIn(tween(220)) + slideInHorizontally(tween(240, easing = CubicBezierEasing(.22f, 1f, .36f, 1f))) { it / 8 * direction }) togetherWith
                                (fadeOut(tween(160)) + slideOutHorizontally(tween(200)) { -it / 10 * direction })
                        },
                        modifier = Modifier.fillMaxSize(),
                        label = "native-tab",
                    ) { tab ->
                        when (tab) {
                            NativeTab.Discover -> Box(Modifier.fillMaxSize().padding(bottom = 86.dp)) { DiscoverScreen(state, viewModel) }
                            NativeTab.Feed -> NativeFeedScreen(state.profile, viewModel.feed, onShare = viewModel::sharePost, onNewPost = viewModel::openPostComposer,
                                visible = state.tab == NativeTab.Feed && state.overlay == NativeOverlay.None && state.contentShareRef == null && state.activeCall == null,
                                stories = { NativeFeedStories(state, viewModel) }, onAuthor = viewModel::openPostAuthor)
                            NativeTab.Chats -> ChatsScreen(state, viewModel)
                            NativeTab.Video -> QuickVideoScreen(state, viewModel)
                            NativeTab.Settings -> SettingsScreen(state, viewModel, onSubpageChange = { settingsSubpageVisible = it })
                        }
                    }
                }
                if (!state.error.isNullOrBlank()) ErrorPill(state.error) { viewModel.refresh() }
                if (loadingPage && state.tab != NativeTab.Settings) {
                    TiomePageFlameOverlay(.4f, Modifier.fillMaxSize())
                }
            }
        }
        if (pageTransitionVisible) {
            TiomePageFlameOverlay(
                progress = pageTransitionProgress.value,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (state.tab != NativeTab.Settings) {
                            Modifier.padding(top = 68.dp)
                        } else Modifier
                    ),
            )
        }
        if (loadingPage && state.tab == NativeTab.Settings) {
            TiomePageFlameOverlay(.4f, Modifier.fillMaxSize())
        }
        if (bottomBarVisible) NativeBottomBar(state.tab, viewModel::selectTab, viewModel::openPostComposer,
            Modifier.align(Alignment.BottomCenter).blur(if (ownPostsOpen) 24.dp else 0.dp)
                .then(if (ownPostsOpen) Modifier.clearAndSetSemantics {} else Modifier).onSizeChanged { bottomBarHeightPx = it.height })
    }
    NativeOverlays(state, viewModel)
    NativeMatchLayer(state, viewModel)
    NativeContentShareLayers(state, viewModel)
    if (tiome.denismedia.com.nativeShouldOfferWorldwideDiscovery(state)) WorldwideDiscoveryPrompt(state, viewModel)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorldwideDiscoveryPrompt(state: NativeAppState, viewModel: NativeAppViewModel) {
    ModalBottomSheet(
        onDismissRequest = viewModel::dismissWorldwideDiscoveryPrompt,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag("worldwide-discovery-prompt"),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(56.dp).background(tiomeGlassColor(strong = true), CircleShape)
                .border(1.dp, tiomeGlassLine(), CircleShape), contentAlignment = Alignment.Center) {
                TiomeLucide("globe", Modifier.size(28.dp))
            }
            Text(tr("Tüm Dünya ile Tanış"), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(tiome.denismedia.com.nativeWorldwidePromptText(
                tr("100 km içinde şu an uygun bir profil yok. Tüm dünyadaki kişileri görmek ister misin?"),
                state.profile?.maxDistance ?: 100),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center)
            Button(onClick = viewModel::enableWorldwideDiscoveryFromEmptyDeck,
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("worldwide-discovery-enable"), shape = CircleShape) {
                Text(tr("Tüm Dünyayı Aç"))
            }
            TextButton(onClick = viewModel::dismissWorldwideDiscoveryPrompt,
                modifier = Modifier.testTag("worldwide-discovery-dismiss")) { Text(tr("Şimdi Değil")) }
        }
    }
}

@Composable
private fun NativeBottomBar(selected: NativeTab, onSelect: (NativeTab) -> Unit, onPost: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth().testTag("native-bottom-bar").navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 360.dp).height(68.dp).tiomeCssShadow(26.dp, 24.dp, 6.dp, Color.Black.copy(alpha = .08f)),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomItem(NativeTab.Discover, selected, tr("Keşfet"), onSelect) { tint -> TiomeLucide("flame", Modifier.size(22.dp).testTag("bottom-icon-Discover"), tint, stroke = if (selected == NativeTab.Discover) 2.6f else 2f) }
                BottomItem(NativeTab.Feed, selected, tr("Akış"), onSelect) { tint -> TiomeLucide("newspaper", Modifier.size(22.dp).testTag("bottom-icon-Feed"), tint, stroke = if (selected == NativeTab.Feed) 2.6f else 2f) }
                Box(Modifier.weight(1f).height(48.dp).clip(CircleShape).testTag("bottom-post-add").clickable(onClickLabel = tr("Yeni gönderi"), onClick = onPost), contentAlignment = Alignment.Center) {
                    TiomeLucide("plus", Modifier.size(22.dp).testTag("bottom-icon-Post"), Color(0xFFA3A3A3), description = tr("Yeni gönderi"))
                }
                BottomItem(NativeTab.Chats, selected, tr("Mesajlar"), onSelect) { tint ->
                    TiomeLucide("message-circle", Modifier.size(22.dp).testTag("bottom-icon-Chats"), tint, stroke = if (selected == NativeTab.Chats) 2.6f else 2f)
                }
            }
        }
    }
}

@Composable
private fun RowScope.BottomItem(
    tab: NativeTab,
    selected: NativeTab,
    label: String,
    onSelect: (NativeTab) -> Unit,
    content: @Composable (Color) -> Unit,
) {
    val active = tab == selected
    val tint = if (active) MaterialTheme.colorScheme.onBackground else Color(0xFFA3A3A3)
    Box(
        modifier = Modifier.weight(1f).height(48.dp).clip(CircleShape)
            .testTag("bottom-tab-${tab.name}").semantics { this.selected = active }
            .background(if (active) MaterialTheme.colorScheme.onBackground.copy(alpha = if (tiomeIsDark()) .1f else .05f) else Color.Transparent)
            .clickable(onClickLabel = label) { onSelect(tab) },
        contentAlignment = Alignment.Center,
    ) {
        content(tint)
        if (tab == NativeTab.Chats) Box(Modifier.align(Alignment.TopEnd).offset(x = (-12).dp, y = 10.dp).size(8.dp).background(MaterialTheme.colorScheme.onBackground, CircleShape).border(1.dp, MaterialTheme.colorScheme.surface, CircleShape))
    }
}

@Composable
private fun DiscoverScreen(state: NativeAppState, viewModel: NativeAppViewModel) {
    val profile = state.discovery.firstOrNull()
    var noteProfile by remember { mutableStateOf<NativeProfile?>(null) }
    var likeNote by rememberSaveable { mutableStateOf("") }
    Box(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        if (profile == null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlameLoader(size = 44.dp)
                Text(tr("Yakınında biri aranıyor"), style = MaterialTheme.typography.titleMedium)
                Text(tr("Şimdilik bu kadar"), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                OutlinedButton(onClick = viewModel::refresh) { Text(tr("Tekrar Dene")) }
            }
        } else {
            val visibleCards = state.discovery.take(5)
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                visibleCards.asReversed().forEachIndexed { reverseIndex, cardProfile ->
                    val depth = visibleCards.lastIndex - reverseIndex
                    key(cardProfile.id) {
                        if (depth == 0) {
                            SwipeableProfileCard(
                                profile = cardProfile,
                                onLike = viewModel::likeCurrentProfile,
                                onPass = viewModel::passCurrentProfile,
                                onPreview = { viewModel.openProfilePreview(cardProfile) },
                                canRewind = state.lastPassedProfile != null,
                                onRewind = viewModel::rewindLastPassedProfile,
                                onNote = {
                                    if (state.profile?.isPremium == true) { likeNote = ""; noteProfile = cardProfile }
                                    else viewModel.openPremium()
                                },
                            )
                        } else {
                            StackedProfileCard(cardProfile, depth, Modifier.fillMaxSize().padding(top = 12.dp, bottom = 80.dp))
                        }
                    }
                }
            }
        }
    }
    noteProfile?.let { target ->
        PremiumNoteSheet(target, likeNote, { likeNote = it.take(20) }, { noteProfile = null }) {
            if (target.id == state.discovery.firstOrNull()?.id && likeNote.trim().isNotEmpty()) {
                viewModel.likeCurrentProfileWithNote(likeNote)
                noteProfile = null
                likeNote = ""
            }
        }
    }
}

@Composable
private fun StackedProfileCard(profile: NativeProfile, depth: Int, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    Card(
        modifier = modifier
            .graphicsLayer {
                val normalizedDepth = depth.coerceIn(1, 4)
                scaleX = 1f - (normalizedDepth * 0.025f)
                scaleY = 1f - (normalizedDepth * 0.025f)
                transformOrigin = TransformOrigin(.5f, 1f)
                translationY = with(density) { (normalizedDepth * 3).dp.toPx() }
            }.tiomeCssShadow(30.dp, 54.dp, 24.dp, Color(0xFF232323).copy(alpha = .2f)),
        shape = RoundedCornerShape(30.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        ProfileImage(profile.primaryImage, contentDescription = profile.displayName, modifier = Modifier.fillMaxSize().padding(1.dp).clip(RoundedCornerShape(29.dp)))
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun SwipeableProfileCard(profile: NativeProfile, onLike: () -> Unit, onPass: () -> Unit, onPreview: () -> Unit,
    canRewind: Boolean, onRewind: () -> Unit, onNote: () -> Unit) {
    var drag by remember(profile.id) { mutableFloatStateOf(0f) }
    var settling by remember(profile.id) { mutableStateOf(false) }
    var cardWidthPx by remember(profile.id) { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 100.dp.toPx() }
    val swipeExitPaddingPx = with(density) { 120.dp.toPx() }
    val rotationRangePx = with(density) { 200.dp.toPx() }

    fun exitTarget(direction: Float): Float = direction * (cardWidthPx.coerceAtLeast(swipeThresholdPx * 2f) + swipeExitPaddingPx)

    fun settle(target: Float, decision: (() -> Unit)? = null) {
        if (settling) return
        settling = true
        scope.launch {
            val animation: AnimationSpec<Float> = if (decision == null) {
                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
            } else {
                tween(durationMillis = 190, easing = FastOutSlowInEasing)
            }
            animate(
                initialValue = drag,
                targetValue = target,
                animationSpec = animation,
            ) { value, _ -> drag = value }
            decision?.invoke()
            drag = 0f
            settling = false
        }
    }

    Box(Modifier.fillMaxSize()) {
    Card(
        modifier = Modifier.fillMaxSize().padding(top = 12.dp, bottom = 80.dp).testTag("discovery-card")
            .onSizeChanged { cardWidthPx = it.width.toFloat() }
            .graphicsLayer {
                translationX = drag
                rotationZ = 14f * (drag / rotationRangePx).coerceIn(-1f, 1f)
            }
            .tiomeCssShadow(30.dp, 54.dp, 24.dp, Color(0xFF232323).copy(alpha = .2f))
            .combinedClickable(onClick = {}, onDoubleClick = onPreview)
            .pointerInput(profile.id) {
            detectHorizontalDragGestures(
                onHorizontalDrag = { _, amount -> if (!settling) drag += amount },
                onDragEnd = {
                    when {
                        drag > swipeThresholdPx -> settle(exitTarget(1f), onLike)
                        drag < -swipeThresholdPx -> settle(exitTarget(-1f), onPass)
                        else -> settle(0f)
                    }
                },
                onDragCancel = { settle(0f) },
            )
        },
        shape = RoundedCornerShape(30.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(1.dp)) {
            ProfileImage(profile.primaryImage, contentDescription = profile.displayName, modifier = Modifier.fillMaxSize())
            Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, .5f to Color.Black.copy(alpha = .1f), 1f to Color.Black.copy(alpha = .78f))))
            Column(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${profile.displayName}${if (profile.age > 0) ", ${profile.age}" else ""}", style = MaterialTheme.typography.titleMedium.copy(fontSize = 28.sp, lineHeight = 42.sp), color = Color.White, maxLines = 1)
                    if (profile.isPremium) { Spacer(Modifier.width(8.dp)); NativePremiumBadge(24.dp, onPhoto = true) }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TiomeLucide("map-pin", Modifier.size(16.dp), Color.White.copy(alpha = .9f)); Spacer(Modifier.width(4.dp))
                    Text(profile.distanceKm?.let { "${if (it % 1.0 == 0.0) it.toInt() else it.rounded()} km" } ?: tr("Konum bilgisi yok"), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = .9f))
                }
                Spacer(Modifier.height(16.dp))
                Text(profile.bio, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.75.sp), color = Color.White.copy(alpha = .85f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    profile.interests.take(5).forEach { interest ->
                        Surface(shape = CircleShape, color = Color.White.copy(alpha = .16f), border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = .15f))) {
                            Text(tr(interest), Modifier.padding(horizontal = 13.dp, vertical = 5.dp), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp, lineHeight = 16.5.sp, fontWeight = FontWeight.Bold), color = Color.White)
                        }
                    }
                }
            }
            val previewLabel = tr("Profil detayları için çift dokun")
            Box(
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 24.dp).size(44.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = .2f)).border(1.dp, Color.White.copy(alpha = .2f), CircleShape)
                    .pointerInput(profile.id) { detectTapGestures(onDoubleTap = { onPreview() }) }
                    .semantics { role = Role.Button; onClick(previewLabel) { onPreview(); true } },
                contentAlignment = Alignment.Center,
            ) { TiomeLucide("info", Modifier.size(20.dp), Color.White) }
            val actionAlpha = (kotlin.math.abs(drag) / 210f).coerceIn(0f, 1f)
            if (drag > 0f) {
                Text(
                    tr("BEĞEN"),
                    modifier = Modifier.align(Alignment.TopStart).padding(24.dp).graphicsLayer { rotationZ = -10f }.alpha(actionAlpha),
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 28.sp,
                )
            } else if (drag < 0f) {
                Text(
                    tr("GEÇ"),
                    modifier = Modifier.align(Alignment.TopEnd).padding(24.dp).graphicsLayer { rotationZ = 10f }.alpha(actionAlpha),
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 28.sp,
                )
            }
        }
    }
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).testTag("discovery-actions"),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            DiscoveryAction("undo-2", "Son profili geri al", 48.dp, 20.dp, 2.3f, onRewind, enabled = canRewind && !settling)
            DiscoveryAction("x", "Profili geç", 56.dp, 28.dp, 2.3f, { settle(exitTarget(-1f), onPass) }, enabled = !settling)
            DiscoveryAction("flame", "Premium notla beğen", 64.dp, 32.dp, 2.45f, onNote, primary = true, enabled = !settling)
            DiscoveryAction("heart", "Profili beğen", 56.dp, 28.dp, 2.25f, { settle(exitTarget(1f), onLike) }, enabled = !settling)
        }
    }
}

@Composable
private fun DiscoveryAction(icon: String, label: String, size: androidx.compose.ui.unit.Dp, iconSize: androidx.compose.ui.unit.Dp,
    stroke: Float, onClick: () -> Unit, primary: Boolean = false, enabled: Boolean = true) {
    Box(Modifier.size(size).alpha(if (enabled) 1f else .35f).clip(CircleShape)
        .background(if (primary) Color.Black else MaterialTheme.colorScheme.surface)
        .border(1.dp, if (primary) (if (tiomeIsDark()) Color(0xFF525252) else Color.Black) else MaterialTheme.colorScheme.outline, CircleShape)
        .clickable(enabled = enabled, onClickLabel = tr(label), onClick = onClick), contentAlignment = Alignment.Center) {
        TiomeLucide(icon, Modifier.size(iconSize), if (primary) Color.White else MaterialTheme.colorScheme.onSurface, stroke = stroke)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PremiumNoteSheet(profile: NativeProfile, note: String, onNote: (String) -> Unit, onClose: () -> Unit, onSend: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null) {
        Column(Modifier.fillMaxWidth().padding(20.dp).imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileImage(profile.primaryImage, profile.displayName, Modifier.size(48.dp).clip(CircleShape))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { TiomeLucide("sparkles", Modifier.size(14.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Premium not"), style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp)) }
                    Text(profile.displayName, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 28.sp))
                }
                IconButton(onClose, Modifier.size(40.dp)) { TiomeLucide("x", Modifier.size(20.dp)) }
            }
            Spacer(Modifier.height(16.dp))
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceVariant, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    BasicTextField(note, onNote, Modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface), singleLine = true,
                        decorationBox = { inner -> Box { if (note.isEmpty()) Text(tr("Kısa ve nazik bir not yaz..."), color = Color(0xFFA3A3A3), style = MaterialTheme.typography.bodyLarge); inner() } })
                    Spacer(Modifier.height(8.dp)); Text("${note.length}/20", Modifier.fillMaxWidth(), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 10.sp), color = Color(0xFFA3A3A3))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(tr("Notun beğeninle birlikte Seni Beğenenler bölümünde görünür."), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp, lineHeight = 17.875.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Button(onSend, Modifier.fillMaxWidth().height(54.dp), enabled = note.trim().isNotEmpty(), shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = Color.White)) {
                TiomeLucide("send", Modifier.size(16.dp), Color.White); Spacer(Modifier.width(8.dp)); Text(tr("Notla Beğen"))
            }
        }
    }
}

@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, container: Color, content: Color) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(58.dp).clip(CircleShape).background(container).border(1.dp, content.copy(alpha = 0.2f), CircleShape),
    ) { Icon(icon, contentDescription = label, tint = content) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatsScreen(state: NativeAppState, viewModel: NativeAppViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(query) {
        delay(350)
        if (query.trim().length >= 2) viewModel.searchUsers(query)
    }
    val refreshState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = viewModel::refresh,
        state = refreshState,
        modifier = Modifier.fillMaxSize(),
        indicator = {
            if (state.isRefreshing || refreshState.distanceFraction > 0f) {
                Surface(Modifier.align(Alignment.TopCenter).offset(y = if (state.isRefreshing) 20.dp else (refreshState.distanceFraction * 62f - 42f).coerceAtMost(20f).dp).size(36.dp),
                    shape = CircleShape, color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                    Box(contentAlignment = Alignment.Center) { FlameLoader(20.dp) }
                }
            }
        },
    ) {
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 128.dp)) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 24.dp)) {
                    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth().height(50.dp).tiomeCssShadow(24.dp, 28.dp, 8.dp, Color.Black.copy(alpha = if (tiomeIsDark()) .12f else .04f))) {
                        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            TiomeLucide("at-sign", Modifier.size(20.dp)); Spacer(Modifier.width(12.dp))
                            BasicTextField(value = query, onValueChange = { query = normalizeUsernameQuery(it) }, modifier = Modifier.weight(1f).testTag("username-search-input"), singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, lineHeight = 24.sp),
                                decorationBox = { input -> Box { if (query.isEmpty()) Text(tr("@kullanıcı adı ara"), style = MaterialTheme.typography.bodyLarge, color = Color(0xFFA3A3A3)); input() } })
                            Spacer(Modifier.width(12.dp)); TiomeLucide("search", Modifier.size(20.dp), Color(0xFFA3A3A3))
                        }
                    }
                    if (query.length >= 2) {
                        Spacer(Modifier.height(12.dp))
                        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.usernameSearch.take(3).forEach { profile ->
                                    CompactProfileRow(profile, "") { viewModel.openUsernameSearchResult(profile) }
                                }
                                if (state.usernameSearch.isEmpty()) Text(tr("Bu kullanıcı adına yakın bir profil bulunamadı."), Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChatsSectionLabel("Seni Beğenenler", Modifier.weight(1f))
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(state.likedYou.size.toString(), Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold))
                    }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 36.dp)) {
                    items(state.likedYou, key = { "liked-${it.id}" }) { profile ->
                        LikedYouCard(profile, state.profile?.isPremium != true) {
                            if (state.profile?.isPremium == true) viewModel.openProfilePreview(profile) else viewModel.openPremium()
                        }
                    }
                }
            }
            item {
                Surface(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp).testTag("chats-video-meet").clickable { viewModel.selectTab(NativeTab.Video) },
                    shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
                            TiomeLucide("video-match", Modifier.size(24.dp))
                        }
                        Text(tr("Görüntülü Arama ile Tanış"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TiomeLucide("chevron-right", Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item { ChatsSectionLabel("Mesajlar", Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp)) }
            val peers = (state.matches.map { it.id } + state.chats.map { it.otherUserId }).distinct()
                .filterNot { it in state.hiddenChatUserIds }
                .sortedByDescending { id -> state.chats.firstOrNull { it.otherUserId == id }?.lastMessage?.timestamp ?: 0L }
            if (peers.isEmpty()) {
                item {
                    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Henüz bir eşleşmeniz veya açık sohbetiniz bulunmuyor."), Modifier.padding(vertical = 36.dp), style = MaterialTheme.typography.bodyMedium, color = Color(0xFFA1A1AA), textAlign = TextAlign.Center)
                    }
                }
            } else {
                items(peers, key = { "chat-$it" }) { id ->
                    val chat = state.chats.firstOrNull { it.otherUserId == id }
                    val profile = state.matches.firstOrNull { it.id == id }
                    NativeSwipeChatRow(chat, profile, state.profile?.id.orEmpty(),
                        onOpen = { if (chat != null) viewModel.openChat(chat) else profile?.let(viewModel::openProfileChat) },
                        onClear = { completed -> chat?.let { viewModel.clearChatHistory(it, completed) } },
                        onDeleteRow = { completed -> chat?.let { viewModel.hideChatRow(it, completed) } })
                    Spacer(Modifier.height(if (tiomeIsDark()) 2.dp else 8.dp))
                }
            }
        }
    }
}

@Composable
private fun ChatsSectionLabel(value: String, modifier: Modifier = Modifier) {
    Text(tr(value).uppercase(tiomeUiLocale()), modifier, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 16.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.32.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun NativeFeedStories(state: NativeAppState, viewModel: NativeAppViewModel) {
    val groupedStories = state.stories.filter { it.isActive }.groupBy { it.userId }
    val ownStories = groupedStories[state.profile?.id].orEmpty().sortedByDescending { it.createdAt }
    val storyHistory = remember(state.profile?.id) { mutableSetOf<String>() }
    groupedStories.keys.forEach(storyHistory::add)
    val storyProfiles = state.matches.filter { it.id in storyHistory }
        .sortedByDescending { groupedStories[it.id]?.maxOfOrNull(NativeStory::createdAt) ?: 0L }
    Column(Modifier.fillMaxWidth().testTag("stories-section")) {
        ChatsSectionLabel("Hikayeler", Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp).testTag("stories-heading"))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            item("create-story") {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp)) {
                    Box(Modifier.size(64.dp).testTag("story-owner-avatar").clickable { if (ownStories.isNotEmpty()) viewModel.openStory(ownStories.first()) else viewModel.openStoryComposer() }) {
                        Box(Modifier.fillMaxSize().background(if (ownStories.isEmpty()) Color(0x57727272) else MaterialTheme.colorScheme.onSurface, CircleShape).padding(2.5.dp)) {
                            ProfileImage(state.profile?.primaryImage.orEmpty(), tr("Profilim"), Modifier.fillMaxSize().clip(CircleShape)
                                .border(2.dp, MaterialTheme.colorScheme.background, CircleShape).padding(2.dp).clip(CircleShape).alpha(if (ownStories.isEmpty()) .6f else 1f))
                        }
                        Box(Modifier.align(Alignment.BottomEnd).size(20.dp).testTag("story-add").background(if (ownStories.isEmpty()) Color(0xFF71717A) else Color.Black, CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.background, CircleShape).clickable(onClick = viewModel::openStoryComposer), contentAlignment = Alignment.Center) {
                            TiomeLucide("plus", Modifier.size(14.dp), Color.White)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(tr(if (ownStories.isEmpty()) "Hikaye Ekle" else "Hikayen"), style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            items(storyProfiles, key = { "story-${it.id}" }) { profile ->
                val stories = groupedStories[profile.id].orEmpty().sortedWith(compareBy<NativeStory> { it.id in state.viewedStoryIds }.thenByDescending { it.createdAt })
                val target = stories.firstOrNull()
                val locked = target != null && state.dailyUsage?.storyLocked(profile.id, state.profile?.id.orEmpty()) == true
                Box(Modifier.testTag("story-profile-${profile.id}")) {
                    StoryProfileAvatar(profile, stories.isEmpty() || stories.all { it.id in state.viewedStoryIds }, stories.isNotEmpty()) {
                        target?.let(viewModel::openStory)
                    }
                    if (locked) Box(Modifier.align(Alignment.TopEnd).size(22.dp).background(MaterialTheme.colorScheme.surface, CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape), contentAlignment = Alignment.Center) {
                        TiomeLucide("lock-keyhole", Modifier.size(13.dp), description = tr("Premium ile açılır"))
                    }
                }
            }
        }
    }
}

@Composable
private fun LikedYouCard(profile: NativeProfile, locked: Boolean, onClick: () -> Unit) {
    val note = profile.likeNote.orEmpty()
    Box(Modifier.size(if (note.isBlank()) 72.dp else 156.dp, 96.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp)).clickable(onClick = onClick)) {
        ProfileImage(profile.primaryImage, profile.displayName, Modifier.fillMaxSize().blur(if (locked) 8.dp else 0.dp))
        if (locked) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .8f)))))
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).size(24.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                Text("?", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (note.isNotBlank()) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .9f)))).padding(start = 12.dp, end = 12.dp, top = 28.dp, bottom = 10.dp)) {
            Text(if (locked) tr("Premium not") else profile.displayName, style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold), color = Color.White)
            Text("“$note”", Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 12.5.sp, fontWeight = FontWeight.SemiBold), color = Color.White.copy(alpha = .9f), maxLines = 2)
        }
    }
}

@Composable
private fun StoryProfileAvatar(profile: NativeProfile, viewed: Boolean, hasStory: Boolean, onOpen: () -> Unit) {
    Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).background(if (viewed) Color(0x57727272) else MaterialTheme.colorScheme.onSurface, CircleShape).padding(2.5.dp).then(if (hasStory) Modifier.clickable(onClick = onOpen) else Modifier)) {
            ProfileImage(profile.primaryImage, profile.displayName, Modifier.fillMaxSize().clip(CircleShape)
                .border(2.dp, if (viewed) Color(if (tiomeIsDark()) 0xFF52525B else 0xFFA1A1AA) else MaterialTheme.colorScheme.background, CircleShape)
                .padding(2.dp).clip(CircleShape).alpha(if (viewed) .5f else 1f), monochrome = viewed)
        }
        Spacer(Modifier.height(4.dp))
        Text(profile.displayName, style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium), color = if (viewed) Color(0xFFA1A1AA) else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun StoryAvatar(story: NativeStory, viewed: Boolean, isOwner: Boolean, onOpen: () -> Unit, onViewers: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
        Box {
            ProfileImage(
                story.userPhoto,
                story.userName,
                Modifier.size(64.dp).clip(CircleShape).border(2.dp, if (viewed) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface, CircleShape).clickable(onClick = onOpen),
                monochrome = viewed,
            )
            if (isOwner) {
                Surface(modifier = Modifier.align(Alignment.BottomEnd).clickable(onClick = onViewers), shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                    Row(Modifier.padding(horizontal = 5.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Visibility, null, Modifier.size(12.dp))
                        Text(story.viewCount.toString(), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(story.userName.ifBlank { "Tiome" }, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SocialProfileBubble(profile: NativeProfile, locked: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(78.dp).clickable(onClick = onClick)) {
        Box(contentAlignment = Alignment.Center) {
            ProfileImage(profile.primaryImage, profile.displayName, Modifier.size(66.dp).clip(CircleShape).alpha(if (locked) .38f else 1f))
            if (locked) Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = .92f), modifier = Modifier.size(28.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Lock, null, Modifier.size(15.dp)) }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(if (locked) "Premium" else profile.displayName, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CompactProfileRow(profile: NativeProfile, actionLabel: String, onClick: () -> Unit) {
    val online = rememberNativeOnline(profile.id)
    Surface(modifier = Modifier.fillMaxWidth().testTag("username-result-${profile.id}").clickable(onClick = onClick), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                ProfileImage(profile.primaryImage, profile.displayName, Modifier.size(48.dp).clip(CircleShape))
                if (online) OnlineDot(Modifier.align(Alignment.BottomEnd))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(profile.displayName, style = MaterialTheme.typography.titleMedium)
                Text("@${profile.username}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(actionLabel, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun ChatRow(chat: NativeChatSummary?, profile: NativeProfile?, viewerId: String, onOpen: () -> Unit) {
    val online = rememberNativeOnline(chat?.otherUserId ?: profile?.id.orEmpty())
    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = if (tiomeIsDark()) MaterialTheme.colorScheme.surface else Color(0xFFF5F5F5)),
        border = if (tiomeIsDark()) null else androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFDEDEDE)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                ProfileImage(profile?.primaryImage ?: chat?.otherPhoto.orEmpty(), profile?.displayName ?: chat?.otherName.orEmpty(), Modifier.size(56.dp).clip(CircleShape))
                if (online) OnlineDot(Modifier.align(Alignment.TopEnd))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f).padding(bottom = 4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val name = profile?.displayName ?: chat?.otherName.orEmpty()
                    Row(Modifier.weight(1f).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if ((profile?.age ?: 0) > 0) "$name, ${profile?.age}" else name, style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, lineHeight = 20.sp), color = Color.White, modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (profile?.isPremium == true) { Spacer(Modifier.width(6.dp)); NativePremiumBadge(16.dp) }
                    }
                    Text(chat?.lastMessage?.takeIf { it.timestamp > 0L }?.let { formatChatRowTime(it.timestamp) }.orEmpty(), Modifier.widthIn(min = 36.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"), color = Color(0xFF71717A))
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val outgoing = chat?.lastMessage?.senderId == viewerId && chat.lastMessage.timestamp > 0L && nativeMessageNotice(chat.lastMessage) == null
                    val viewedByMe = tiome.denismedia.com.data.nativeChatViewedByMe(chat?.lastMessage, viewerId)
                    val unread = !outgoing && (chat?.unreadCount ?: 0) > 0
                    if (outgoing || viewedByMe) {
                        TiomeLucide(if (chat?.lastMessage?.read == true || chat?.lastMessage?.delivered == true) "check-check" else "check", Modifier.size(14.dp), if (chat?.lastMessage?.read == true) Color(0xFFD4D4D8) else Color(0xFF71717A), description = tr(if (chat?.lastMessage?.read == true) "Görüldü" else "Gönderildi"))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(if (chat == null || chat.lastMessage.timestamp == 0L) tr("Sohbeti başlatmak için dokun")
                        else localizedMessageText(chat.lastMessage) + if (viewedByMe) " · ${tr("Gördün")}" else "",
                        Modifier.weight(1f).padding(end = 16.dp), style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal),
                        color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (unread) Box(Modifier.size(20.dp).background(Color.Black, CircleShape), contentAlignment = Alignment.Center) {
                        Text(chat?.unreadCount?.coerceAtMost(99).toString(), style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold), color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
internal fun NativePremiumBadge(size: androidx.compose.ui.unit.Dp, onPhoto: Boolean = false) {
    val ring = if (onPhoto) Color.Black.copy(alpha = .2f) else if (tiomeIsDark()) Color(0xFF3F3F46) else Color.White
    Box(Modifier.size(size).drawBehind {
        drawCircle(ring, radius = this.size.width / 2 + 2.dp.toPx())
        drawCircle(Color.Black, radius = this.size.width / 2)
    }, contentAlignment = Alignment.Center) {
        TiomeLucide("badge-check", Modifier.size(if (size == 24.dp) 16.dp else 14.dp), Color.White, stroke = 2.8f, description = tr("Premium onayli"))
    }
}

private fun formatChatRowTime(value: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(value))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickVideoScreen(state: NativeAppState, viewModel: NativeAppViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val mediaPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val audio = result[Manifest.permission.RECORD_AUDIO] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camera = result[Manifest.permission.CAMERA] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (audio && camera) viewModel.startQuickVideo()
    }
    fun beginQuickVideo() {
        val required = arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        val missing = required.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) viewModel.startQuickVideo() else mediaPermissions.launch(missing.toTypedArray())
    }
    val assignment = state.quickVideoAssignment
    if (assignment != null) {
        NativeQuickVideoSession(state, viewModel)
        return
    }
    val ownProfile = state.profile
    val videoDark = tiomeIsDark()
    val videoBackground = Color(if (videoDark) 0xFF09090B else 0xFFFAFAFA)
    BoxWithConstraints(Modifier.fillMaxSize().background(videoBackground)) {
        val compactVideo = maxHeight < 560.dp
        ownProfile?.primaryImage?.takeIf { it.isNotBlank() }?.let { image ->
            ProfileImage(image, ownProfile.displayName, Modifier.fillMaxSize().alpha(if (videoDark) .15f else .2f), monochrome = true)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to videoBackground.copy(alpha = if (videoDark) .74f else .78f), .45f to videoBackground.copy(alpha = if (videoDark) .94f else .96f), 1f to videoBackground)))
        Box(Modifier.align(Alignment.TopCenter).offset(y = maxHeight * .34f - 144.dp).size(288.dp).tiomeCssShadow(144.dp, 128.dp, 0.dp, Color.Black.copy(alpha = .1f)))
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                .padding(horizontal = 24.dp, vertical = 24.dp).testTag("quick-video-introduction"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(if (compactVideo) 104.dp else 160.dp), contentAlignment = Alignment.Center) {
                if (state.quickVideoSearching) {
                    TiomeQuickVideoSearchRings()
                }
                Surface(modifier = Modifier.size(if (compactVideo) 80.dp else 112.dp).tiomeCssShadow(56.dp, 28.dp, 8.dp, Color.Black.copy(alpha = if (videoDark) .16f else .04f)), shape = CircleShape, color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                    Box(contentAlignment = Alignment.Center) {
                        TiomeLucide(if (state.quickVideoSearching) "radar" else "video", Modifier.size(if (compactVideo) 36.dp else 48.dp), if (videoDark) Color(0xFFF5F5F5) else Color(0xFF171717))
                    }
                }
            }
            Spacer(Modifier.height(if (compactVideo) 12.dp else 20.dp))
            val videoTitle = if (state.quickVideoSearching) tr("Yakınında biri aranıyor") else tr("Yakın Görüntülü Eşleşme")
            val titleLineHeight = if (compactVideo) 30.dp else 36.dp
            val videoTitleStyle = MaterialTheme.typography.headlineMedium.copy(fontSize = if (compactVideo) 26.sp else 30.sp, lineHeight = if (compactVideo) 30.sp else 36.sp, letterSpacing = (-.45).sp)
            val titleMeasurer = rememberTextMeasurer()
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val lineCount = titleMeasurer.measure(videoTitle, videoTitleStyle, constraints = Constraints(maxWidth = with(LocalDensity.current) { maxWidth.roundToPx() })).lineCount
                Box(Modifier.fillMaxWidth().height(titleLineHeight * lineCount), contentAlignment = Alignment.Center) {
                Text(
                    videoTitle,
                    Modifier.wrapContentHeight(Alignment.CenterVertically, unbounded = true),
                    style = videoTitleStyle,
                    color = if (videoDark) Color.White else Color(0xFF09090B), textAlign = TextAlign.Center,
                )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                if (state.quickVideoSearching) tr("Konumuna ve tanışma tercihlerine uyan en yakın kişiyle güvenli bağlantı hazırlanıyor.") else tr("Yakından uzağa doğru uygun bir Tiome kullanıcısıyla görüntülü sohbet başlat."),
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.75.sp, fontWeight = FontWeight.SemiBold),
                color = Color(if (videoDark) 0xFFD4D4D8 else 0xFF52525B),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(if (compactVideo) 16.dp else 28.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().testTag("quick-video-benefits")) {
                QuickVideoTag("Yakından uzağa", "map-pin")
                QuickVideoTag("Karşılıklı tercih", "shield-check")
                QuickVideoTag(if (state.dailyUsage?.premium ?: (ownProfile?.isPremium == true)) "Premium: sınırsız" else tr("Günlük ücretsiz: {{count}}", "count" to NativeDailyFeature.QuickVideo.freeLimit))
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = if (state.quickVideoSearching) viewModel::leaveQuickVideo else ::beginQuickVideo,
                modifier = Modifier.fillMaxWidth().height(56.dp).testTag("quick-video-start"),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = Color.White),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (videoDark) Color(0xFF525252) else Color.Black),
                contentPadding = PaddingValues(0.dp),
            ) {
                if (state.quickVideoSearching) {
                    TiomeLucide("x", Modifier.size(20.dp), Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Aramayı durdur"), style = MaterialTheme.typography.labelLarge)
                } else {
                    TiomeLucide("video", Modifier.size(20.dp), Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Görüntülü Eşleşmeyi Başlat"), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                }
            }
        }
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun NativeQuickVideoSession(state: NativeAppState, viewModel: NativeAppViewModel) {
    val assignment = state.quickVideoAssignment ?: return
    val call = state.activeCall?.takeIf { it.quickMatchSessionId == assignment.sessionId }
    var remoteReady by remember(call?.callId) { mutableStateOf(false) }
    BackHandler(onBack = viewModel::leaveQuickVideo)
    BoxWithConstraints(Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(Color.Black)
        .semantics { testTagsAsResourceId = true }.testTag("quick-video-content")) {
        ProfileImage(assignment.peerProfile.primaryImage, assignment.peerProfile.displayName, Modifier.fillMaxSize().testTag("quick-video-profile"))
        call?.remoteVideoTrack?.let { track ->
            WebRtcVideoSurface(track, viewModel.callEglContext, false, false, Modifier.fillMaxSize().testTag("quick-video-remote"), { remoteReady = true })
        }
        if (!remoteReady || call?.status != "connected") {
            ProfileImage(assignment.peerProfile.primaryImage, assignment.peerProfile.displayName, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .3f)))
            Column(Modifier.align(Alignment.Center).padding(end = 120.dp, start = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                FlameLoader(32.dp, Color.White)
                Spacer(Modifier.height(12.dp))
                Text(tr("Görüntülü eşleşme bağlanıyor..."), color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Box(Modifier.fillMaxWidth().height(110.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .6f), Color.Transparent))))
        Column(Modifier.align(Alignment.TopStart).padding(start = 18.dp, top = 18.dp, end = 140.dp)) {
            Text(assignment.peerProfile.displayName, color = Color.White, style = MaterialTheme.typography.titleLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (assignment.mutualMatch) Text(tr("Eşleşme gerçekleşti"), color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
        val previewHeight = (maxHeight * .25f).coerceIn(80.dp, 160.dp)
        val previewWidth = (previewHeight * .75f).coerceAtMost(112.dp)
        Column(Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 16.dp).width(112.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(previewWidth, previewHeight).clip(RoundedCornerShape(20.dp))
                .border(1.dp, Color.White.copy(alpha = .35f), RoundedCornerShape(20.dp)).testTag("quick-video-self")) {
                ProfileImage(state.profile?.primaryImage.orEmpty(), state.profile?.displayName.orEmpty(), Modifier.fillMaxSize())
                if (call?.localVideoTrack != null && !call.cameraOff) {
                    WebRtcVideoSurface(call.localVideoTrack, viewModel.callEglContext, true, true, Modifier.fillMaxSize())
                }
            }
            Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = .6f)).padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("quick-video-time"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TiomeLucide("clock", Modifier.size(15.dp), Color.White)
                val seconds = state.quickVideoSecondsRemaining
                Text("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}", color = Color.White,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
            }
            QuickVideoAction("heart", tr("Beğen"), "quick-video-like", assignment.likedByMe,
                !state.quickVideoLikeSending && !assignment.likedByMe, viewModel::likeQuickVideo)
            QuickVideoAction("chevron-right", tr("Geç"), "quick-video-next", false, !state.quickVideoSwitching, viewModel::nextQuickVideo)
        }
        TextButton(onClick = viewModel::leaveQuickVideo, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
            .clip(CircleShape).background(Color.Black.copy(alpha = .55f))) {
            Text(tr("Görüntülü eşleşmeden çık"), color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun QuickVideoAction(icon: String, label: String, tag: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(if (selected) Color.White else Color.Black.copy(alpha = .65f))
            .border(1.dp, Color.White.copy(alpha = .4f), CircleShape).testTag(tag)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
            TiomeLucide(icon, Modifier.size(23.dp), if (selected) Color.Black else Color.White, description = label)
        }
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun QuickVideoTag(label: String, icon: String? = null) {
    Surface(Modifier.height(34.dp).tiomeCssShadow(17.dp, 28.dp, 8.dp, Color.Black.copy(alpha = if (tiomeIsDark()) .16f else .04f)), shape = CircleShape,
        color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        Row(Modifier.padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { TiomeLucide(icon, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
            Text(tr(label), style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold), color = Color(if (tiomeIsDark()) 0xFFD4D4D8 else 0xFF52525B))
        }
    }
}

@Composable
private fun SettingsScreen(state: NativeAppState, viewModel: NativeAppViewModel,
    onSubpageChange: (Boolean) -> Unit = {}, initialShowLanguages: Boolean = false) {
    val profile = state.profile ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    var showLanguages by rememberSaveable { mutableStateOf(initialShowLanguages) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showFreezeConfirm by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showFreezeConfirm) { showFreezeConfirm = false }
    LaunchedEffect(showLanguages) { onSubpageChange(showLanguages) }
    DisposableEffect(Unit) { onDispose { onSubpageChange(false) } }
    if (showLanguages) {
        BackHandler { showLanguages = false }
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                SettingsSubpageHeader("Dil", { showLanguages = false })
                LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 120.dp)) {
                    item {
                        SettingsGroup {
                            tiome.denismedia.com.NativeI18n.languages.forEachIndexed { index, language ->
                                Row(Modifier.fillMaxWidth().clickable { viewModel.setLanguage(language.tag) }.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    SettingsIcon("languages", pill = true); Spacer(Modifier.width(12.dp))
                                    Text(if (language.tag == "system") tr("Sistem dili") else language.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                                    if (state.languageTag == language.tag) TiomeLucide("check", Modifier.size(20.dp))
                                    else Box(Modifier.size(20.dp).border(1.dp, Color(if (tiomeIsDark()) 0xFF3F3F46 else 0xFFD4D4D8), CircleShape))
                                }
                                if (index < tiome.denismedia.com.NativeI18n.languages.lastIndex) Divider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 216.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(Modifier.size(96.dp).tiomeCssShadow(48.dp, 25.dp, 20.dp, Color.Black.copy(alpha = .1f), spread = (-5).dp), shape = CircleShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 0.dp,
                    border = androidx.compose.foundation.BorderStroke(4.dp, Color.White.copy(alpha = if (tiomeIsDark()) .1f else .8f))) {
                    ProfileImage(profile.primaryImage, profile.displayName, Modifier.fillMaxSize().padding(4.dp).clip(CircleShape))
                }
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${profile.displayName}${if (profile.age > 0) ", ${profile.age}" else ""}", style = MaterialTheme.typography.titleMedium.copy(fontSize = 24.sp, lineHeight = 32.sp), color = if (tiomeIsDark()) Color.White else Color(0xFF18181B))
                    if (profile.isPremium) { Spacer(Modifier.width(8.dp)); NativePremiumBadge(20.dp) }
                }
                if (profile.email.isNotBlank()) Text(profile.email, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Divider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        item {
            Column(Modifier.padding(horizontal = 14.dp).padding(top = 18.dp)) {
                SettingsSectionTitle(tr("Profil Ayarları"))
                SettingsGroup(strong = true) {
                    SettingsRow("pencil", tr("Profili Düzenle"), onClick = viewModel::openProfileEditor)
                    SettingsRow("monitor", tr("Profil Önizlemesi"), onClick = viewModel::openOwnProfilePreview)
                    SettingsRow("eye-off", tr("Engellenen Hesaplar ({{count}})", "count" to state.blockedUsers.size), onClick = viewModel::openBlockedAccounts)
                    SettingsRow("shield-check", tr("Sözleşmeler ve Gizlilik İlkeleri"), onClick = viewModel::openPolicies, trailingChevron = true)
                }
                Spacer(Modifier.height(24.dp))
                SettingsSectionTitle(tr("Premium"))
                SettingsGroup { SettingsRow("crown", tr("Premium Merkezi"), tr("Planlar ve Premium araçları"), viewModel::openPremiumCenter, last = true,
                    trailing = tr(if (profile.isPremium) "Aktif" else "Planları Gör"), trailingChevron = true, pill = true, bold = true) }
                Spacer(Modifier.height(24.dp))
                SettingsSectionTitle(tr("Tercihler"))
                SettingsGroup {
                    SettingsRow("languages", tr("Dil"), onClick = { showLanguages = true }, trailing = tiome.denismedia.com.NativeI18n.languages.firstOrNull { it.tag == state.languageTag && it.tag != "system" }?.label ?: tr("Sistem dili"), trailingChevron = true, pill = true, bold = true)
                    SettingsRow("languages", tr("Otomatik Çeviri"), tr("Premium"), onClick = viewModel::openTranslationSettings, trailingChevron = true)
                    SettingsRow("phone", tr("Çağrı Ayarları"), onClick = { tiome.denismedia.com.NativeCallPermissions.openSettings(context) }, last = true, trailingChevron = true)
                }
                Spacer(Modifier.height(24.dp))
                SettingsSectionTitle(tr("Hesap İşlemleri"))
                SettingsGroup {
                    if (!showFreezeConfirm) SettingsRow("ban", tr(if (profile.isDiscoveryHidden) "Hesabı Etkinleştir" else "Hesabı Dondur"), tr("Geçici olarak profili gizle"), onClick = { if (profile.isDiscoveryHidden) viewModel.setDiscoveryHidden(false) else showFreezeConfirm = true })
                    else Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(tr("Hesabınız dondurulacak ve siz giriş yapana kadar kimseye gösterilmeyecek. Onaylıyor musunuz?"), style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({ viewModel.setDiscoveryHidden(true); showFreezeConfirm = false }, Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text(tr("Evet, Dondur"), style = MaterialTheme.typography.bodyMedium) }
                            OutlinedButton({ showFreezeConfirm = false }, Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text(tr("İptal"), style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                    SettingsRow("user-x", tr("Hesabı Kalıcı Olarak Sil"), onClick = { showDeleteConfirm = true })
                    SettingsRow("log-out", tr("Çıkış Yap"), onClick = viewModel::signOut, last = true)
                }
            }
        }
    }
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { if (!state.isSending) showDeleteConfirm = false },
            title = { Text(tr("Hesabı kalıcı olarak sil?")) },
            text = { Text(tr("Profilin, fotoğrafların, mesajların, hikayelerin, eşleşme geçmişin, ban/IP kayıtların ve yerel önbelleğin temizlenecek. Bu işlem geri alınamaz.")) },
            confirmButton = {
                TextButton(onClick = viewModel::deleteAccount, enabled = !state.isSending) {
                    if (state.isSending) FlameLoader(20.dp) else Text(tr("Hesabı Kalıcı Olarak Sil"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }, enabled = !state.isSending) { Text(tr("İptal")) } },
        )
    }
}

@Composable
private fun SettingsSectionTitle(value: String) {
    Text(value.uppercase(tiomeUiLocale()), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = .7.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 12.dp))
}

@Composable
private fun SettingsGroup(strong: Boolean = false, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().tiomeCssShadow(28.dp, if (strong) 28.dp else 12.dp, if (strong) 8.dp else 3.dp, Color.Black.copy(alpha = if (tiomeIsDark()) { if (strong) .16f else .12f } else { if (strong) .04f else .03f })),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 0.dp,
    ) {
        Column(Modifier.padding(1.dp), content = content)
    }
}

@Composable
private fun SettingsRow(
    icon: String,
    title: String,
    detail: String = "",
    onClick: () -> Unit,
    last: Boolean = false,
    trailing: String = "", trailingChevron: Boolean = false, pill: Boolean = false, bold: Boolean = false,
) {
    Column(modifier = Modifier.fillMaxWidth().testTag("settings-row-$icon").clickable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            SettingsIcon(icon, pill)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail.isNotBlank()) Text(detail, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall.copy(fontSize = if (pill) 11.sp else 12.sp, lineHeight = if (pill) 16.5.sp else 18.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (trailing.isNotBlank()) { Spacer(Modifier.width(12.dp)); Text(trailing, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp), color = if (pill && detail.isBlank()) Color(0xFFA1A1AA) else MaterialTheme.colorScheme.onSurface) }
            if (trailingChevron) { Spacer(Modifier.width(8.dp)); TiomeLucide("chevron-right", Modifier.size(20.dp), Color(0xFFA1A1AA)) }
        }
        if (!last) Divider(modifier = Modifier.testTag("settings-divider-$icon"), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun SettingsIcon(icon: String, pill: Boolean = false) {
    Box(Modifier.size(40.dp).background(if (pill) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface.copy(alpha = if (tiomeIsDark()) .1f else .05f), CircleShape)
        .then(if (pill) Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape) else Modifier), contentAlignment = Alignment.Center) { TiomeLucide(icon, Modifier.size(20.dp)) }
}

@Composable
internal fun SettingsSubpageHeader(title: String, onBack: () -> Unit, right: (@Composable () -> Unit)? = null) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(Modifier.fillMaxWidth().height(68.dp).background(MaterialTheme.colorScheme.background).drawBehind { drawLine(line, Offset(0f, size.height - .5.dp.toPx()), Offset(size.width, size.height - .5.dp.toPx()), 1.dp.toPx()) }.padding(bottom = 1.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.surface, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
            TiomeLucide("arrow-left", Modifier.size(20.dp), description = tr("Geri"))
        }
        Spacer(Modifier.width(12.dp)); Text(tr(title), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (right != null) { Spacer(Modifier.width(8.dp)); right() }
    }
}

@Composable
private fun NativeOverlays(state: NativeAppState, viewModel: NativeAppViewModel) {
    NativeStoryLayers(state, viewModel::openStory, viewModel::openStoryViewers, viewModel::replyToStory,
        viewModel::closeOverlay, viewModel::closeStoryViewers, viewModel::saveStoryToGallery,
        viewModel::deleteOwnStory, viewModel::reportStory, viewModel::shareStory, viewModel::likeStory, viewModel::highlightStory)
    when (state.overlay) {
        NativeOverlay.None -> Unit
        NativeOverlay.Chat -> state.selectedChat?.let { ChatOverlay(state, it, viewModel) }
        NativeOverlay.Premium -> NativePremiumPaywall(state, viewModel)
        NativeOverlay.PremiumCenter -> NativePremiumCenterOverlay(state, viewModel)
        NativeOverlay.ProfileEditor -> NativeProfileEditorOverlay(state, viewModel)
        NativeOverlay.FaceVerification -> FaceVerificationOverlay(viewModel::closeOverlay)
        NativeOverlay.StoryComposer -> StoryComposerOverlay(state, viewModel)
        NativeOverlay.StoryViewer, NativeOverlay.StoryViewers -> Unit
        NativeOverlay.DiscoveryFilters -> DiscoveryFiltersOverlay(state, viewModel)
        NativeOverlay.ProfilePreview -> NativeSocialProfileScreen(state, viewModel)
        NativeOverlay.BlockedAccounts -> BlockedAccountsOverlay(state, viewModel)
        NativeOverlay.Policies -> PoliciesOverlay(viewModel::closeOverlay)
        NativeOverlay.TranslationSettings -> NativeTranslationScreen(state, viewModel)
        NativeOverlay.SharedPost -> state.sharedPost?.let { NativeSharedPostOverlay(it, viewModel) }
        NativeOverlay.OwnPosts -> NativeSocialProfileScreen(state, viewModel)
        NativeOverlay.PostComposer -> NativeCreatePostPopup(viewModel.feed, viewModel::closeOverlay)
    }
}

@Composable
internal fun NativeStoryLayers(state: NativeAppState, onOpenStory: (NativeStory) -> Unit,
    onViewers: (NativeStory) -> Unit, onReply: (NativeStory, String) -> Unit,
    onClose: () -> Unit, onCloseViewers: () -> Unit,
    onSaveStory: (NativeStory, (Boolean) -> Unit) -> Unit = { _, done -> done(false) },
    onDeleteStory: (NativeStory, (Boolean) -> Unit) -> Unit = { _, done -> done(false) },
    onReportStory: (NativeStory, String, String, (Boolean, String) -> Unit) -> Unit = { _, _, _, done -> done(false, "") },
    onShareStory: (NativeStory) -> Unit = {},
    onLikeStory: (NativeStory) -> Unit = {},
    onHighlightStory: (NativeStory, String, (Boolean) -> Unit) -> Unit = { _, _, done -> done(false) },
) {
    if (state.overlay == NativeOverlay.StoryViewer || state.overlay == NativeOverlay.StoryViewers) {
        state.selectedStory?.let {
            StoryViewerOverlay(state, it, state.profile?.id == it.userId, onOpenStory, onViewers, onReply, onClose,
                onSaveStory, onDeleteStory, onReportStory, onShareStory, onLikeStory, onHighlightStory)
        }
        if (state.overlay == NativeOverlay.StoryViewers) StoryViewersOverlay(state, onCloseViewers)
    }
}

@Composable
private fun NativeMatchLayer(state: NativeAppState, viewModel: NativeAppViewModel) {
    val matched = state.newMatchProfile ?: return
    val current = state.profile ?: return
    BackHandler(onBack = viewModel::dismissNewMatch)
    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        Column(
            modifier = Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 28.dp, vertical = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                tr("Yeni Eşleşme!"),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Black,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                tr("Sen ve {{name}} birbirinizi beğendiniz. İlk mesajı göndermeye hazırsın.", "name" to matched.displayName),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(34.dp))
            Box(modifier = Modifier.fillMaxWidth().height(156.dp), contentAlignment = Alignment.Center) {
                ProfileImage(
                    current.primaryImage,
                    current.displayName,
                    Modifier.align(Alignment.CenterStart).padding(start = 24.dp).size(126.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape),
                )
                ProfileImage(
                    matched.primaryImage,
                    matched.displayName,
                    Modifier.align(Alignment.CenterEnd).padding(end = 24.dp).size(126.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape),
                )
            }
            Spacer(Modifier.height(34.dp))
            Button(
                onClick = viewModel::messageNewMatch,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) {
                Text(tr("Mesaj Gönder"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = viewModel::dismissNewMatch) {
                Text(tr("Keşfetmeye Devam Et"), color = Color.White)
            }
        }
    }
}

@Composable
internal fun NativeGlobalCallLayer(state: NativeAppState, viewModel: NativeAppViewModel) {
    if (state.callInPictureInPicture) {
        NativeCompactCall(state, viewModel, inPip = true)
        return
    }
    if (state.activeCall == null) return
    // Quick-match media belongs only to the embedded Video screen, including
    // the short interval while leaving that tab or receiving a stale assignment.
    if (state.activeCall.quickMatchSessionId.isNotBlank()) return
    // Render in the activity's entire viewport, not a dialog whose measurement can
    // fall back to WRAP_CONTENT. The underlying header/sheets are not composed.
    if (state.callMinimized) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
            NativeCompactCall(state, viewModel, inPip = false,
                modifier = Modifier.padding(top = 80.dp, end = 12.dp).width(136.dp).height(if (state.activeCall.type == "video") 184.dp else 144.dp))
        }
    } else NativeCallLayer(state, viewModel)
}

@Composable
private fun NativeCompactCall(state: NativeAppState, viewModel: NativeAppViewModel, inPip: Boolean, modifier: Modifier = Modifier) {
    val call = state.activeCall
    Surface(modifier = if (inPip) Modifier.fillMaxSize().testTag("call-pip") else modifier.testTag("call-mini"),
        color = Color(0xFF171717), shape = RoundedCornerShape(if (inPip) 0.dp else 22.dp),
        border = if (inPip) null else androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = .2f))) {
        Box(Modifier.fillMaxSize().then(if (!inPip) Modifier.clickable { viewModel.restoreCall() } else Modifier)) {
            if (call == null) return@Box
            if (call.type == "video" && call.remoteVideoTrack != null) {
                WebRtcVideoSurface(call.remoteVideoTrack, viewModel.callEglContext, false, false, Modifier.fillMaxSize())
            } else Column(Modifier.align(Alignment.Center).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ProfileImage(call.peerPhoto, call.peerName, Modifier.size(if (inPip) 56.dp else 48.dp).clip(CircleShape))
                Text(call.peerName, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1)
                Text(nativeCallStatus(call), style = MaterialTheme.typography.labelSmall, color = Color(0xFFB0B0B5), maxLines = 2, textAlign = TextAlign.Center)
            }
            if (!inPip) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = .7f)), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton(onClick = viewModel::restoreCall, modifier = Modifier.testTag("call-restore")) { TiomeLucide("external-link", Modifier.size(18.dp), Color.White, description = tr("Geri")) }
                IconButton(onClick = viewModel::hangupCall) { TiomeLucide("phone-off", Modifier.size(20.dp), Color.White, description = tr("Aramayı Bitir")) }
            }
        }
    }
}

@Composable
private fun NativeCallLayer(state: NativeAppState, viewModel: NativeAppViewModel) {
    val call = state.activeCall ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    val acceptPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val audioGranted = result[Manifest.permission.RECORD_AUDIO] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val cameraGranted = call.type != "video" || result[Manifest.permission.CAMERA] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (audioGranted && cameraGranted) viewModel.acceptIncomingCall()
    }
    fun accept() {
        val required = if (call.type == "video") arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA) else arrayOf(Manifest.permission.RECORD_AUDIO)
        val missing = required.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) viewModel.acceptIncomingCall() else acceptPermissions.launch(missing.toTypedArray())
    }

    if (call.incoming && call.status == "ringing" && call.localVideoTrack == null) {
        BackHandler(onBack = viewModel::rejectIncomingCall)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.82f)), contentAlignment = Alignment.BottomCenter) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(18.dp).navigationBarsPadding(),
                shape = RoundedCornerShape(34.dp),
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(Modifier.padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    ProfileImage(call.peerPhoto, call.peerName, Modifier.size(104.dp).clip(CircleShape))
                    Spacer(Modifier.height(16.dp))
                    Text(call.peerName, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Text(
                        if (call.type == "video") tr("Gelen görüntülü arama") else tr("Gelen sesli arama"),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(24.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(34.dp)) {
                        NativeCallButton("phone-off", tr("Reddet"), Color(0xFF525252), Color.White, 64, viewModel::rejectIncomingCall)
                        NativeCallButton("phone", tr("Kabul Et"), Color.White, Color.Black, 64, ::accept)
                    }
                }
            }
        }
        return
    }

    BackHandler(onBack = viewModel::minimizeCall)
    var showTools by remember(call.callId) { mutableStateOf(false) }
    var mirror by remember(call.callId) { mutableStateOf(true) }
    var localIsMain by remember(call.callId) { mutableStateOf(false) }
    var elapsed by remember(call.callId) { mutableIntStateOf(0) }
    LaunchedEffect(call.callId, call.status) {
        if (call.status == "connected") while (isActive) {
            elapsed = tiome.denismedia.com.nativeCallElapsedSeconds(call.connectedAtElapsed, android.os.SystemClock.elapsedRealtime())
            delay(1_000L)
        }
    }
    val status = if (call.status == "connected") "${elapsed / 60}:${(elapsed % 60).toString().padStart(2, '0')}" else nativeCallStatus(call)
    val mainTrack = if (localIsMain && !call.cameraOff) call.localVideoTrack else call.remoteVideoTrack
    val pipTrack = if (localIsMain) call.remoteVideoTrack else call.localVideoTrack
    Surface(modifier = Modifier.fillMaxSize().testTag("call-fullscreen"), color = Color.Black) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF090909), Color(0xFF181818))))) {
            if (call.type == "video" && mainTrack != null) {
                WebRtcVideoSurface(mainTrack, viewModel.callEglContext, mirror = localIsMain && mirror, overlay = false, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxWidth().height(160.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .7f), Color.Transparent))))
            } else Column(Modifier.align(Alignment.Center).offset(y = (-56).dp).padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(144.dp).clip(CircleShape).border(4.dp, Color(0xFF0A0A0A), CircleShape).padding(4.dp)) {
                    ProfileImage(call.peerPhoto, call.peerName, Modifier.fillMaxSize())
                }
                Spacer(Modifier.height(28.dp))
                Text(call.peerName, style = MaterialTheme.typography.titleLarge.copy(fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-.9).sp), color = Color.White, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Text(status.uppercase(), color = Color(0xFFD4D4D4), style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 2.52.sp), textAlign = TextAlign.Center)
                if (call.status in setOf("preparing", "connecting", "accepted")) {
                    Spacer(Modifier.height(20.dp))
                    Row(Modifier.clip(CircleShape).background(Color.White.copy(alpha = .05f)).border(1.dp, Color.White.copy(alpha = .1f), CircleShape).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlameLoader(16.dp, Color.White.copy(alpha = .75f))
                        Text(nativeCallStatus(call), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = .75f))
                    }
                }
            }
            Column(Modifier.align(Alignment.TopStart).padding(start = 72.dp, top = 32.dp, end = if (call.type == "video") 152.dp else 24.dp)) {
                Text(call.peerName, style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 28.sp), color = Color.White)
                Spacer(Modifier.height(4.dp))
                Text("${tr(if (call.type == "video") "Görüntülü arama" else "Sesli arama")} • $status", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White.copy(alpha = .75f))
                if (call.error.isNotBlank()) Text(tr(call.error), style = MaterialTheme.typography.bodySmall, color = Color(0xFFD4D4D4))
            }
            IconButton(onClick = viewModel::minimizeCall, modifier = Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 24.dp).testTag("call-minimize")) {
                TiomeLucide("chevron-down", Modifier.size(28.dp), Color.White, description = tr("Geri"))
            }
            if (call.type == "video" && pipTrack != null && (!call.cameraOff || localIsMain)) {
                WebRtcVideoSurface(
                    track = pipTrack, eglContext = viewModel.callEglContext, mirror = !localIsMain && mirror, overlay = true,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 24.dp).size(width = 112.dp, height = 160.dp).clip(RoundedCornerShape(24.dp))
                        .border(1.dp, Color.White.copy(alpha = .15f), RoundedCornerShape(24.dp))
                        .pointerInput(call.callId) { detectTapGestures(onTap = { localIsMain = !localIsMain }, onDoubleTap = { viewModel.switchCallCamera() }) },
                )
            }
            if (showTools) Column(Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 128.dp).width(256.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xF018181B)).border(1.dp, Color.White.copy(alpha = .12f), RoundedCornerShape(24.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("Arama seçenekleri"), style = MaterialTheme.typography.labelLarge, color = Color.White)
                if (call.type == "video") {
                    Row(Modifier.fillMaxWidth().clickable { viewModel.switchCallCamera() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TiomeLucide("switch-camera", Modifier.size(20.dp), Color.White); Text(tr("Kamerayı değiştir"), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(Modifier.fillMaxWidth().clickable { mirror = !mirror }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TiomeLucide("flip-horizontal-2", Modifier.size(20.dp), Color.White); Text(tr(if (mirror) "Aynayı kapat" else "Ayna görüntüsünü aç"), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                TextButton(onClick = { showTools = false }) { Text(tr("Kapat"), color = Color.White) }
            }
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 32.dp).clip(RoundedCornerShape(32.dp)).background(Color.Black.copy(alpha = .8f)).border(1.dp, Color.White.copy(alpha = .13f), RoundedCornerShape(32.dp)).padding(17.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                NativeCallButton("ellipsis-vertical", tr("Arama seçenekleri"), Color(0xFF27272A), Color.White) { showTools = !showTools }
                NativeCallButton(if (call.speakerOn) "volume-2" else "volume-x", tr("Hoparlör"), if (call.speakerOn) Color.White else Color(0xFF27272A), if (call.speakerOn) Color.Black else Color.White, onClick = viewModel::toggleCallSpeaker)
                if (call.type == "video") NativeCallButton(if (call.cameraOff) "video-off" else "camera", tr("Kamera"), if (call.cameraOff) Color(0xFF27272A) else Color.White, if (call.cameraOff) Color.White else Color.Black, onClick = viewModel::toggleCallCamera)
                NativeCallButton(if (call.microphoneMuted) "mic-off" else "mic", tr("Mikrofon"), Color.White, if (call.microphoneMuted) Color(0xFF525252) else Color.Black, onClick = viewModel::toggleCallMicrophone)
                NativeCallButton("phone-off", tr("Aramayı Bitir"), Color(0xFF525252), Color.White, 64, viewModel::hangupCall)
            }
        }
    }
}

@Composable
private fun NativeCallButton(icon: String, label: String, background: Color, tint: Color, size: Int = 56, onClick: () -> Unit) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(background).then(if (size == 64) Modifier.border(1.dp, Color.White.copy(alpha = .25f), CircleShape) else Modifier).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        TiomeLucide(icon, Modifier.size(if (size == 64) 28.dp else 24.dp), tint, description = label)
    }
}

@Composable
internal fun WebRtcVideoSurface(
    track: VideoTrack,
    eglContext: org.webrtc.EglBase.Context,
    mirror: Boolean,
    overlay: Boolean,
    modifier: Modifier,
    onFirstFrame: (() -> Unit)? = null,
) {
    val firstFrame by rememberUpdatedState(onFirstFrame)
    key(eglContext) {
        AndroidView(
            factory = { NativeRtcTextureView(it, eglContext) },
            update = { view -> view.onFirstFrame = { firstFrame?.invoke() }; view.bind(track, mirror) },
            onReset = null,
            onRelease = { it.release() },
            modifier = modifier,
        )
    }
}

@Composable
private fun nativeCallStatus(call: tiome.denismedia.com.NativeCallUiState): String = when (call.status) {
    "preparing" -> tr(if (call.type == "video") "Kamera açılıyor..." else "Ses hazırlanıyor...")
    "connecting" -> tr("Görüntü ve ses bağlantısı tamamlanıyor...")
    "ringing" -> tr(if (call.incoming) "Bir kullanıcı seni arıyor." else "Karşı taraf aranıyor...")
    "accepted" -> tr("Görüntü ve ses bağlantısı tamamlanıyor...")
    "connected" -> tr("Görüşme devam ediyor")
    "no_answer" -> tr("Yanıt Yok")
    "rejected" -> tr("Kullanıcı Meşgul")
    "ended" -> tr("Arama sonlandı")
    else -> tr("Görüntü bağlantısı hazırlanıyor...")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BlockedAccountsOverlay(state: NativeAppState, viewModel: NativeAppViewModel) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            SettingsSubpageHeader("Engellenen Hesaplar", viewModel::closeOverlay)
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    item {
                        Text(
                            tr("Burada, engellemiş olduğunuz kullanıcıların listesini görebilirsiniz. Dilediğiniz zaman engellerini kaldırarak onlarla tekrar eşleşme ve mesajlaşma durumunu aktif hale getirebilirsiniz."),
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.5.sp),
                            color = Color(if (tiomeIsDark()) 0xFF71717A else 0xFFA1A1AA),
                        )
                    }
                    when {
                        state.isLoading -> item { Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) { FlameLoader(36.dp) } }
                        state.blockedUsers.isEmpty() -> item {
                            Text(tr("Engellenmiş herhangi bir kullanıcı bulunmamaktadır."), Modifier.fillMaxWidth().padding(vertical = 48.dp).padding(horizontal = 28.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = Color(0xFFA1A1AA))
                        }
                        else -> items(state.blockedUsers, key = { it.id }) { block ->
                        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth().tiomeCssShadow(22.dp, 12.dp, 3.dp, Color.Black.copy(alpha = .03f))) {
                            Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                                ProfileImage(block.toPhoto, block.toName, Modifier.size(48.dp).clip(CircleShape))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(block.toName, style = MaterialTheme.typography.titleSmall)
                                    Text(SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(block.timestamp)), style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 15.sp), color = Color(0xFFA1A1AA))
                                }
                                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black).clickable { viewModel.unblock(block) }.padding(horizontal = 14.dp, vertical = 6.dp)) {
                                    Text(tr("Engeli Kaldır"), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PoliciesOverlay(onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var browserFailed by remember { mutableStateOf(false) }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            SettingsSubpageHeader("Sözleşmeler ve Gizlilik İlkeleri", onClose)
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(tiome.denismedia.com.NativePolicyLinks.links, key = { it.url }) { link ->
                    Surface(Modifier.fillMaxWidth().tiomeCssShadow(26.dp, 28.dp, 8.dp, Color.Black.copy(alpha = .16f))
                        .clickable { browserFailed = !tiome.denismedia.com.NativePolicyLinks.open(context, link) },
                        shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                        Row(Modifier.padding(21.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TiomeLucide(if (link == tiome.denismedia.com.NativePolicyLinks.links.first()) "shield-check" else "lock", Modifier.size(24.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(link.title, style = MaterialTheme.typography.titleSmall)
                                Text(link.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TiomeLucide("external-link", Modifier.size(18.dp))
                        }
                    }
                }
                item {
                    Box(Modifier.fillMaxWidth().height(54.dp).background(Color.Black, CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                        Text(tr("Kapat"), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = Color.White, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
    if (browserFailed) AlertDialog(onDismissRequest = { browserFailed = false },
        text = { Text(tr("Bir hata oluştu.")) },
        confirmButton = { TextButton(onClick = { browserFailed = false }) { Text(tr("Kapat")) } })
}

@Composable
private fun PolicySection(emoji: String, title: String, last: Boolean = false, headingGap: androidx.compose.ui.unit.Dp = 6.dp, content: @Composable () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(emoji, style = MaterialTheme.typography.bodyMedium)
            Text(tr(title), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = (-.21).sp))
        }
        Spacer(Modifier.height(headingGap))
        content()
        if (!last) {
            Spacer(Modifier.height(16.dp))
            Divider(color = Color(if (tiomeIsDark()) 0xFF27272A else 0xFFF4F4F5))
        }
    }
}

@Composable
private fun PolicyParagraph(parts: List<Pair<String, Boolean>>) {
    val translated = parts.map { (source, bold) -> tr(source) to bold }
    val paragraph = buildAnnotatedString {
        translated.forEachIndexed { index, (text, bold) ->
            if (index > 0) append(' ')
            withStyle(SpanStyle(fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)) { append(text) }
        }
    }
    Text(paragraph, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.5.sp), color = Color(if (tiomeIsDark()) 0xFFA1A1AA else 0xFF71717A))
}

@Composable
private fun DiscoveryFiltersOverlay(state: NativeAppState, viewModel: NativeAppViewModel) {
    val profile = state.profile ?: return
    var interestedIn by rememberSaveable(profile.id) { mutableStateOf(profile.interestedIn.ifBlank { "Her İkisi" }) }
    var maxDistance by rememberSaveable(profile.id) { mutableStateOf(profile.maxDistance.toFloat()) }
    var global by rememberSaveable(profile.id) { mutableStateOf(profile.globalDiscoveryEnabled) }
    val form: @Composable () -> Unit = {
        Text(tr("Kiminle Tanışmak İstiyorsun?"), Modifier.fillMaxWidth().padding(bottom = 12.dp), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 14.sp, lineHeight = 20.sp), textAlign = TextAlign.Start)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Kadın", "Erkek", "Her İkisi").forEach { option ->
                val selected = interestedIn == option
                Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp)).background(if (selected) MaterialTheme.colorScheme.onSurface.copy(alpha = if (tiomeIsDark()) .1f else .05f) else MaterialTheme.colorScheme.surface)
                    .border(1.dp, if (selected) Color.Black else MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)).clickable { interestedIn = option }, contentAlignment = Alignment.Center) {
                    Text(tr(option), style = MaterialTheme.typography.bodyLarge, color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Surface(Modifier.fillMaxWidth().tiomeCssShadow(24.dp, 28.dp, 8.dp, Color.Black.copy(alpha = if (tiomeIsDark()) .16f else .04f)),
            shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
            Column(Modifier.padding(17.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) { TiomeLucide("target", Modifier.size(16.dp)); Spacer(Modifier.width(8.dp)); Text(tr("Maksimum Mesafe"), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, lineHeight = 21.sp)) }
                    Text("${maxDistance.toInt()} km", style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold))
                }
                Spacer(Modifier.height(16.dp))
                NativeFilterDistanceSlider(maxDistance) { maxDistance = it.toInt().toFloat() }
            }
        }
        Spacer(Modifier.height(24.dp))
            Surface(Modifier.fillMaxWidth().testTag("discovery-filter-world").clickable { global = !global }.tiomeCssShadow(24.dp, 28.dp, 8.dp, Color.Black.copy(alpha = if (tiomeIsDark()) .16f else .04f)),
                shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (tiomeIsDark()) .1f else .05f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) { TiomeLucide("globe", Modifier.size(20.dp)) }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr("Tüm Dünya ile Tanış"), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, lineHeight = 20.sp))
                        Text(tr("Açıldığında 100 km sınırı kalkar ve profiller yakından uzağa sıralanır."), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(16.dp))
                    Box(Modifier.size(48.dp, 28.dp).testTag("discovery-filter-world-toggle").background(if (global) Color.Black else Color(if (tiomeIsDark()) 0xFF3F3F46 else 0xFFD4D4D8), CircleShape)) {
                        Box(Modifier.offset(x = if (global) 24.dp else 4.dp, y = 4.dp).size(20.dp).background(Color.White, CircleShape))
                    }
                }
            }
    }
    val applyAction: @Composable () -> Unit = {
        Box(Modifier.fillMaxWidth().height(54.dp).testTag("discovery-filter-apply").alpha(if (state.discoverySettingsSaving) .6f else 1f).background(Color.Black, CircleShape).border(1.dp, if (tiomeIsDark()) Color(0xFF525252) else Color.Black, CircleShape)
            .clickable(enabled = !state.discoverySettingsSaving) { viewModel.saveDiscoveryFilters(interestedIn, maxDistance.toInt(), global) }, contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.discoverySettingsSaving) FlameLoader(20.dp, Color.White) else TiomeLucide("circle-check-big", Modifier.size(20.dp), Color.White)
                Text(tr("Uygula"), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
            }
        }
    }
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)).clickable {},
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().clickable {},
            shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp),
            color = MaterialTheme.colorScheme.background,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(Modifier.padding(start = 21.dp, end = 21.dp, top = 17.dp, bottom = 33.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally).width(48.dp).height(6.dp).clip(CircleShape).background(Color(if (tiomeIsDark()) 0xFF3F3F46 else 0xFFD4D4D8)))
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Arama Ayarları"), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.surface, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape).clickable(onClick = viewModel::closeOverlay), contentAlignment = Alignment.Center) { TiomeLucide("x", Modifier.size(20.dp), description = tr("Kapat")) }
                }
                Spacer(Modifier.height(28.dp))
                Box(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).testTag("discovery-filter-form")) {
                    Column { form() }
                }
                Spacer(Modifier.height(24.dp))
                applyAction()
            }
        }
    }
}

@Composable
private fun NativeFilterDistanceSlider(value: Float, onChange: (Float) -> Unit) {
    val fraction = ((value - 1f) / 99f).coerceIn(0f, 1f)
    BoxWithConstraints(Modifier.fillMaxWidth().height(36.dp)) {
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(8.dp).background(if (tiomeIsDark()) Color.White.copy(alpha = .25f) else Color(0xFFFAFAFA), CircleShape))
        Box(Modifier.align(Alignment.CenterStart).fillMaxWidth(fraction).height(8.dp).background(Color.Black, CircleShape))
        Box(Modifier.align(Alignment.CenterStart).offset(x = maxWidth * fraction - 14.dp).size(28.dp).background(if (tiomeIsDark()) Color(0xFF09090B) else Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(20.dp).background(Color.Black, CircleShape))
        }
        Slider(value, onChange, Modifier.fillMaxSize().alpha(0f), valueRange = 1f..100f, steps = 98)
    }
}

@Composable
private fun ProfilePreviewOverlay(profile: NativeProfile, isOwnProfile: Boolean, viewModel: NativeAppViewModel) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)).systemBarsPadding().navigationBarsPadding().padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 360.dp).fillMaxHeight(),
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 20.dp,
        ) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                item {
                    Box(Modifier.fillMaxWidth().aspectRatio(4f / 5f)) {
                        ProfileImage(profile.primaryImage, profile.displayName, Modifier.fillMaxSize())
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .8f)))))
                        IconButton(
                            onClick = viewModel::closeOverlay,
                            modifier = Modifier.align(Alignment.TopEnd).padding(14.dp).clip(CircleShape).background(Color.Black.copy(alpha = .45f)),
                        ) { Icon(Icons.Outlined.Close, tr("Profil ön izlemesini kapat"), tint = Color.White) }
                        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp)) {
                            Text(
                                "${profile.displayName}${if (profile.age > 0) ", ${profile.age}" else ""}",
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color.White,
                            )
                            if (profile.distanceKm != null) Text(tr("{{count}} km uzakta", "count" to profile.distanceKm.rounded()), color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                item {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(tr("Hakkında"), style = MaterialTheme.typography.titleMedium)
                            Text(
                                profile.bio.ifBlank { tr("Henüz hakkında bilgisi eklenmemiş.") },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        listOf(
                            tr("Tanışma Amacı") to profile.relationshipGoal,
                            tr("Meslek") to profile.occupation,
                            tr("Eğitim") to profile.education,
                        ).filter { it.second.isNotBlank() }.forEach { (label, value) ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            ) {
                                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                    Text(label.uppercase(tiomeUiLocale()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(3.dp))
                                    Text(if (label == tr("Tanışma Amacı")) tr(value) else value, style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                        if (profile.interests.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                Text(tr("Hobiler"), style = MaterialTheme.typography.titleMedium)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(profile.interests, key = { it }) { interest ->
                                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                                            Text(interest, Modifier.padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                        if (profile.images.size > 1) {
                            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                Text(tr("Fotoğraflar"), style = MaterialTheme.typography.titleMedium)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(profile.images.drop(1)) { image ->
                                        ProfileImage(image, profile.displayName, Modifier.size(96.dp).clip(RoundedCornerShape(14.dp)))
                                    }
                                }
                            }
                        }
                        if (!isOwnProfile) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                RoundAction(Icons.Rounded.Clear, tr("Geç"), viewModel::passSelectedProfile, MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.width(22.dp))
                                RoundAction(Icons.Rounded.Favorite, tr("Beğen"), viewModel::likeSelectedProfile, MaterialTheme.colorScheme.onBackground, MaterialTheme.colorScheme.background)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryComposerOverlay(state: NativeAppState, viewModel: NativeAppViewModel) {
    NativeMediaComposer(busy = state.isSending, onClose = viewModel::closeOverlay,
        onShare = { uri, _, complete -> viewModel.publishStory(uri, "", complete) })
}

@Composable
private fun ChatMediaComposerOverlay(
    state: NativeAppState,
    chat: NativeChatSummary,
    viewModel: NativeAppViewModel,
    onClose: () -> Unit,
) {
    NativeMediaComposer(chatName = chat.otherName, busy = state.isSending, onClose = onClose,
        onShare = { uri, viewLimit, complete -> viewModel.sendMedia(uri, "", viewLimit, complete) })
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun ChatOverlay(state: NativeAppState, chat: NativeChatSummary, viewModel: NativeAppViewModel) {
    var draft by remember(chat.chatId) { mutableStateOf(viewModel.chatDraft(chat.chatId)) }
    var replyTo by remember(chat.chatId) { mutableStateOf<NativeChatMessage?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val recorder = remember(chat.chatId) { NativeVoiceRecorder(context) }
    var recording by remember(chat.chatId) { mutableStateOf(false) }
    var voiceDraft by remember(chat.chatId) { mutableStateOf<java.io.File?>(null) }
    var recordingSeconds by remember(chat.chatId) { mutableStateOf(0) }
    LaunchedEffect(recording) {
        if (recording) {
            recordingSeconds = 0
            while (recording && recordingSeconds < 120) { delay(1000L); recordingSeconds += 1 }
            if (recording) { voiceDraft = recorder.stop(); recording = false }
        }
    }
    var showMediaComposer by remember(chat.chatId) { mutableStateOf(false) }
    var showFeatureLock by remember(chat.chatId) { mutableStateOf(false) }
    var selectedMessage by remember(chat.chatId) { mutableStateOf<NativeChatMessage?>(null) }
    var editingMessage by remember(chat.chatId) { mutableStateOf<NativeChatMessage?>(null) }
    var editDraft by remember(chat.chatId) { mutableStateOf("") }
    var activeMedia by remember(chat.chatId) { mutableStateOf<NativeChatMessage?>(null) }
    var activeMediaUrl by remember(chat.chatId) { mutableStateOf("") }
    var activeMediaFile by remember(chat.chatId) { mutableStateOf<java.io.File?>(null) }
    var openingMediaId by remember(chat.chatId) { mutableStateOf("") }
    var pendingCallType by remember(chat.chatId) { mutableStateOf("") }
    var chatMenu by remember(chat.chatId) { mutableStateOf(false) }
    var chatAction by remember(chat.chatId) { mutableStateOf("") }
    val otherOnline = rememberNativeOnline(chat.otherUserId)
    val listState = remember(chat.chatId) { LazyListState() }
    val currentChatState by rememberUpdatedState(state)
    var lastAutoScrollTimestamp by remember(chat.chatId) { mutableStateOf<Long?>(null) }
    var automaticScroll by remember(chat.chatId) { mutableStateOf(false) }
    val visibleMessages = state.messages.filter { state.profile?.id !in it.deletedFor || it.id in state.dissolvingMessages }.takeLast(state.visibleMessageLimit)
    val translationRevision by viewModel.translations.revision.collectAsStateWithLifecycle()
    val translatedMessages by viewModel.translations.translations.collectAsStateWithLifecycle()
    val translationError by viewModel.translations.error.collectAsStateWithLifecycle()
    val translationUid = state.profile?.id.orEmpty()
    val translationSettings = remember(translationUid, translationRevision) { viewModel.translations.settings(translationUid) }
    val translationTarget = tiome.denismedia.com.NativeI18n.resolvedTag(state.languageTag)
    val translationPremium = state.profile?.isPremium == true
    val translationLifecycle = LocalLifecycleOwner.current
    val currentTranslationMessages by rememberUpdatedState(visibleMessages)
    val translationVersions = visibleMessages.filter { tiome.denismedia.com.nativeTranslationEligible(it, translationUid) }.map { it.id to it.text }
    LaunchedEffect(chat.chatId, translationVersions, translationUid, translationTarget, translationSettings, translationPremium, translationRevision) {
        translationLifecycle.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.key.toString() }.toSet() }
                .distinctUntilChanged().collectLatest { ids ->
                    viewModel.translations.loadVisible(translationUid, translationPremium, translationTarget,
                        currentTranslationMessages.filter { it.id in ids }, translationSettings)
                }
        }
    }
    val arrivalTracker = remember(chat.chatId) { NativeMessageArrivalTracker() }
    val messageArrivalKeys = visibleMessages.map { NativeMessageArrivalKey(it.id, it.timestamp) }
    val arrivingMessageIds = remember(chat.chatId, messageArrivalKeys, state.isLoading) {
        arrivalTracker.consume(messageArrivalKeys, state.isLoading)
    }
    val newestTimestamp = visibleMessages.maxOfOrNull { it.timestamp } ?: 0L
    val currentNewestTimestamp by rememberUpdatedState(newestTimestamp)
    LaunchedEffect(activeMedia?.id, state.messages) {
        val active = activeMedia ?: return@LaunchedEffect
        val latest = state.messages.firstOrNull { it.id == active.id } ?: return@LaunchedEffect
        // Consuming the final permitted view must not interrupt that same allowed playback.
        if (latest.recalled || latest.deleted || state.profile?.id in latest.deletedFor) {
            activeMediaFile?.delete()
            activeMediaFile = null
            activeMedia = null
            activeMediaUrl = ""
        }
    }
    LaunchedEffect(chat.chatId, listState) {
        var previousHeight = 0
        var wasAtEnd = true
        snapshotFlow {
            NativeChatViewportSample(listState.layoutInfo.viewportSize.height, !listState.canScrollForward,
                listState.layoutInfo.totalItemsCount, currentNewestTimestamp)
        }.distinctUntilChanged().collect { viewport ->
            val newMessage = shouldAutoScrollNativeChat(lastAutoScrollTimestamp, viewport.newestTimestamp)
            val resizedAtEnd = shouldFollowNativeChatResize(previousHeight, viewport.height, wasAtEnd)
            if (viewport.height > 0 && viewport.items > 0 && (newMessage || resizedAtEnd)) {
                automaticScroll = true
                try {
                    withFrameNanos { }
                    val lastIndex = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                    if (lastAutoScrollTimestamp == null || resizedAtEnd) listState.scrollToItem(lastIndex)
                    else listState.animateScrollToItem(lastIndex)
                    if (viewport.newestTimestamp > 0L) lastAutoScrollTimestamp = viewport.newestTimestamp
                } finally { automaticScroll = false }
            }
            previousHeight = viewport.height
            wasAtEnd = !listState.canScrollForward
        }
    }
    LaunchedEffect(chat.chatId, listState) {
        snapshotFlow { !automaticScroll && listState.isScrollInProgress && listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 72 }
            .distinctUntilChanged().collect { atTop ->
                val latest = currentChatState
                if (atTop && !latest.isLoading && !latest.isLoadingOlderMessages && (latest.hasMoreMessages || latest.visibleMessageLimit < latest.messages.size)) viewModel.loadOlderMessages()
            }
    }
    val lastOwnReadMessageId = state.messages.lastOrNull { it.senderId == state.profile?.id && it.read && nativeMessageNotice(it) == null }?.id.orEmpty()
    DisposableEffect(chat.chatId) {
        onDispose {
            if (recorder.isRecording) recorder.cancel()
            activeMediaFile?.delete()
        }
    }
    val messageCount = maxOf(
        state.profile?.chatProgress?.get(chat.otherUserId) ?: 0,
        state.messages.count { !it.id.startsWith("empty-") && state.profile?.id !in it.deletedFor },
    ).coerceAtMost(30)
    val featuresUnlocked = messageCount >= 30
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            runCatching { recorder.start() }.onSuccess { recording = true }.onFailure { viewModel.reportMediaError("Ses kaydı başlatılamadı.") }
        }
    }
    val callPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val audioGranted = result[Manifest.permission.RECORD_AUDIO] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val cameraGranted = pendingCallType != "video" || result[Manifest.permission.CAMERA] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (audioGranted && cameraGranted) viewModel.startSelectedChatCall(pendingCallType)
        pendingCallType = ""
    }
    fun requestCall(type: String) {
        if (!featuresUnlocked) {
            showFeatureLock = true
            return
        }
        pendingCallType = type
        val required = if (type == "video") arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA) else arrayOf(Manifest.permission.RECORD_AUDIO)
        val missing = required.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) {
            viewModel.startSelectedChatCall(type)
            pendingCallType = ""
        } else {
            callPermissions.launch(missing.toTypedArray())
        }
    }
    Surface(modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        val compactChat = maxHeight < 360.dp
        val crampedChat = maxHeight < 240.dp
        val bubbleWidthFraction = nativeChatBubbleWidthFraction(maxHeight.value)
        val chatFontScale = LocalDensity.current.fontScale
        val headerHeight = maxOf(if (crampedChat) 52f else 60f, (16.25f + if (crampedChat) 12f else 15f) * chatFontScale + 8f).dp
        val composerHeight = maxOf(nativeChatComposerHeightDp(maxHeight.value, LocalDensity.current.fontScale), if (voiceDraft != null) 80f else 0f).dp
        Column(modifier = Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(headerHeight).testTag("chat-header").background(MaterialTheme.colorScheme.background).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ChatIconPill("arrow-left", tr("Geri"), onClick = viewModel::closeOverlay)
                Spacer(Modifier.width(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).clickable(onClick = viewModel::openSelectedChatProfile)) {
                        ProfileImage(chat.otherPhoto, chat.otherName, Modifier.size(36.dp).clip(CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(chat.otherName, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp, lineHeight = 16.25.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (state.matches.any { it.id == chat.otherUserId && it.isPremium }) NativePremiumBadge(16.dp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (otherOnline) OnlineDot(Modifier.size(10.dp))
                                val statusText = if (state.otherUserTyping) tr("yazıyor...") else if (otherOnline) tr("Çevrim içi") else tr("Çevrim dışı")
                                Text(
                                    if (crampedChat && !featuresUnlocked) "$statusText • $messageCount/30 🔒" else statusText,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = if (crampedChat) 9.sp else 10.sp, lineHeight = if (crampedChat) 12.sp else 15.sp), color = if (otherOnline) Color(0xFF22C55E) else Color(0xFF71717A), maxLines = 1,
                                )
                            }
                        }
                }
                Spacer(Modifier.width(4.dp))
                ChatIconPill("video", tr("Görüntülü arama"), tint = if (featuresUnlocked) Color.White else Color(0xFF3F3F46), enabled = state.activeCall == null) { requestCall("video") }
                Spacer(Modifier.width(2.dp))
                ChatIconPill("phone", tr("Sesli arama"), tint = if (featuresUnlocked) Color.White else Color(0xFF3F3F46), enabled = state.activeCall == null) { requestCall("voice") }
                Spacer(Modifier.width(2.dp))
                Box {
                    ChatIconPill("ellipsis-vertical", tr("Seçenekler")) { chatMenu = true }
                    DropdownMenu(expanded = chatMenu, onDismissRequest = { chatMenu = false }, shape = RoundedCornerShape(16.dp), containerColor = Color(0xFF18181B), modifier = Modifier.width(192.dp)) {
                        listOf("shield-alert" to "Şikayet Et", "ban" to "Engelle", "trash-2" to "Sohbeti Temizle").forEach { (icon, label) ->
                            DropdownMenuItem(text = { Text(tr(label), fontSize = 14.sp) }, leadingIcon = { TiomeLucide(icon, Modifier.size(16.dp)) }, onClick = { chatMenu = false; chatAction = label })
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF262626)))
            if (translationPremium && translationSettings.enabled && translationError.isNotBlank()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(if (translationError == "translation_busy") "Çeviri kotası doldu. Orijinal mesaj gösteriliyor." else "Çeviri şu anda kullanılamıyor. Orijinal mesaj gösteriliyor."), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(viewModel.translations::retry) { Text(tr("Tekrar dene"), style = MaterialTheme.typography.bodySmall) }
                }
            }
            if (!featuresUnlocked && !crampedChat) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = if (compactChat) 6.dp else 12.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = tiomeGlassColor(), border = androidx.compose.foundation.BorderStroke(1.dp, tiomeGlassLine()),
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = if (compactChat) 6.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        TiomeLucide("shield", Modifier.size(14.dp), Color.White)
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Sohbet Seviyesi:").uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .5.sp), color = Color(0xFFA3A3A3))
                        Box(Modifier.weight(1f).padding(horizontal = 12.dp).height(10.dp).clip(CircleShape).background(Color(0xFF262626))) { Box(Modifier.fillMaxHeight().fillMaxWidth(messageCount / 30f).clip(CircleShape).background(Brush.horizontalGradient(listOf(Color.Black, Color(0xFF737373))))) }
                        Text("$messageCount / 30 🔒 ${tr("Kilitli")}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                    }
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                if (state.isLoading && state.messages.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { FlameLoader(size = 46.dp) }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().testTag("chat-message-list"), contentPadding = PaddingValues(horizontal = 16.dp, vertical = if (crampedChat) 2.dp else if (compactChat) 8.dp else 16.dp),
                        verticalArrangement = Arrangement.spacedBy(if (crampedChat) 4.dp else if (compactChat) 10.dp else 16.dp),
                    ) {
                        item(key = "history-status") {
                            val showHistory = state.isLoadingOlderMessages || (!state.hasMoreMessages && state.visibleMessageLimit >= state.messages.size)
                            Box(Modifier.fillMaxWidth().height(if (showHistory) 28.dp else 0.dp), contentAlignment = Alignment.Center) {
                                if (state.isLoadingOlderMessages) FlameLoader(16.dp)
                                else if (!state.hasMoreMessages && state.visibleMessageLimit >= state.messages.size) Text(tr("Sohbet Başı"), Modifier.background(MaterialTheme.colorScheme.surfaceVariant, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp, lineHeight = 13.5.sp, fontWeight = FontWeight.Bold, letterSpacing = .45.sp), color = Color(0xFF71717A))
                            }
                        }
                        items(visibleMessages, key = { it.id }) { message ->
                            val mine = message.senderId == state.profile?.id
                            val arrivalProgress = remember(message.id) {
                                Animatable(if (message.id in arrivingMessageIds) 0f else 1f)
                            }
                            LaunchedEffect(message.id) {
                                arrivalProgress.animateTo(1f, animationSpec = tween(durationMillis = 240))
                            }
                            Box(Modifier.graphicsLayer {
                                val entering = 1f - arrivalProgress.value
                                alpha = arrivalProgress.value
                                translationX = (if (mine) 10f else -10f) * density * entering
                                translationY = 8f * density * entering
                                scaleX = 1f - .08f * entering
                                scaleY = 1f - .08f * entering
                                transformOrigin = TransformOrigin(if (mine) 1f else 0f, 1f)
                            }) {
                                NativeDissolvingMessage(message.id, message.id in state.dissolvingMessages,
                                    onFinished = { viewModel.finishMessageDissolve(chat.chatId, message.id) }) {
                                MessageBubble(
                                    message = state.dissolvingMessages[message.id] ?: message,
                                    interactive = message.id !in state.dissolvingMessages,
                                    mine = mine,
                                    maxWidthFraction = bubbleWidthFraction,
                                    viewerUid = state.profile?.id.orEmpty(),
                                    opening = openingMediaId == message.id,
                                    isLastOwnRead = message.id == lastOwnReadMessageId,
                                    translation = if (translationPremium && translationSettings.enabled) translatedMessages[tiome.denismedia.com.nativeTranslationKey(translationUid, message, translationTarget)] else null,
                                    translationSettings = translationSettings,
                                    onDoubleTap = { viewModel.toggleHeart(message) },
                                    onLongPress = { selectedMessage = message },
                                    onReply = { replyTo = message },
                                    onOpenSharedContent = { viewModel.openSharedContent(message) },
                                    onOpenMedia = {
                                        openingMediaId = message.id
                                        viewModel.openMessageMedia(
                                            message = message,
                                            onOpened = { opened, playbackUrl, temporaryFile ->
                                                activeMediaFile?.delete()
                                                activeMedia = opened
                                                activeMediaUrl = playbackUrl
                                                activeMediaFile = temporaryFile
                                            },
                                            onFinished = { openingMediaId = "" },
                                        )
                                    },
                                )
                                }
                            }
                        }
                        if (state.otherUserTyping) item(key = "typing-${chat.chatId}") {
                            Surface(
                                modifier = Modifier.width(58.dp),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text("•••", modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Black)
                            }
                        }
                        item { Spacer(Modifier.height(if (crampedChat) 0.dp else 6.dp)) }
                    }
                }
            }
            if (replyTo != null) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${tr("Mesaja Yanıt Ver")}: ${(replyTo?.senderName ?: "").ifBlank { chat.otherName }}", style = MaterialTheme.typography.labelMedium)
                            Text(replyTo?.let { localizedMessageText(it) }.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton(onClick = { replyTo = null }) { Icon(Icons.Outlined.Close, tr("Yanıtı iptal et")) }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(composerHeight).testTag("chat-composer").padding(start = 12.dp, end = 12.dp, top = if (crampedChat) 4.dp else if (compactChat) 6.dp else 8.dp, bottom = if (crampedChat) 4.dp else if (compactChat) 6.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (voiceDraft != null) Row(Modifier.weight(1f).clip(CircleShape).background(Color(0xFF262626)).border(1.dp, tiomeGlassLine(), CircleShape).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioMessagePlayer(Uri.fromFile(voiceDraft).toString(), modifier = Modifier.weight(1f), compact = false)
                    ChatIconPill("trash-2", tr("Ses kaydını sil"), size = 36, iconSize = 16, enabled = !state.isSending) { voiceDraft?.delete(); voiceDraft = null }
                    ChatIconPill("send", tr("Gönder"), size = 36, iconSize = 16, enabled = !state.isSending) { voiceDraft?.let { file -> viewModel.sendVoice(file) { success -> if (success && voiceDraft == file) voiceDraft = null } } }
                } else {
                ChatIconPill("image", tr("Fotoğraf veya Video Paylaş"), size = 40, iconSize = 20) { if (featuresUnlocked) showMediaComposer = true else showFeatureLock = true }
                BasicTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        viewModel.saveChatDraft(chat.chatId, it)
                        viewModel.updateTyping(it.isNotBlank())
                    },
                    modifier = Modifier.weight(1f).clip(CircleShape).background(Color(0xFF262626)).border(1.dp, tiomeGlassLine(), CircleShape).padding(horizontal = 16.dp, vertical = if (compactChat) 6.dp else 10.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White), cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White), singleLine = true,
                    decorationBox = { field -> Box { if (draft.isEmpty()) Text(tr("Mesaj yaz..."), style = MaterialTheme.typography.bodyMedium, color = Color(0xFFA1A1AA)); field() } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        val sending = draft
                        viewModel.sendMessage(sending, replyTo) { success ->
                            if (success && draft == sending) { draft = ""; replyTo = null }
                        }
                    }),
                )
                if (draft.isBlank()) Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(if (recording) Color(0xFF525252) else Color(0xFF737373)).clickable(enabled = !state.isSending, role = Role.Button,
                    onClick = {
                        if (recording) {
                            voiceDraft = recorder.stop()
                            recording = false
                        } else if (!featuresUnlocked) {
                            showFeatureLock = true
                        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            runCatching { recorder.start() }.onSuccess { recording = true }.onFailure { viewModel.reportMediaError("Ses kaydı başlatılamadı.") }
                        } else {
                            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    ),
                ) {
                    if (recording) Box(Modifier.size(12.dp).background(Color.White, RoundedCornerShape(2.dp))) else TiomeLucide("mic", Modifier.size(20.dp), Color.White, description = tr("Ses kaydını başlat"))
                }
                else Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(Color.Black).clickable(enabled = draft.isNotBlank() && !state.isSending, role = Role.Button,
                    onClick = {
                        val sending = draft
                        viewModel.sendMessage(sending, replyTo) { success ->
                            if (success && draft == sending) { draft = ""; replyTo = null }
                        }
                    },
                    ),
                ) {
                    if (state.isSending) FlameLoader(size = 16.dp, tint = Color.White)
                    else TiomeLucide("send", Modifier.size(16.dp), Color.White, description = tr("Gönder"))
                }
                }
            }
        }
    }
    }
    if (chatAction.isNotBlank()) ChatActionDialog(chatAction, state, chat, viewModel) { chatAction = "" }
    selectedMessage?.let { message ->
        NativeMessageActions(message, message.senderId == state.profile?.id, localizedMessageText(message),
            onReaction = { viewModel.toggleMessageReaction(message, it); selectedMessage = null },
            onReply = { replyTo = message; selectedMessage = null },
            onEdit = { editDraft = message.text; editingMessage = message; selectedMessage = null },
            onRecall = { viewModel.recallMessage(message); selectedMessage = null },
            onDelete = { viewModel.deleteMessageForMe(message); selectedMessage = null },
            onClose = { selectedMessage = null })
    }
    editingMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text(tr("Mesajı Düzelt")) },
            text = { OutlinedTextField(value = editDraft, onValueChange = { editDraft = it.take(1_000) }, modifier = Modifier.fillMaxWidth(), singleLine = true) },
            confirmButton = { TextButton(onClick = { viewModel.editMessage(message, editDraft); editingMessage = null }, enabled = editDraft.isNotBlank()) { Text(tr("Güncelle")) } },
            dismissButton = { TextButton(onClick = { editingMessage = null }) { Text(tr("Vazgeç")) } },
        )
    }
    if (showFeatureLock) {
        AlertDialog(
            onDismissRequest = { showFeatureLock = false },
            title = { Text(tr("Özellik Kilitli")) },
            text = { Text(tr("Görsel, sesli kayıt ve görüntülü/sesli arama yapabilmeniz için karşı taraf ile en az 30 mesajlaşmanız gerekmektedir.")) },
            confirmButton = { TextButton(onClick = { showFeatureLock = false }) { Text(tr("Anladım, Sohbete Devam Et")) } },
        )
    }
    if (showMediaComposer) {
        ChatMediaComposerOverlay(state, chat, viewModel, onClose = { showMediaComposer = false })
    }
    activeMedia?.let { message ->
        MessageMediaOverlay(
            message = message,
            playbackUrl = activeMediaUrl,
            viewerUid = state.profile?.id.orEmpty(),
            onClose = {
                activeMediaFile?.delete()
                activeMediaFile = null
                activeMedia = null
                activeMediaUrl = ""
            },
        )
    }
    state.selectedProfile?.takeIf { it.id == chat.otherUserId }?.let { profile ->
        ChatProfileDetailsOverlay(profile, viewModel::closeSelectedChatProfile)
    }
}

@Composable
private fun ChatProfileDetailsOverlay(profile: NativeProfile, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    ProfileImage(profile.primaryImage, profile.displayName, Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .12f)))
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(14.dp).clip(CircleShape).background(Color.Black.copy(alpha = .42f)),
                    ) { Icon(Icons.Rounded.ArrowBack, tr("Geri"), tint = Color.White) }
                    Column(Modifier.align(Alignment.BottomStart).padding(22.dp)) {
                        Text("${profile.displayName}${if (profile.age > 0) ", ${profile.age}" else ""}", style = MaterialTheme.typography.displayMedium, color = Color.White)
                        profile.distanceKm?.let { Text(tr("{{count}} km uzakta", "count" to it.rounded()), color = Color.White.copy(alpha = .82f)) }
                    }
                }
            }
            item {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr("Hakkında"), style = MaterialTheme.typography.headlineMedium)
                    Text(profile.bio.ifBlank { tr("Henüz hakkında bilgisi eklenmemiş.") }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (profile.interests.isNotEmpty()) {
                        Text(tr("İlgi Alanları"), style = MaterialTheme.typography.titleLarge)
                        Text(profile.interests.joinToString("  ·  "), style = MaterialTheme.typography.bodyLarge)
                    }
                    if (profile.relationshipGoal.isNotBlank()) Text("${tr("Tanışma Amacı")}: ${tr(profile.relationshipGoal)}", style = MaterialTheme.typography.bodyMedium)
                    if (profile.occupation.isNotBlank()) Text("${tr("Meslek")}: ${profile.occupation}", style = MaterialTheme.typography.bodyMedium)
                    if (profile.education.isNotBlank()) Text("${tr("Eğitim")}: ${profile.education}", style = MaterialTheme.typography.bodyMedium)
                    profile.images.drop(1).forEachIndexed { index, image ->
                        ProfileImage(image, "${profile.displayName} ${index + 2}", Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(28.dp)))
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MessageBubble(
    message: NativeChatMessage,
    mine: Boolean,
    viewerUid: String,
    opening: Boolean,
    isLastOwnRead: Boolean,
    onDoubleTap: () -> Unit,
    onLongPress: () -> Unit,
    onReply: () -> Unit,
    onOpenMedia: () -> Unit,
    interactive: Boolean = true,
    onOpenSharedContent: () -> Unit = {},
    translation: tiome.denismedia.com.NativeMessageTranslation? = null,
    translationSettings: tiome.denismedia.com.NativeTranslationSettings = tiome.denismedia.com.NativeTranslationSettings(),
    maxWidthFraction: Float = .75f,
) {
    if (nativeMessageNotice(message) != null) {
        NativeChatNotice(message.id, localizedMessageText(message), Modifier.twoSecondLongPress(onLongPress))
        return
    }
    val alignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart
    val timedMedia = message.type in setOf("image", "video") && message.mediaViewLimit > 0
    val usedViews = message.mediaViewCounts[viewerUid] ?: 0
    val senderLocked = timedMedia && mine && !message.mediaExpired
    val exhausted = timedMedia && (message.mediaExpired || message.mediaUrl.isBlank() || (!mine && usedViews >= message.mediaViewLimit))
    val canOpenTimed = timedMedia && !senderLocked && !exhausted && !opening
    val downloadedSource = if (tiome.denismedia.com.data.nativeCanArchiveMessage(message, viewerUid)) {
        rememberNativeDownloadedUrl(viewerUid, message.mediaUrl,
            message.mediaContentType.ifBlank { when (message.type) { "video" -> "video/mp4"; "voice" -> "audio/mp4"; else -> "image/jpeg" } },
            gallery = tiome.denismedia.com.data.nativeShouldSaveMessageToGallery(message, viewerUid),
            switchWhenReady = message.type != "voice")
    } else message.mediaUrl
    var replyDrag by remember(message.id) { mutableFloatStateOf(0f) }
    val canTranslate = !mine && tiome.denismedia.com.nativeTranslationEligible(message, viewerUid) && translation != null && !translation.sameLanguage
    var showTranslationSecondary by remember(message.id, translation?.targetLanguage, translationSettings.showSecondary) { mutableStateOf(translationSettings.showSecondary) }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = alignment) {
        Box(Modifier.widthIn(max = maxWidth * maxWidthFraction.coerceIn(.75f, .95f)).graphicsLayer { translationX = replyDrag }
            .padding(top = if (mine && message.reactions.isNotEmpty()) 10.dp else 0.dp,
                bottom = if (!mine && message.reactions.isNotEmpty()) 11.dp else 0.dp)) {
        Column(
            modifier = Modifier.testTag("message-bubble-${message.id}")
                .clip(RoundedCornerShape(topStart = if (mine) 16.dp else 2.dp, topEnd = if (mine) 2.dp else 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)).background(if (mine) Color.Black else tiomeGlassColor())
                .then(if (!mine) Modifier.border(1.dp, tiomeGlassLine(), RoundedCornerShape(topStart = 2.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)) else Modifier)
                .combinedClickable(enabled = interactive, onClick = { if (message.sharedContentId.isNotBlank()) onOpenSharedContent() }, onDoubleClick = onDoubleTap)
                .then(if (interactive) Modifier.twoSecondLongPress(onLongPress).pointerInput(message.id) {
                    detectHorizontalDragGestures(onDragStart = { replyDrag = 0f }, onDragCancel = { replyDrag = 0f }, onDragEnd = { if (replyDrag > 56.dp.toPx()) onReply(); replyDrag = 0f }, onHorizontalDrag = { change, amount -> replyDrag = (replyDrag + amount).coerceIn(0f, 96.dp.toPx()); if (replyDrag > 0f) change.consume() })
                } else Modifier)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (message.replyToText.isNotBlank()) {
                Text(message.replyToSender.ifBlank { tr("Mesaja Yanıt Ver") }, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Black), color = Color.White.copy(alpha = .8f))
                Text(localizedStoredMessagePreview(message.replyToText), style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = Color.White.copy(alpha = .72f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(5.dp))
            }
            if (message.sharedContentId.isNotBlank()) Row(Modifier.widthIn(min = 196.dp).testTag("message-shared-${message.id}").padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TiomeLucide(if (message.sharedContentKind != "post") "play" else "newspaper", Modifier.size(27.dp), Color.White)
                Column { Text(tr(if (message.sharedContentKind != "post") "Paylaşılan hikaye" else "Paylaşılan gönderi"), style = MaterialTheme.typography.titleSmall)
                    if (message.sharedAuthorName.isNotBlank()) Text(message.sharedAuthorName, style = MaterialTheme.typography.labelSmall, color = Color(0xFFA3A3A3)) }
            }
            if (timedMedia && (message.mediaUrl.isNotBlank() || message.mediaExpired)) {
                Row(
                    modifier = Modifier
                        .widthIn(min = 210.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, if (mine) Color.White.copy(alpha = 0.24f) else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .background(if (mine) Color.Black.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.56f))
                        .combinedClickable(enabled = interactive, onClick = { if (canOpenTimed) onOpenMedia() }, onDoubleClick = onDoubleTap)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.size(54.dp).border(2.dp, Color.White.copy(alpha = 0.72f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (opening) FlameLoader(21.dp, Color.White)
                        else if (senderLocked || exhausted) Icon(Icons.Outlined.Lock, null, modifier = Modifier.size(20.dp))
                        else Text(message.mediaViewLimit.toString(), fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            when {
                                exhausted -> tr("Görüntüleme hakkı bitti")
                                senderLocked -> tr("Görüntüleme hakkı tamamlandı")
                                message.type == "video" -> tr("Video")
                                else -> tr("Fotoğraf")
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                        )
                        if (!mine && !exhausted) {
                            Text("${(message.mediaViewLimit - usedViews).coerceAtLeast(0)}×", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Icon(Icons.Outlined.Visibility, null, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.height(7.dp))
            }
            if (!timedMedia && message.type == "image" && message.mediaUrl.isNotBlank()) {
                AsyncImage(
                    model = downloadedSource,
                    contentDescription = tr("Fotoğraf gönderdi"),
                    modifier = Modifier.widthIn(max = 240.dp).aspectRatio(3f / 4f).clip(RoundedCornerShape(12.dp)).combinedClickable(enabled = interactive, onClick = onOpenMedia, onDoubleClick = onDoubleTap),
                    contentScale = ContentScale.Crop,
                )
            }
            if (!timedMedia && message.type == "video" && message.mediaUrl.isNotBlank()) {
                Box(Modifier.widthIn(max = 240.dp).aspectRatio(3f / 4f).clip(RoundedCornerShape(12.dp)).combinedClickable(enabled = interactive, onClick = onOpenMedia, onDoubleClick = onDoubleTap), contentAlignment = Alignment.Center) {
                    NativeVideoThumbnail(downloadedSource, Modifier.fillMaxSize())
                    TiomeLucide("play", Modifier.size(40.dp).background(Color.Black.copy(alpha = .45f), CircleShape).padding(8.dp), Color.White)
                }
            }
            if (message.type == "voice" && message.mediaUrl.isNotBlank()) {
                AudioMessagePlayer(downloadedSource, Modifier.width(224.dp), compact = true, mine = mine, playbackAllowed = interactive)
            }
            if (message.text.isNotBlank() || message.recalled || message.deleted || message.type !in setOf("image", "video", "voice", "shared_post", "shared_story")) {
                Text(if (canTranslate && translationSettings.display == tiome.denismedia.com.NativeTranslationDisplay.TranslationFirst) translation!!.translatedText else localizedMessageText(message), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 22.75.sp, fontWeight = FontWeight.Medium), color = Color.White)
                if (canTranslate) {
                    val translationFirst = translationSettings.display == tiome.denismedia.com.NativeTranslationDisplay.TranslationFirst
                    Text(tr(if (showTranslationSecondary) "İkincil metni gizle" else if (translationFirst) "Orijinali Gör" else "Çeviriyi Gör"),
                        Modifier.padding(top = 6.dp).testTag("translation-toggle-${message.id}").clickable { showTranslationSecondary = !showTranslationSecondary },
                        style = MaterialTheme.typography.bodySmall, color = Color(0xFFA1A1AA))
                    if (showTranslationSecondary) Text(if (translationFirst) message.text else translation!!.translatedText,
                        Modifier.padding(top = 5.dp).testTag("translation-secondary-${message.id}"), style = MaterialTheme.typography.bodySmall, color = Color(0xFFB0B0B0))
                }
            }
            Row(modifier = Modifier.align(Alignment.End).padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (message.edited) Text(tr("Düzeltildi"), Modifier.padding(end = 4.dp), fontSize = 9.sp, fontStyle = FontStyle.Italic, color = Color(0xFFA1A1AA))
                Text(formatChatRowTime(message.timestamp), style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp, lineHeight = 13.5.sp), color = if (mine) Color(0xFFFFE4E6) else Color(0xFFA1A1AA))
                if (mine) {
                    Spacer(Modifier.width(4.dp))
                    if (message.read && isLastOwnRead) Text(tr("Görüldü"), Modifier.padding(end = 4.dp), fontSize = 9.sp, fontWeight = FontWeight.Black, color = Color(0xFFDBEAFE))
                    TiomeLucide(if (message.read || message.delivered) "check-check" else "check", Modifier.size(14.dp), if (message.read) Color(0xFFBFDBFE) else Color.White.copy(alpha = .8f))
                }
            }
        }
        if (message.reactions.isNotEmpty()) {
            Surface(
                modifier = Modifier.align(if (mine) Alignment.TopEnd else androidx.compose.ui.AbsoluteAlignment.BottomLeft)
                    .then(if (mine) Modifier.offset(x = (-6).dp, y = (-10).dp) else Modifier.absoluteOffset(x = 6.dp, y = 11.dp))
                    .testTag("message-reactions-${message.id}"),
                shape = CircleShape,
                color = Color(0xFF242424),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF454545)),
            ) {
                Text(message.reactions.toSortedMap().values.joinToString(" "),
                    Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp))
            }
        }
        }
    }
}

@Composable
private fun Modifier.twoSecondLongPress(onLongPress: () -> Unit): Modifier {
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    return pointerInput(Unit) { awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val start = down.position
        val cancelled = withTimeoutOrNull(2_000L) {
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    ?: return@withTimeoutOrNull true
                if (!change.pressed || (change.position - start).getDistance() > viewConfiguration.touchSlop) {
                    return@withTimeoutOrNull true
                }
            }
        }
        if (cancelled == null) {
            currentEvent.changes.forEach { it.consume() }
            currentOnLongPress()
            // Consume the release before the nested image/video/play tap handler.
            // Otherwise a successful hold opens BOTH the menu and the media viewer.
            do {
                val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    } }
    }

@Composable
internal fun MessageMediaOverlay(
    message: NativeChatMessage,
    playbackUrl: String,
    viewerUid: String,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        Box(Modifier.fillMaxSize()) {
            if (message.type == "video") {
                NativeVideoPlayer(playbackUrl, Modifier.fillMaxSize(), autoPlay = true, showControls = false)
            } else {
                AsyncImage(
                    model = playbackUrl,
                    contentDescription = tr("Fotoğraf gönderdi"),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
            Row(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose, modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.42f))) {
                    Icon(Icons.Outlined.Close, tr("Kapat"), tint = Color.White)
                }
                Spacer(Modifier.weight(1f))
                Surface(color = Color.Black.copy(alpha = 0.42f), shape = CircleShape) {
                    Text(
                        if (message.mediaViewLimit > 0) "${message.mediaViewCounts[viewerUid] ?: 0}/${message.mediaViewLimit}" else tr("Sınırsız görüntüleme"),
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

// A test-only clock override lets fixture interactions finish without changing shipped timing.
internal val LocalNativeStoryImageDurationMs = staticCompositionLocalOf { 5_000L }

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun StoryViewerOverlay(
    state: NativeAppState,
    story: NativeStory,
    isOwner: Boolean,
    onOpenStory: (NativeStory) -> Unit,
    onViewers: (NativeStory) -> Unit,
    onReply: (NativeStory, String) -> Unit,
    onClose: () -> Unit,
    onSaveStory: (NativeStory, (Boolean) -> Unit) -> Unit = { _, done -> done(false) },
    onDeleteStory: (NativeStory, (Boolean) -> Unit) -> Unit = { _, done -> done(false) },
    onReportStory: (NativeStory, String, String, (Boolean, String) -> Unit) -> Unit = { _, _, _, done -> done(false, "") },
    onShareStory: (NativeStory) -> Unit = {},
    onLikeStory: (NativeStory) -> Unit = {},
    onHighlightStory: (NativeStory, String, (Boolean) -> Unit) -> Unit = { _, _, done -> done(false) },
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val ownerUid = state.profile?.id.orEmpty()
    val storySource = rememberNativeDownloadedUrl(if (ownerUid.isBlank()) "" else "$ownerUid|story", story.mediaUrl,
        story.mediaContentType.ifBlank { if (story.isVideo) "video/mp4" else "image/jpeg" }, gallery = !isOwner,
        enabled = story.isActive, expiresAt = story.expiresAt, switchWhenReady = !story.isVideo)
    val groups = remember(state.stories, state.highlightStories, story.isHighlight, story.id) {
        (if (story.isHighlight) state.highlightStories.ifEmpty { listOf(story) } else state.stories).filter { it.isActive }
            .groupBy { it.userId }
            .values
            .sortedByDescending { group -> group.maxOfOrNull { it.createdAt } ?: 0L }
            .map { group -> group.sortedBy { it.createdAt } }
    }
    val orderedStories = remember(groups) { groups.flatten() }
    val absoluteIndex = orderedStories.indexOfFirst { it.id == story.id }
    val currentGroup = groups.firstOrNull { group -> group.any { it.id == story.id } }.orEmpty()
    val currentGroupIndex = currentGroup.indexOfFirst { it.id == story.id }.coerceAtLeast(0)
    val nextStory = orderedStories.getOrNull(absoluteIndex + 1)
    var progress by remember(story.id) { mutableStateOf(0f) }
    var advanced by remember(story.id) { mutableStateOf(false) }
    var replyText by remember(story.id) { mutableStateOf("") }
    var replyFocused by remember(story.id) { mutableStateOf(false) }
    var holdPaused by remember(story.id) { mutableStateOf(false) }
    var storyMenuOpen by remember(story.id) { mutableStateOf(false) }
    var confirmDelete by remember(story.id) { mutableStateOf(false) }
    var reportOpen by remember(story.id) { mutableStateOf(false) }
    var reportReason by remember(story.id) { mutableStateOf("Müstehcen veya cinsel içerik") }
    var reportDetails by remember(story.id) { mutableStateOf("") }
    var reportResult by remember(story.id) { mutableStateOf("") }
    var menuBusy by remember(story.id) { mutableStateOf(false) }
    var highlightOpen by remember(story.id) { mutableStateOf(false) }
    var highlightTitle by remember(story.id) { mutableStateOf("") }
    val imageDuration = LocalNativeStoryImageDurationMs.current.coerceAtLeast(1L)
    val savedMessage = tr("Hikaye kaydedildi.")
    val storyPaused = replyFocused || holdPaused || storyMenuOpen || confirmDelete || reportOpen || menuBusy || highlightOpen || state.storyGateLoading || state.storySocialLoading || state.storyHighlightBusy || state.overlay == NativeOverlay.StoryViewers || state.contentShareRef != null
    val currentStoryPaused by rememberUpdatedState(storyPaused)
    BackHandler(enabled = state.overlay != NativeOverlay.StoryViewers, onBack = onClose)

    LaunchedEffect(nextStory?.id, nextStory?.mediaUrl) {
        nextStory?.takeIf { it.isActive && it.mediaUrl.isNotBlank() && ownerUid.isNotBlank() }?.let { preload ->
            runCatching { tiome.denismedia.com.data.NativeDownloadedMedia.get(context).ensureFile("$ownerUid|story", preload.mediaUrl,
                preload.mediaContentType.ifBlank { if (preload.isVideo) "video/mp4" else "image/jpeg" }, gallery = false, expiresAt = preload.expiresAt) }
        }
    }

    fun moveBy(offset: Int) {
        if (advanced && offset > 0) return
        val target = orderedStories.getOrNull(absoluteIndex + offset)
        if (target == null) onClose() else {
            advanced = true
            onOpenStory(target)
        }
    }

    LaunchedEffect(story.id, story.isVideo) {
        if (story.isVideo) return@LaunchedEffect
        var elapsed = 0L
        var sampledAt = System.currentTimeMillis()
        while (isActive && !advanced) {
            val now = System.currentTimeMillis()
            if (!currentStoryPaused) elapsed += (now - sampledAt).coerceAtLeast(0L)
            sampledAt = now
            progress = (elapsed.toFloat() / imageDuration.toFloat()).coerceIn(0f, 1f)
            if (elapsed >= imageDuration) {
                moveBy(1)
                break
            }
            delay(40L)
        }
    }
    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (story.isVideo && story.mediaUrl.isNotBlank()) NativeVideoPlayer(
                url = storySource,
                modifier = Modifier.fillMaxSize(),
                autoPlay = true,
                showControls = false,
                paused = storyPaused,
                onProgress = { position, duration ->
                    val boundedDuration = duration.takeIf { it > 0L }?.coerceAtMost(15_000L) ?: 15_000L
                    progress = (position.toFloat() / boundedDuration.toFloat()).coerceIn(0f, 1f)
                    if (position >= boundedDuration && !advanced && !currentStoryPaused) moveBy(1)
                },
                onEnded = { if (!advanced && !currentStoryPaused) moveBy(1) },
            )
            else AsyncImage(model = storySource, contentDescription = story.userName, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Row(
                modifier = Modifier.fillMaxSize().padding(top = 84.dp, bottom = 84.dp),
            ) {
                Box(Modifier.weight(1f).fillMaxHeight().pointerInput(story.id) {
                    detectTapGestures(
                        onPress = {
                            holdPaused = true
                            tryAwaitRelease()
                            holdPaused = false
                        },
                        onTap = { moveBy(-1) },
                    )
                })
                Box(Modifier.weight(1f).fillMaxHeight().pointerInput(story.id) {
                    detectTapGestures(
                        onPress = {
                            holdPaused = true
                            tryAwaitRelease()
                            holdPaused = false
                        },
                        onTap = { moveBy(1) },
                    )
                })
            }
            Column(modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    currentGroup.forEachIndexed { index, _ ->
                        LinearProgressIndicator(
                            progress = {
                                when {
                                    index < currentGroupIndex -> 1f
                                    index > currentGroupIndex -> 0f
                                    else -> progress
                                }
                            },
                            modifier = Modifier.weight(1f).height(3.dp).clip(CircleShape),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = .28f),
                        )
                    }
                }
                Spacer(Modifier.height(9.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ProfileImage(story.userPhoto, story.userName, Modifier.size(36.dp).clip(CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(story.userName.ifBlank { "Tiome" }, style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
                Box {
                    IconButton(onClick = { storyMenuOpen = true }, enabled = !menuBusy, modifier = Modifier.testTag("story-overflow")) {
                        Icon(Icons.Rounded.MoreHoriz, tr("Hikaye seçenekleri"), tint = Color.White)
                    }
                    DropdownMenu(expanded = storyMenuOpen, onDismissRequest = { storyMenuOpen = false }) {
                        if (isOwner) DropdownMenuItem(
                            text = { Text(tr(if (story.isHighlight) "Öne çıkarmayı kaldır" else "Hikayeyi Sil")) },
                            onClick = { storyMenuOpen = false; confirmDelete = true },
                            modifier = Modifier.testTag("story-menu-delete"),
                        ) else DropdownMenuItem(
                            text = { Text(tr("Şikayet Et")) },
                            onClick = { storyMenuOpen = false; reportResult = ""; reportOpen = true },
                            modifier = Modifier.testTag("story-menu-report"),
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Hikayeyi Kaydet")) },
                            onClick = {
                                storyMenuOpen = false
                                menuBusy = true
                                onSaveStory(story) { saved ->
                                    menuBusy = false
                                    if (saved) android.widget.Toast.makeText(context, savedMessage, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.testTag("story-menu-save"),
                        )
                    }
                }
                IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, tr("Kapat"), tint = Color.White) }
                }
            }
            if (story.text.isNotBlank()) {
                Text(
                    story.text,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 28.dp, vertical = if (isOwner) 94.dp else 170.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
            if (!isOwner) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().navigationBarsPadding().padding(14.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Black.copy(alpha = .56f),
                ) {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { replyText = it.take(500) },
                            modifier = Modifier.weight(1f).onFocusChanged { replyFocused = it.isFocused },
                            placeholder = { Text(tr("Mesaj yaz...")) },
                            singleLine = true,
                            shape = RoundedCornerShape(20.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.White.copy(alpha = .94f),
                                unfocusedContainerColor = Color.White.copy(alpha = .9f),
                                focusedTextColor = Color.Black,
                                unfocusedTextColor = Color.Black,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                        )
                        Spacer(Modifier.width(6.dp))
                        IconButton(
                            onClick = {
                                if (replyText.isNotBlank()) {
                                    val canSend = state.dailyUsage?.exhausted(tiome.denismedia.com.data.NativeDailyFeature.Messages) != true
                                    onReply(story, replyText)
                                    if (canSend) replyText = ""
                                }
                            },
                            enabled = replyText.isNotBlank() && !state.isSending,
                            modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.White),
                        ) {
                            if (state.isSending) FlameLoader(20.dp, Color.Black)
                            else Icon(Icons.Outlined.Send, tr("Mesaj Gönder"), tint = Color.Black)
                        }
                    }
                }
            }
            Surface(modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().imePadding().padding(end = 14.dp, bottom = if (isOwner) 20.dp else 100.dp),
                shape = RoundedCornerShape(26.dp), color = Color.Black.copy(alpha = .52f)) {
                Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isOwner && !story.isHighlight) TextButton(onClick = { onViewers(story) }, modifier = Modifier.testTag("story-viewers")) {
                        TiomeLucide("eye", Modifier.size(22.dp), Color.White, description = tr("Görüntüleyenler"))
                        Spacer(Modifier.width(5.dp)); Text(story.viewCount.toString(), color = Color.White)
                    }
                    IconButton(onClick = { onLikeStory(story) }, enabled = !state.storyLikeBusy && !state.storySocialLoading, modifier = Modifier.testTag("story-like")) {
                        if (story.liked) Icon(Icons.Rounded.Favorite, tr("Beğenmekten vazgeç"), tint = Color.White)
                        else TiomeLucide("heart", Modifier.size(24.dp), Color.White, description = tr("Beğen"))
                    }
                    if (story.likeCount > 0) Text(story.likeCount.toString(), Modifier.testTag("story-like-count"), color = Color.White, style = MaterialTheme.typography.labelMedium)
                    IconButton(onClick = { onShareStory(story) }, modifier = Modifier.testTag("story-share")) { TiomeLucide("send", Modifier.size(22.dp), Color.White, description = tr("Paylaş")) }
                    if (isOwner) IconButton(onClick = { if (story.isHighlight) confirmDelete = true else highlightOpen = true },
                        enabled = !state.storyHighlightBusy && !state.storySocialLoading && (!story.highlighted || story.isHighlight), modifier = Modifier.testTag("story-highlight")) {
                        TiomeLucide("bookmark", Modifier.size(22.dp), Color.White, description = tr(if (story.isHighlight) "Öne çıkarmayı kaldır" else "Hikayeyi Öne Çıkar"))
                    }
                }
            }
            if (highlightOpen) ModalBottomSheet(onDismissRequest = { if (!state.storyHighlightBusy) highlightOpen = false }, shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)) {
                Column(Modifier.fillMaxWidth().semantics { testTagsAsResourceId = true }.padding(horizontal = 24.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text(tr("Öne çıkanlar"), style = MaterialTheme.typography.headlineSmall)
                    OutlinedTextField(highlightTitle, { highlightTitle = it.take(40) }, modifier = Modifier.fillMaxWidth().testTag("highlight-title"),
                        label = { Text(tr("Başlık")) }, singleLine = true, shape = RoundedCornerShape(18.dp))
                    Button(onClick = { onHighlightStory(story, highlightTitle) { if (it) highlightOpen = false } }, enabled = !state.storyHighlightBusy,
                        modifier = Modifier.fillMaxWidth().testTag("highlight-confirm"), shape = RoundedCornerShape(20.dp)) {
                        if (state.storyHighlightBusy) FlameLoader(20.dp) else Text(tr("Hikayeyi Öne Çıkar"))
                    }
                }
            }
            if (menuBusy) Box(Modifier.align(Alignment.Center), contentAlignment = Alignment.Center) { FlameLoader(34.dp, Color.White) }
            if (confirmDelete) AlertDialog(
                modifier = Modifier.semantics { testTagsAsResourceId = true },
                onDismissRequest = { if (!menuBusy) confirmDelete = false },
                title = { Text(tr(if (story.isHighlight) "Öne çıkarmayı kaldır" else "Hikayeyi Sil?")) },
                text = { Text(tr("Bu hikayeyi kalıcı olarak silmek istediğinizden emin misiniz?")) },
                confirmButton = {
                    TextButton(enabled = !menuBusy, modifier = Modifier.testTag("story-confirm-delete"), onClick = {
                        menuBusy = true
                        val done: (Boolean) -> Unit = { deleted ->
                            menuBusy = false
                            if (deleted) confirmDelete = false
                        }
                        if (story.isHighlight) onHighlightStory(story, "", done) else onDeleteStory(story, done)
                    }) { Text(tr(if (story.isHighlight) "Öne çıkarmayı kaldır" else "Hikayeyi Sil"), color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(enabled = !menuBusy, onClick = { confirmDelete = false }) { Text(tr("Vazgeç")) } },
            )
            if (reportOpen) AlertDialog(
                onDismissRequest = { if (!menuBusy) reportOpen = false },
                title = { Text(tr("Tiome Moderatör")) },
                text = {
                    if (reportResult.isNotBlank()) Text(tiome.denismedia.com.NativeModerationCopy.forDisplay(tr(reportResult), tr("Tiome Moderatör")))
                    else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(tr("Şikayet Nedeni Seçin"), style = MaterialTheme.typography.labelMedium)
                        var reasonsOpen by remember(story.id) { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { reasonsOpen = true }) { Text(tr(reportReason)) }
                            DropdownMenu(expanded = reasonsOpen, onDismissRequest = { reasonsOpen = false }) {
                                listOf("Müstehcen veya cinsel içerik", "Şiddet, tehdit veya terör", "Nefret söylemi veya taciz",
                                    "Sahtecilik veya dolandırıcılık", "Spam veya reklam").forEach { reason ->
                                    DropdownMenuItem(text = { Text(tr(reason)) }, onClick = { reportReason = reason; reasonsOpen = false })
                                }
                            }
                        }
                        OutlinedTextField(value = reportDetails, onValueChange = { reportDetails = it.take(500) },
                            modifier = Modifier.fillMaxWidth(), minLines = 3,
                            label = { Text(tr("Açıklama")) })
                    }
                },
                confirmButton = {
                    TextButton(enabled = !menuBusy && (reportResult.isNotBlank() || reportDetails.isNotBlank()), onClick = {
                        if (reportResult.isNotBlank()) reportOpen = false
                        else {
                            menuBusy = true
                            onReportStory(story, reportReason, reportDetails) { success, message ->
                                menuBusy = false
                                if (success) reportResult = message.ifBlank { "Şikayet kaydedildi." }
                            }
                        }
                    }) { if (menuBusy) FlameLoader(18.dp) else Text(tr(if (reportResult.isNotBlank()) "Tamam" else "Şikayeti Gönder")) }
                },
                dismissButton = { TextButton(enabled = !menuBusy, onClick = { reportOpen = false }) { Text(tr("Vazgeç")) } },
            )
        }
    }
}

@Composable
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
internal fun NativeVideoPlayer(
    url: String,
    modifier: Modifier = Modifier,
    autoPlay: Boolean = false,
    showControls: Boolean = true,
    paused: Boolean = false,
    muted: Boolean = false,
    loop: Boolean = false,
    onProgress: (Long, Long) -> Unit = { _, _ -> },
    onEnded: () -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentPaused by rememberUpdatedState(paused)
    val currentProgress by rememberUpdatedState(onProgress)
    val currentEnded by rememberUpdatedState(onEnded)
    val player = remember(url) {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(NativePlaybackCache.mediaSourceFactory(context))
            .build().apply {
            setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
            setMediaItem(MediaItem.fromUri(Uri.parse(url)))
            prepare()
            playWhenReady = autoPlay
            volume = if (muted) 0f else 1f
            repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        }
    }
    DisposableEffect(player, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) currentEnded()
            }
        }
        player.addListener(listener)
        val observer = object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                if (autoPlay && !currentPaused) player.play()
            }

            override fun onStop(owner: LifecycleOwner) {
                player.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            player.removeListener(listener)
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.release()
        }
    }
    LaunchedEffect(player, autoPlay, paused, muted, loop) {
        player.volume = if (muted) 0f else 1f
        player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        if (paused) player.pause()
        else if (autoPlay && lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) player.play()
    }
    LaunchedEffect(player, url) {
        while (isActive) {
            currentProgress(player.currentPosition.coerceAtLeast(0L), player.duration.coerceAtLeast(0L))
            delay(if (player.isPlaying) 100L else 500L)
        }
    }
    AndroidView(
        factory = {
            PlayerView(it).apply {
                this.player = player
                useController = showControls
                setControllerAutoShow(showControls)
                if (!showControls) hideController()
                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                setKeepContentOnPlayerReset(true)
            }
        },
        update = { view ->
            view.player = player
            view.useController = showControls
            view.setControllerAutoShow(showControls)
            if (!showControls) view.hideController()
        },
        modifier = modifier,
    )
}

@Composable
private fun AudioMessagePlayer(url: String, modifier: Modifier = Modifier, compact: Boolean, mine: Boolean = false, playbackAllowed: Boolean = true) {
    NativeAudioMessagePlayer(url, modifier, compact, mine, playbackAllowed)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoryViewersOverlay(state: NativeAppState, onClose: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp, max = 690.dp).padding(bottom = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Hikayeni görüntüleyenler"), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, tr("Kapat")) }
            }
            val viewers = state.selectedStoryViewers
            if (state.isLoading) Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { FlameLoader(size = 46.dp) }
            else if (state.error?.contains("Görüntüleyenler", ignoreCase = true) == true) {
                Column(Modifier.fillMaxWidth().weight(1f).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(34.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(10.dp))
                    Text(tr("Görüntüleyenler yüklenemedi."), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(tr("Bağlantını kontrol edip tekrar dene."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            } else if (viewers == null || viewers.viewers.isEmpty()) Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { Text(tr("Henüz görüntüleyen yok."), style = MaterialTheme.typography.titleMedium) }
            else LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text("${viewers.viewCount} ${tr("Görüntüleyenler")}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp)) }
                items(viewers.viewers, key = { it.id }) { viewer ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        ProfileImage(viewer.photo, viewer.name, Modifier.size(48.dp).clip(CircleShape))
                        Spacer(Modifier.width(12.dp))
                        Text(viewer.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(formatShortTime(viewer.viewedAt), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}




@Composable
private fun FaceVerificationOverlay(onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var cameraGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var step by remember { mutableStateOf(0) }
    var holdStartedAt by remember { mutableStateOf(0L) }
    var faceVisible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf("") }
    var complete by remember { mutableStateOf(false) }
    val requestCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> cameraGranted = granted }
    val labels = listOf(tr("Düz bak"), tr("Sağa bak"), tr("Sola bak"))
    val detail = listOf(
        tr("Yüzünü çerçevenin içinde tut."),
        tr("Başını hafifçe sağa çevir, yüzün kadrajda kalsın."),
        tr("Başını hafifçe sola çevir, yüzün kadrajda kalsın."),
    )
    val onYawChanged: (Float?) -> Unit = { yaw ->
        faceVisible = yaw != null
        if (complete || yaw == null) {
            holdStartedAt = 0L
        } else {
            val matches = when (step) {
                0 -> kotlin.math.abs(yaw) <= 8f
                1 -> yaw >= 14f
                else -> yaw <= -14f
            }
            if (!matches) holdStartedAt = 0L
            else {
                val now = System.currentTimeMillis()
                if (holdStartedAt == 0L) holdStartedAt = now
                else if (now - holdStartedAt >= 700L) {
                    if (step >= 2) complete = true else step += 1
                    holdStartedAt = 0L
                }
            }
        }
    }
    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (cameraGranted) {
                NativeFaceCamera(
                    modifier = Modifier.fillMaxSize(),
                    onYawChanged = { yaw -> onYawChanged(yaw); null },
                    onSampleCaptured = { _, bytes -> bytes.fill(0) },
                    onError = { localError = it },
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Outlined.PersonOutline, null, tint = Color.White, modifier = Modifier.size(96.dp))
                    Spacer(Modifier.height(18.dp))
                    Text(tr("Kamera izni gerekli"), color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { requestCamera.launch(Manifest.permission.CAMERA) }) { Text(tr("Kameraya izin verin")) }
                }
            }
            Row(modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("tiome", color = Color.White, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                Text("${(step + 1).coerceAtMost(3)} / 3", color = Color.Black, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.92f)).padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onClose) { Text(tr("İptal"), color = Color.White) }
            }
            Box(
                modifier = Modifier.align(Alignment.Center).size(width = 262.dp, height = 348.dp)
                    .border(2.dp, if (faceVisible) Color.White else Color.White.copy(alpha = 0.62f), RoundedCornerShape(50)),
            )
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
            ) {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(tr("YÜZ DOĞRULAMA"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(if (complete) tr("Canlılık Kontrolü") else labels[step], style = MaterialTheme.typography.displayMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(if (complete) tr("Yüz eşleşmesi, sağ-sol canlılık kontrolü tamamlandı. Ana profil fotoğrafın sabitlendi.") else detail[step], style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(18.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(3) { index ->
                            Box(modifier = Modifier.weight(1f).height(5.dp).clip(CircleShape).background(if (complete || index <= step) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surfaceVariant))
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        when {
                            localError.isNotBlank() -> tr(localError)
                            !cameraGranted -> tr("Kamera izni gerekli")
                            complete -> tr("Doğrulama tamamlandı")
                            faceVisible -> tr("Düz bakış algılandı, sabit kal.")
                            else -> tr("Yüzünü kameraya göster.")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (localError.isNotBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun localizedMessageText(message: NativeChatMessage): String {
    nativeMessageNotice(message)?.let { notice ->
        return notice.format(tr(notice.textKey), if (notice.callTypeKey.isBlank()) "" else tr(notice.callTypeKey))
    }
    return when {
        message.text.isNotBlank() -> message.text
        message.type == "image" -> tr("Fotoğraf")
        message.type == "video" -> tr("Video")
        message.type == "voice" -> tr("Ses Kaydı")
        message.type == "shared_story" -> tr("Paylaşılan hikaye")
        message.type == "shared_post" -> tr("Paylaşılan gönderi")
        else -> tr("Mesaj")
    }
}

@Composable
private fun localizedStoredMessagePreview(value: String): String = when (value) {
    "Message recalled", "Message deleted", "İçerik silindi" -> tr("İçerik silindi")
    "Photo", "Fotoğraf" -> tr("Fotoğraf")
    "Video" -> tr("Video")
    "Voice message", "Ses Kaydı", "Ses kaydı" -> tr("Ses Kaydı")
    "Paylaşılan hikaye" -> tr("Paylaşılan hikaye")
    "Paylaşılan gönderi" -> tr("Paylaşılan gönderi")
    else -> value
}

@Composable
internal fun ProfileImage(url: String, contentDescription: String, modifier: Modifier = Modifier, monochrome: Boolean = false) {
    val colors = if (monochrome) ColorMatrix().apply { setToSaturation(0f) } else null
    if (url.isBlank()) {
        Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceVariant) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.PersonOutline, contentDescription = contentDescription, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    } else {
        AsyncImage(
            model = url,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Crop,
            colorFilter = colors?.let { ColorFilter.colorMatrix(it) },
        )
    }
}

@Composable
private fun ErrorPill(message: String, onRetry: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shadowElevation = 4.dp,
    ) {
        Row(modifier = Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr(message), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            TextButton(onClick = onRetry) { Text(tr("Tekrar Dene")) }
        }
    }
}

private fun Double.rounded(): String = String.format(Locale.US, "%.1f", this)

private fun calculateAgeFromBirthDate(value: String): Int {
    if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value)) return 0
    val parsed = runCatching {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(value)
    }.getOrNull() ?: return 0
    val birth = java.util.Calendar.getInstance().apply { time = parsed }
    val today = java.util.Calendar.getInstance()
    var age = today.get(java.util.Calendar.YEAR) - birth.get(java.util.Calendar.YEAR)
    val birthdayPassed = today.get(java.util.Calendar.MONTH) > birth.get(java.util.Calendar.MONTH) ||
        (today.get(java.util.Calendar.MONTH) == birth.get(java.util.Calendar.MONTH) &&
            today.get(java.util.Calendar.DAY_OF_MONTH) >= birth.get(java.util.Calendar.DAY_OF_MONTH))
    if (!birthdayPassed) age -= 1
    return age.coerceAtLeast(0)
}

private fun normalizeUsernameQuery(value: String): String = value
    .trimStart('@')
    .lowercase(Locale.ROOT)
    .filter { it in 'a'..'z' || it.isDigit() || it == '.' || it == '_' }
    .take(10)

@Composable
private fun formatShortTime(value: Long): String {
    if (value <= 0L) return ""
    val elapsed = (System.currentTimeMillis() - value).coerceAtLeast(0L)
    return when {
        elapsed < 60_000L -> tr("Şimdi")
        elapsed < 3_600_000L -> tr("{{count}} dakika önce", "count" to elapsed / 60_000L)
        elapsed < 86_400_000L -> tr("{{count}} saat önce", "count" to elapsed / 3_600_000L)
        else -> {
            val locale = Locale.forLanguageTag(tiome.denismedia.com.NativeI18n.resolvedTag(LocalTiomeLanguage.current))
            SimpleDateFormat("d MMM", locale).format(Date(value))
        }
    }
}

@Composable
private fun rememberNativeOnline(uid: String): Boolean {
    var online by remember(uid) { mutableStateOf(false) }
    val observer = LocalNativePresenceObserver.current
    DisposableEffect(uid, observer) {
        val stop = observer.subscribe(uid) { online = it }
        onDispose { stop() }
    }
    return online
}

internal val LocalNativePresenceObserver = staticCompositionLocalOf { tiome.denismedia.com.NativePresenceObserver() }

@Composable
private fun OnlineDot(modifier: Modifier = Modifier) {
    val description = tr("Çevrim içi")
    Box(
        modifier = modifier
            .semantics { contentDescription = description }
            .size(14.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.background)
            .padding(2.dp)
            .clip(CircleShape)
            .background(Color(0xFF22C55E)),
    )
}

private fun nativeRealtimeKey(value: String): String = value
    .trim()
    .replace(Regex("[.#$\\[\\]/]"), "_")
    .replace(Regex("\\s+"), "_")
    .take(180)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
