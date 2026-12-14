package tiome.denismedia.com.ui

import androidx.activity.compose.BackHandler

import android.Manifest
import android.app.DatePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Message
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Constraints
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import java.io.File
import java.text.DateFormatSymbols
import java.time.LocalDate
import java.time.Period
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tiome.denismedia.com.NativeAppState
import tiome.denismedia.com.NativeAppViewModel
import tiome.denismedia.com.NativeForegroundLocation
import tiome.denismedia.com.NativeUsernameAvailability
import tiome.denismedia.com.R
import tiome.denismedia.com.data.NativeLocation
import tiome.denismedia.com.data.NativeFaceVerification
import tiome.denismedia.com.data.NativeFaceReceipt
import tiome.denismedia.com.data.NativeFaceChallenge
import tiome.denismedia.com.data.NativeFacePoseSequence

private const val ONBOARDING_STEPS = 11
private const val MAX_INTERESTS = 5

internal data class InterestGroup(val id: String, val label: String, val options: List<String>)

internal val interestGroups = listOf(
    InterestGroup("sports", "Spor", listOf("Fitness", "Futbol", "Basketbol", "Koşu", "Yoga", "Yüzme")),
    InterestGroup("culture", "Kültür", listOf("Sinema", "Tiyatro", "Müze", "Kitap", "Sanat", "Tarih")),
    InterestGroup("music", "Muzik", listOf("Konser", "Gitar", "DJ", "Karaoke", "Dans", "Playlist")),
    InterestGroup("travel", "Seyahat", listOf("Kamp", "Road Trip", "Deniz", "Dağ", "Yeni Şehirler", "Fotoğraf")),
    InterestGroup("food", "Yemek", listOf("Kahve", "Gastronomi", "Sokak Lezzetleri", "Tatli", "Yemek Yapmak", "Brunch")),
    InterestGroup("lifestyle", "Yaşam", listOf("Teknoloji", "Oyun", "Meditasyon", "Gönüllülük", "Girişimcilik", "Evcil Dostlar")),
)

private data class RelationshipGoal(
    val label: String,
    val description: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

private val relationshipGoals = listOf(
    RelationshipGoal("Ciddi ilişki", "Uzun vadeli bir bağ kurmak istiyorum.", tiomeLucideVector("heart-handshake")),
    RelationshipGoal("Yeni arkadaşlık", "Yeni insanlarla tanışmak istiyorum.", tiomeLucideVector("users")),
    RelationshipGoal("Sohbet ve tanışma", "Önce sohbet edip birbirimizi tanıyalım.", tiomeLucideVector("message-circle")),
    RelationshipGoal("Akışına bırak", "Doğal gelişen bir tanışmaya açığım.", tiomeLucideVector("sparkles")),
)

private val communityRules = listOf(
    "Terbiyeli, saygılı ve dürüst iletişim kuracağım.",
    "Tehdit, şantaj, taciz, zorlayıcı cinsel talep veya uygunsuz fotoğraf göndermeyeceğim.",
    "İhlal bildirirken kanıt sunacağım; kanıtsız ağır suçlamaların kısa güvenlik molasına neden olabileceğini biliyorum.",
    "Burasının gerçek kişilerle tanışma uygulaması olduğunu kabul ediyorum.",
)

private val PHOTO_SECURITY_MESSAGES = listOf(
    "Güvenli bir topluluk için ana profil fotoğrafın doğrulanır.",
    "Canlı kamera kontrolü, seçilen fotoğrafın sana ait olduğunu anlamamıza yardım eder.",
    "AI yüz doğrulaması sahte hesapları azaltır ve gerçek tanışmaları korur.",
)

@Composable
internal fun NativeOnboardingScreen(state: NativeAppState, viewModel: NativeAppViewModel, initialStep: Int = 1) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by rememberSaveable(state.session?.uid) { mutableStateOf(initialStep.coerceIn(1, ONBOARDING_STEPS)) }
    var username by rememberSaveable(state.session?.uid) {
        mutableStateOf(normalizeOnboardingUsername(state.session?.email?.substringBefore('@').orEmpty().ifBlank { state.session?.displayName.orEmpty() }))
    }
    var displayName by rememberSaveable(state.session?.uid) { mutableStateOf(normalizeOnboardingDisplayName(state.session?.displayName.orEmpty())) }
    var birthDate by rememberSaveable(state.session?.uid) { mutableStateOf("") }
    var gender by rememberSaveable(state.session?.uid) { mutableStateOf("") }
    var interestedIn by rememberSaveable(state.session?.uid) { mutableStateOf("") }
    var location by remember(state.session?.uid) { mutableStateOf<NativeLocation?>(null) }
    var locationBusy by rememberSaveable { mutableStateOf(false) }
    var locationError by rememberSaveable { mutableStateOf("") }
    var maxDistance by rememberSaveable { mutableStateOf(50f) }
    var bio by rememberSaveable { mutableStateOf("") }
    var relationshipGoal by rememberSaveable { mutableStateOf("") }
    var occupation by rememberSaveable { mutableStateOf("") }
    var education by rememberSaveable { mutableStateOf("") }
    var selectedGroup by rememberSaveable { mutableStateOf(interestGroups.first().id) }
    var interests by rememberSaveable { mutableStateOf(listOf<String>()) }
    var pendingPhoto by remember(state.session?.uid) { mutableStateOf<Uri?>(null) }
    var photoBusy by rememberSaveable { mutableStateOf(false) }
    var photoError by rememberSaveable { mutableStateOf("") }
    var faceReceipt by remember(state.session?.uid) { mutableStateOf<NativeFaceReceipt?>(null) }
    val faceVerified = faceReceipt?.isCurrent(state.session?.uid.orEmpty()) == true
    var showLiveness by rememberSaveable { mutableStateOf(false) }
    var showPhotoIntro by rememberSaveable { mutableStateOf(true) }
    var photoIntroIndex by rememberSaveable { mutableStateOf(0) }
    var communityAccepted by rememberSaveable { mutableStateOf(false) }
    var advanceAfterUsernameCheck by rememberSaveable { mutableStateOf(false) }
    var focusedInput by remember { mutableStateOf("") }
    var requestedInputFocus by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = step > 1 || state.isSending || photoBusy || locationBusy) {
        if (!state.isSending && !photoBusy && !locationBusy) {
            advanceAfterUsernameCheck = false
            step = (step - 1).coerceAtLeast(1)
        }
    }

    val normalizedUsername = username.trim().removePrefix("@").lowercase(Locale.ROOT)
    val usernameValid = Regex("^[a-z][a-z0-9._]{1,9}$").matches(normalizedUsername)
    val age = calculateAge(birthDate)

    LaunchedEffect(normalizedUsername, step) {
        if (step != 1) return@LaunchedEffect
        advanceAfterUsernameCheck = false
        delay(350)
        viewModel.checkUsernameAvailability(normalizedUsername)
    }

    LaunchedEffect(state.usernameAvailability, state.usernameAvailabilityFor, advanceAfterUsernameCheck) {
        if (
            advanceAfterUsernameCheck &&
            state.usernameAvailabilityFor == normalizedUsername &&
            state.usernameAvailability == NativeUsernameAvailability.Available
        ) {
            advanceAfterUsernameCheck = false
            step = 2
        }
    }

    LaunchedEffect(step, showPhotoIntro) {
        if (step != 10) {
            showPhotoIntro = true
            photoIntroIndex = 0
            return@LaunchedEffect
        }
        if (!showPhotoIntro) return@LaunchedEffect
        repeat(PHOTO_SECURITY_MESSAGES.lastIndex) {
            delay(1_750L)
            photoIntroIndex += 1
        }
        delay(2_100L)
        showPhotoIntro = false
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            photoBusy = true
            photoError = ""
            scope.launch {
                runCatching { importProfilePhotoDraft(context, state.session?.uid.orEmpty(), uri) }
                    .onSuccess { draft ->
                        pendingPhoto = draft
                        faceReceipt = null
                        showLiveness = true
                    }
                    .onFailure { error ->
                        photoError = error.message ?: "Fotoğraf okunamadı. Lütfen tekrar dene."
                    }
                photoBusy = false
            }
        }
    }

    fun readLocation() {
        locationBusy = true
        locationError = ""
        scope.launch {
            location = NativeForegroundLocation.read(context)
            locationBusy = false
            if (location == null) {
                locationError = "Konum izni algılandı ama cihazdan koordinat alınamadı. Lütfen telefonun Konum/GPS servisini açıp tekrar dene."
            } else {
                step = 5
            }
        }
    }

    lateinit var locationPermission: androidx.activity.result.ActivityResultLauncher<Array<String>>
    locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) readLocation()
        else {
            locationBusy = false
            locationError = "Konum izni reddedildi. Sonraki adıma geçmek için uygulama ayarlarından konum izni vermelisin."
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    fun requestLocationFlow() {
        when {
            NativeForegroundLocation.hasPermission(context) -> readLocation()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED -> {
                locationBusy = true
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> {
                locationBusy = true
                locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
        }
    }

    if (showLiveness) {
        pendingPhoto?.let { selectedPhoto -> OnboardingLivenessScreen(
            photo = selectedPhoto,
            onCancel = { showLiveness = false },
            onComplete = { receipt ->
                faceReceipt = receipt
                showLiveness = false
            },
        ) }
        return
    }

    val canContinue = when (step) {
        1 -> isOnboardingUsernameSubmitEnabled(
            usernameValid = usernameValid,
            displayName = displayName,
            checkedUsername = state.usernameAvailabilityFor,
            currentUsername = normalizedUsername,
            availability = state.usernameAvailability,
        )
        2 -> age >= 18
        3 -> gender.isNotBlank() && interestedIn.isNotBlank()
        4 -> location != null
        5 -> true
        6 -> bio.trim().isNotBlank()
        7 -> relationshipGoal.isNotBlank()
        8 -> true
        9 -> interests.isNotEmpty()
        10 -> pendingPhoto != null && faceVerified && !showPhotoIntro
        11 -> communityAccepted
        else -> false
    }

    fun finish() {
        val base = viewModel.createEmptyOnboardingProfile(displayName, normalizedUsername, gender, interestedIn)
        val grouped = interestGroups.mapNotNull { group ->
            val selected = interests.filter { it in group.options }
            if (selected.isEmpty()) null else group.label to selected
        }.toMap()
        val now = System.currentTimeMillis()
        viewModel.saveProfile(
            base.copy(
                age = age,
                birthDate = birthDate,
                location = location,
                maxDistance = maxDistance.toInt(),
                bio = bio.trim(),
                relationshipGoal = relationshipGoal,
                occupation = occupation.trim(),
                education = education.trim(),
                interests = interests,
                interestCategories = grouped,
                onboardingCompleted = true,
                isFaceVerified = true,
                mainPhotoLocked = true,
                communityGuidelinesAccepted = true,
                createdAt = now,
                lastActive = now,
                updatedAt = now,
            ),
            pendingPhoto,
            faceReceipt,
        )
    }

    fun advance() {
        if (step == 1 && state.usernameAvailability != NativeUsernameAvailability.Available) {
            advanceAfterUsernameCheck = true
            viewModel.checkUsernameAvailability(normalizedUsername)
            return
        }
        if (step == ONBOARDING_STEPS) finish() else step += 1
    }

    val bottomLabel = when (step) {
        1 -> if (state.usernameAvailability == NativeUsernameAvailability.Checking) "Kontrol Ediliyor..." else "Devam Et"
        4 -> if (locationBusy) "Konum Alınıyor..." else "Konum ve Bildirimlere İzin Ver"
        8 -> "Hobileri Seç"
        9 -> "Fotoğraf Doğrulamasına Geç"
        10 -> "Topluluk Kurallarına Geç"
        11 -> "Profili Tamamla"
        else -> "Devam Et"
    }
    val bottomVisible = step != 10 || !showPhotoIntro
    val bottomEnabled = when (step) {
        4 -> !locationBusy
        else -> canContinue && !state.isSending && !photoBusy
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().imePadding().testTag("onboarding-viewport")) {
        val density = LocalDensity.current
        val metrics = nativeOnboardingMetrics(maxHeight.value, density.fontScale, WindowInsets.ime.getBottom(density) > 0)
        val formWidth = if (maxHeight < 500.dp && maxWidth > maxHeight) 600.dp else 384.dp
        CompositionLocalProvider(LocalNativeOnboardingMetrics provides metrics) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp)
                .padding(top = metrics.topPadding, bottom = metrics.bottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 384.dp).fillMaxWidth().padding(horizontal = 4.dp).testTag("onboarding-progress")) {
                Row(Modifier.fillMaxWidth().height(16.5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(tr("Tiome Kurulumu").uppercase(tiomeUiLocale()),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp, lineHeight = 16.5.sp))
                    Text("$step/$ONBOARDING_STEPS", style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        color = Color(0xFFA3A3A3))
                }
                Row(Modifier.fillMaxWidth().padding(top = metrics.dimension(12f, 8f, 6f)), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(ONBOARDING_STEPS) { index ->
                        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(
                            if (index < step) MaterialTheme.colorScheme.onBackground
                            else if (tiomeIsDark()) Color(0xFF27272A) else Color(0xFFE4E4E7)))
                    }
                }
            }
            Spacer(Modifier.height(metrics.headerGap))
            AnimatedContent(targetState = step, transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically(tween(220)) { 10 }) togetherWith ExitTransition.None
            }, label = "onboarding-step", modifier = Modifier.widthIn(max = formWidth).fillMaxWidth().weight(1f)) { current ->
                // Size the form against its remaining space, not the screen before
                // the progress header, system insets and outer padding were taken out.
                BoxWithConstraints(Modifier.fillMaxSize()) {
                val metrics = nativeOnboardingMetrics(maxHeight.value, density.fontScale, WindowInsets.ime.getBottom(density) > 0, denseText = current == 11)
                CompositionLocalProvider(LocalNativeOnboardingMetrics provides metrics) {
                val mode = when {
                    current in listOf(3, 4, 7, 8) -> "three-auto"
                    current == 5 -> "bottom"
                    current == 10 && showPhotoIntro -> "center"
                    current in listOf(10, 11) -> "flow"
                    else -> "top"
                }
                OnboardingStepFrame(current, mode,
                    backdrop = {
                        OnboardingBackdrop(current)
                        if (current == 5) DistanceMapBackdrop(maxDistance)
                    },
                    header = {
                        when (current) {
                            1 -> OnboardingHeader(tiomeLucideVector("user-round"), "Kullanıcı Adını Belirle", "Aramalarda bulunacağın @kullanıcı adını ve profilde görünecek adını seç.")
                            2 -> OnboardingHeader(tiomeLucideVector("calendar-days"), "Doğum Tarihin", "Gün, ay ve yılı kaydırarak seç. Yaşın otomatik hesaplanır.")
                            3 -> OnboardingTitle("Tanışma Tercihlerin", "Sana uygun kişileri gösterebilmemiz için seçimlerini yap.")
                            5 -> OnboardingTitle("Arama Ayarları", "Keşif listesi bu uzaklık tercihine göre filtrelenecek.")
                            6 -> OnboardingTitle("Kendinden Bahset", "Hobiler ayrı adımda seçilecek; burada kısa profil yazın olacak.", centered = false)
                            7 -> OnboardingTitle("İlişkide Ne Arıyorsun?", "Niyetini en iyi anlatan seçeneği belirle.")
                            8 -> OnboardingTitle("Meslek ve Eğitim", "Profiline biraz daha bağlam ekle. İstersen kısa yazabilirsin.")
                            9 -> OnboardingTitle("Hobilerini Seç", "Seni en iyi anlatan en fazla 5 aktiviteyi seç.")
                            10 -> if (!showPhotoIntro) OnboardingTitle("Fotoğraflar", "Kayıt için ana profil fotoğrafı ve canlı kamera kontrolü zorunlu.", centered = false)
                            11 -> Column {
                                if (!metrics.veryShort) {
                                    Surface(Modifier.size(metrics.iconSize), RoundedCornerShape(16.dp), color = if (tiomeIsDark()) Color(0xFF171717) else Color(0xFFFAFAFA)) {
                                        Box(contentAlignment = Alignment.Center) { TiomeLucide("shield-check", Modifier.size(metrics.iconSize / 2)) }
                                    }
                                    Spacer(Modifier.height(metrics.dimension(24f, 16f, 8f)))
                                }
                                OnboardingTitle("Topluluk Onayı", "Tiome gerçek ve saygılı tanışmalar için kullanılır. Başlamadan önce kuralları onayla.", centered = false)
                            }
                        }
                    },
                    middle = {
                        when (current) {
                            1 -> Column(Modifier.fillMaxWidth().padding(top = metrics.dimension(40f, 20f, 4f)), horizontalAlignment = Alignment.CenterHorizontally) {
                                Column(Modifier.widthIn(max = 320.dp).fillMaxWidth()) {
                                    val focusedLayout = metrics.keyboard && metrics.veryShort
                                    if (!focusedLayout || focusedInput != "displayName") {
                                    if (!focusedLayout) { FieldLabel("Kullanıcı adı"); Spacer(Modifier.height(if (metrics.extraShort) 4.dp else 8.dp)) }
                                    GlassTextField(username, { username = normalizeOnboardingUsername(it) }, "kullanici", prefix = "@",
                                        onFocused = { focusedInput = "username"; requestedInputFocus = null },
                                        requestFocus = requestedInputFocus == "username",
                                        onNext = { focusedInput = "displayName"; requestedInputFocus = "displayName" },
                                        trailing = {
                                            when (state.usernameAvailability) {
                                                NativeUsernameAvailability.Checking -> FlameLoader(20.dp)
                                                NativeUsernameAvailability.Available -> TiomeLucide("circle-check", Modifier.size(20.dp))
                                                NativeUsernameAvailability.Taken -> TiomeLucide("x", Modifier.size(20.dp))
                                                else -> Unit
                                            }
                                        })
                                    if (!focusedLayout) {
                                    Spacer(Modifier.height(if (metrics.extraShort) 4.dp else 8.dp))
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        val status = when (state.usernameAvailability) {
                                            NativeUsernameAvailability.Checking -> "Anlık olarak kontrol ediliyor..."
                                            NativeUsernameAvailability.Available -> "@$normalizedUsername kullanılabilir"
                                            NativeUsernameAvailability.Taken -> "@$normalizedUsername başka biri tarafından alınmış"
                                            NativeUsernameAvailability.Invalid -> "2-10 karakter; küçük harf, rakam, nokta veya alt çizgi kullan"
                                            NativeUsernameAvailability.Error -> "Kontrol edilemedi; Devam ile yeniden denenecek"
                                            else -> if (normalizedUsername.isBlank()) "@kullanici" else "@$normalizedUsername"
                                        }
                                        Text(tr(status), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                                            color = if (state.usernameAvailability == NativeUsernameAvailability.Available) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("${username.length}/10", style = MaterialTheme.typography.labelMedium, color = Color(0xFFA3A3A3))
                                    }
                                    Spacer(Modifier.height(metrics.dimension(16f, 12f, 6f)))
                                    }
                                    }
                                    if (!focusedLayout || focusedInput == "displayName") {
                                    if (!focusedLayout) { FieldLabel("Profilde görünecek adın"); Spacer(Modifier.height(if (metrics.extraShort) 4.dp else 8.dp)) }
                                    GlassTextField(displayName, { displayName = it.take(32) }, "Adın", centerText = true,
                                        minHeight = if (focusedLayout || metrics.extraShort) 48.dp else 58.dp, fill = MaterialTheme.colorScheme.surface, fontSize = 16.sp,
                                        onFocused = { focusedInput = "displayName"; requestedInputFocus = null },
                                        requestFocus = requestedInputFocus == "displayName")
                                    if (!focusedLayout && !metrics.extraShort) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(tr("Profil ön izlemelerinde bu ad görünür"), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Color(0xFFA3A3A3))
                                        Text("${displayName.trim().length}/32", style = MaterialTheme.typography.labelMedium, color = Color(0xFFA3A3A3))
                                    }
                                    }
                                    }
                                }
                            }
                            2 -> Column(Modifier.fillMaxWidth().padding(top = metrics.dimension(40f, 20f, 8f)), horizontalAlignment = Alignment.CenterHorizontally) {
                                DateOfBirthWheel(birthDate) { birthDate = it }
                                Spacer(Modifier.height(metrics.dimension(40f, 20f, 8f)))
                                Text(if (birthDate.isBlank()) tr("Seçmek için çarka dokun veya kaydır.")
                                    else if (age >= 18) tr("{{count}} yaş olarak kaydedilecek.", "count" to age) else tr("En az 18 yaşında olmalısın."),
                                    style = MaterialTheme.typography.labelMedium, color = Color(0xFFA3A3A3), textAlign = TextAlign.Center)
                                Spacer(Modifier.height(metrics.dimension(20f, 8f, 0f)))
                            }
                            3 -> Column(Modifier.fillMaxWidth().padding(vertical = metrics.dimension(32f, 16f, 8f)), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.widthIn(max = 320.dp)) { ChoiceGrid("Ben...", gender, listOf("Erkek", "Kadın"), 2) { gender = it } }
                                Spacer(Modifier.height(metrics.dimension(36f, 24f, 12f)))
                                Box(Modifier.widthIn(max = 320.dp)) { ChoiceGrid("Tanışmak istediğim...", interestedIn, listOf("Kadın", "Erkek", "Her İkisi"), 3) { interestedIn = it } }
                            }
                            4 -> Column(Modifier.fillMaxWidth().padding(vertical = metrics.dimension(32f, 16f, 8f)), horizontalAlignment = Alignment.CenterHorizontally) {
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    OnboardingIcon(tiomeLucideVector("map-pin")); OnboardingIcon(tiomeLucideVector("target"))
                                }
                                Spacer(Modifier.height(metrics.dimension(28f, 16f, 8f)))
                                OnboardingTitle("Konum İzni", "Yakından uzağa doğru eşleşme gösterebilmemiz için konum izni zorunlu.")
                                Spacer(Modifier.height(metrics.dimension(32f, 16f, 8f)))
                                if (locationError.isNotBlank()) StatusPanel(locationError, false) {
                                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                }
                            }
                            5 -> Column(Modifier.fillMaxWidth()) {
                                GlassPanel {
                                    Row(Modifier.fillMaxWidth().height(28.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(tr("Maksimum Mesafe"), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                        Text("${maxDistance.toInt()} km", style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold))
                                    }
                                    Spacer(Modifier.height(metrics.dimension(20f, 16f, 8f)))
                                    TiomeDistanceSlider(maxDistance) { maxDistance = it }
                                    Spacer(Modifier.height(metrics.dimension(12f, 8f, 4f)))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("1 km", style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp), color = Color(0xFFA3A3A3))
                                        Text(tr("Yakın kişiler önce gösterilir"), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp), color = Color(0xFFA3A3A3))
                                        Text("100 km", style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp), color = Color(0xFFA3A3A3))
                                    }
                                }
                            }
                            6 -> Column(Modifier.fillMaxWidth().padding(top = metrics.dimension(32f, 16f, 8f, 4f))) {
                                if (!metrics.keyboard || !metrics.veryShort) {
                                Text(tr("Hakkında"), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                Spacer(Modifier.height(8.dp))
                                }
                                Surface(Modifier.fillMaxWidth().height(metrics.dimension(144f, 112f, if (metrics.keyboard) 72f else 96f, if (metrics.keyboard) 56f else 96f)), RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                                    BasicTextField(bio, { bio = it.take(500) }, Modifier.padding(metrics.dimension(16f, 12f, 10f)).testTag("onboarding-bio"), textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                                        decorationBox = { inner -> Box { if (bio.isBlank()) Text(tr("Kendini kısaca anlat..."), style = MaterialTheme.typography.bodyLarge, color = Color(0xFFA3A3A3)); inner() } })
                                }
                                Spacer(Modifier.height(if (metrics.keyboard && metrics.veryShort) 4.dp else 8.dp))
                                Text("${bio.length}/500", Modifier.fillMaxWidth(), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp,
                                    lineHeight = if (metrics.keyboard && metrics.veryShort) 16.sp else MaterialTheme.typography.bodyMedium.lineHeight), color = Color(0xFFA3A3A3))
                            }
                            7 -> Column(Modifier.fillMaxWidth().padding(vertical = metrics.dimension(32f, 16f, 8f)), verticalArrangement = Arrangement.spacedBy(metrics.dimension(12f, 10f, 8f))) {
                                relationshipGoals.chunked(2).forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        row.forEach { goal -> RelationshipCard(goal, relationshipGoal == goal.label, Modifier.weight(1f)) { relationshipGoal = goal.label } }
                                    }
                                }
                            }
                            8 -> Column(Modifier.fillMaxWidth().padding(vertical = metrics.dimension(40f, 20f, 8f, 4f)), horizontalAlignment = Alignment.CenterHorizontally) {
                                Column(Modifier.widthIn(max = 320.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(metrics.dimension(20f, 16f, 10f))) {
                                    val focusedLayout = metrics.keyboard && metrics.veryShort
                                    if (!focusedLayout || focusedInput != "education") {
                                        GlassTextField(occupation, { occupation = it.take(60) }, "Meslek", leadingIcon = tiomeLucideVector("briefcase-business"), centerText = true, minHeight = metrics.dimension(66f, 56f, 48f), fontSize = 16.sp,
                                            onFocused = { focusedInput = "occupation"; requestedInputFocus = null },
                                            requestFocus = requestedInputFocus == "occupation",
                                            onNext = { focusedInput = "education"; requestedInputFocus = "education" })
                                    }
                                    if (!focusedLayout || focusedInput == "education") {
                                        GlassTextField(education, { education = it.take(80) }, "Eğitim", leadingIcon = tiomeLucideVector("graduation-cap"), centerText = true, minHeight = metrics.dimension(66f, 56f, 48f), fontSize = 16.sp,
                                            onFocused = { focusedInput = "education"; requestedInputFocus = null }, requestFocus = requestedInputFocus == "education")
                                    }
                                }
                            }
                            9 -> Column(Modifier.fillMaxWidth()) {
                                LazyRow(Modifier.fillMaxWidth().padding(top = if (metrics.extraShort) 2.dp else metrics.dimension(20f, 12f, 6f, 4f), bottom = if (metrics.extraShort) 2.dp else metrics.dimension(28f, 16f, 8f, 4f)), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(interestGroups, key = { it.id }) { group -> CategoryPill(group.label, selectedGroup == group.id) { selectedGroup = group.id } }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(if (metrics.extraShort) 6.dp else metrics.dimension(12f, 10f, 8f))) {
                                    interestGroups.first { it.id == selectedGroup }.options.chunked(if (metrics.extraShort) 3 else 2).forEach { row ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            row.forEach { option ->
                                                InterestCard(option, option in interests, Modifier.weight(1f)) {
                                                    interests = if (option in interests) interests - option else if (interests.size < MAX_INTERESTS) interests + option else interests
                                                }
                                            }
                                        }
                                    }
                                }
                                Column(Modifier.fillMaxWidth().padding(top = if (metrics.extraShort) 4.dp else metrics.dimension(32f, 16f, 8f), bottom = if (metrics.extraShort) 0.dp else metrics.dimension(32f, 16f, 4f))) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        if (metrics.extraShort) Text(tr(if (interests.isEmpty()) "En az 1 hobi seçmelisin." else "Seçilenler"), style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 15.sp))
                                        else FieldLabel("Seçilenler")
                                        Text("${interests.size}/$MAX_INTERESTS", style = MaterialTheme.typography.labelMedium)
                                    }
                                    if (!metrics.extraShort || interests.isNotEmpty()) {
                                    Spacer(Modifier.height(if (metrics.extraShort) 4.dp else 8.dp))
                                    Column(Modifier.heightIn(min = if (metrics.extraShort) 0.dp else metrics.dimension(40f, 36f, 32f))) {
                                        if (interests.isEmpty()) Text(tr("En az 1 hobi seçmelisin."), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp), color = Color(0xFFA3A3A3))
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(interests, key = { it }) { interest -> SelectedInterestChip(interest) { interests = interests - interest } }
                                        }
                                    }
                                    }
                                }
                            }
                            10 -> if (showPhotoIntro) Box(Modifier.fillMaxWidth().heightIn(min = metrics.dimension(420f, 280f, 180f)), contentAlignment = Alignment.Center) {
                                PhotoIntroCard(photoIntroIndex)
                            } else Column(Modifier.fillMaxWidth().padding(top = if (metrics.extraShort) 4.dp else metrics.dimension(16f, 12f, 6f), bottom = if (metrics.extraShort) 4.dp else metrics.dimension(40f, 20f, 8f)), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (photoError.isNotBlank()) StatusPanel(photoError, false)
                                ProfilePhotoPicker(pendingPhoto, faceVerified, photoBusy) {
                                    if (!faceVerified && !photoBusy) photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                                if (pendingPhoto != null && !faceVerified) {
                                    Spacer(Modifier.height(if (metrics.extraShort) 4.dp else metrics.dimension(16f, 12f, 8f)))
                                    Button({ showLiveness = true }, Modifier.fillMaxWidth().height(metrics.buttonHeight), shape = CircleShape) { Text(tr("Ayrı Canlılık Kontrolünü Başlat")) }
                                }
                            }
                            11 -> Column(Modifier.fillMaxWidth().padding(top = metrics.dimension(24f, 12f, 6f, 2f))) {
                                Surface(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), color = if (tiomeIsDark()) Color(0xFF18181B) else Color(0xFFFAFAFA),
                                    border = BorderStroke(1.dp, if (tiomeIsDark()) Color(0xFF27272A) else Color(0xFFF4F4F5))) {
                                    Column(Modifier.padding(metrics.dimension(20f, 16f, 10f, 6f)), verticalArrangement = Arrangement.spacedBy(metrics.dimension(12f, 8f, 6f, 3f))) {
                                        communityRules.forEach { rule -> Row(verticalAlignment = Alignment.Top) {
                                            TiomeLucide("circle-check", Modifier.padding(top = 2.dp).size(16.dp))
                                            Spacer(Modifier.width(12.dp))
                                            Text(tr(rule), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(fontSize = metrics.bodySize.sp, lineHeight = if (metrics.tight) 14.sp else if (metrics.tier == 2) 16.sp else 22.75.sp))
                                        } }
                                    }
                                }
                                Spacer(Modifier.height(metrics.dimension(24f, 16f, 8f, 4f)))
                                Surface(Modifier.fillMaxWidth().clickable { communityAccepted = !communityAccepted }, RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                                    Row(Modifier.padding(metrics.dimension(16f, 12f, 10f, 6f)), verticalAlignment = Alignment.Top) {
                                        Box(Modifier.padding(top = 4.dp).size(16.dp).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp)).background(if (communityAccepted) MaterialTheme.colorScheme.onBackground else Color.Transparent)) {
                                            if (communityAccepted) TiomeLucide("check", Modifier.size(16.dp), MaterialTheme.colorScheme.background)
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Text(tr("Topluluk kurallarını okudum ve Tiome'u saygılı tanışmalar için kullanacağımı onaylıyorum."), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(fontSize = metrics.bodySize.sp, lineHeight = if (metrics.tight) 14.sp else if (metrics.tier == 2) 16.sp else 21.sp, fontWeight = FontWeight.SemiBold))
                                    }
                                }
                                Spacer(Modifier.height(metrics.dimension(32f, 16f, 4f, 0f)))
                            }
                        }
                    },
                    footer = {
                        if (bottomVisible) Button(
                            onClick = { if (step == 4) requestLocationFlow() else advance() }, enabled = bottomEnabled,
                            modifier = Modifier.fillMaxWidth().height(metrics.buttonHeight).testTag("onboarding-continue"), shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Black, contentColor = Color.White,
                                disabledContainerColor = Color.Black.copy(alpha = .5f), disabledContentColor = Color.White),
                            border = BorderStroke(1.dp, if (bottomEnabled) { if (tiomeIsDark()) Color(0xFF525252) else Color.Black } else { if (tiomeIsDark()) Color(0xFF2E2E2E) else Color(0xFF808080) }),
                        ) {
                            if (state.isSending || photoBusy || locationBusy) FlameLoader(22.dp, Color.White)
                            else Text(tr(bottomLabel), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, lineHeight = 24.sp))
                        }
                    },
                )
                }
                }
            }
            if (!state.error.isNullOrBlank()) Text(tr(state.error), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        if (state.isSending) SavingProfileOverlay()
        }
      }
    }
}

/** The viewport bounds every step; the action never moves below the screen. */
@Composable
private fun OnboardingStepFrame(step: Int, mode: String, backdrop: @Composable () -> Unit,
    header: @Composable () -> Unit, middle: @Composable () -> Unit, footer: @Composable () -> Unit) {
    val metrics = LocalNativeOnboardingMetrics.current
    val observer = LocalNativeOnboardingLayoutObserver.current
    Layout(content = {
        Box(Modifier.fillMaxSize()) { backdrop() }
        Box(Modifier.fillMaxWidth().testTag("onboarding-header")) { header() }
        Box(Modifier.fillMaxWidth().testTag("onboarding-fields")) { middle() }
        Box(Modifier.fillMaxWidth().testTag("onboarding-action")) { footer() }
    }, modifier = if (step == 5) Modifier.fillMaxSize() else Modifier.fillMaxSize().clipToBounds()) { children, constraints ->
        val natural = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val h = children[1].measure(natural)
        val m = children[2].measure(natural)
        val f = children[3].measure(natural)
        val height = constraints.maxHeight
        val positions = nativeOnboardingSections(height, h.height, m.height, f.height, metrics.sectionGap.roundToPx(), mode)
        val bg = children[0].measure(Constraints.fixed(constraints.maxWidth, height))
        observer?.invoke(NativeOnboardingLayoutEvidence(step, height, h.height, m.height, f.height,
            positions.middleY, positions.footerY, positions.fits, metrics.keyboard))
        layout(constraints.maxWidth, height) {
            bg.place(0, 0); h.place(0, 0); m.place(0, positions.middleY); f.place(0, positions.footerY)
        }
    }
}

@Composable
private fun TiomeDistanceSlider(value: Float, onChange: (Float) -> Unit) {
    val fraction = ((value - 1f) / 99f).coerceIn(0f, 1f)
    BoxWithConstraints(Modifier.fillMaxWidth().height(32.dp)) {
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(8.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
        Box(Modifier.align(Alignment.CenterStart).fillMaxWidth(fraction).height(8.dp).background(Color.White, CircleShape))
        Box(Modifier.align(Alignment.CenterStart).offset(x = maxWidth * fraction - 14.dp).size(28.dp).border(4.dp, MaterialTheme.colorScheme.surface, CircleShape).background(MaterialTheme.colorScheme.onBackground, CircleShape))
        Slider(value, onChange, Modifier.fillMaxSize().alpha(0f), valueRange = 1f..100f, steps = 98)
    }
}

@Composable
private fun OnboardingHeader(icon: androidx.compose.ui.graphics.vector.ImageVector?, title: String, body: String) {
    val metrics = LocalNativeOnboardingMetrics.current
    if (metrics.keyboard && metrics.veryShort) return
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        if (icon != null && !metrics.keyboard && !metrics.veryShort) {
            OnboardingIcon(icon)
            Spacer(Modifier.height(metrics.dimension(24f, 16f, 8f)))
        }
        Text(tr(title), style = MaterialTheme.typography.headlineMedium.copy(fontSize = metrics.headlineSize.sp,
            lineHeight = if (metrics.tight) 26.sp else MaterialTheme.typography.headlineMedium.lineHeight), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
        if (!metrics.keyboard && !metrics.extraShort) {
            Spacer(Modifier.height(metrics.dimension(8f, 6f, 4f)))
            Text(tr(body), style = MaterialTheme.typography.bodyMedium.copy(fontSize = metrics.bodySize.sp, lineHeight = metrics.dimension(22.75f, 20f, 18f, 16f).value.sp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.widthIn(max = 320.dp))
        }
    }
}

@Composable
private fun OnboardingTitle(title: String, body: String, centered: Boolean = true) {
    val metrics = LocalNativeOnboardingMetrics.current
    if (metrics.keyboard && metrics.veryShort) return
    val alignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    val textAlign = if (centered) TextAlign.Center else TextAlign.Start
    Column(Modifier.fillMaxWidth(), horizontalAlignment = alignment) {
        Text(tr(title), style = MaterialTheme.typography.headlineMedium.copy(fontSize = metrics.headlineSize.sp,
            lineHeight = if (metrics.tight) 26.sp else MaterialTheme.typography.headlineMedium.lineHeight), fontWeight = FontWeight.SemiBold, textAlign = textAlign)
        if (!metrics.keyboard && !metrics.extraShort) {
            Spacer(Modifier.height(metrics.dimension(8f, 6f, 4f)))
            Text(tr(body), style = if (metrics.tier == 0) {
                if (centered) MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.75.sp) else MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp)
            } else MaterialTheme.typography.bodyMedium.copy(fontSize = metrics.bodySize.sp, lineHeight = if (metrics.tight) 16.sp else if (metrics.tier == 2) 18.sp else 20.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = textAlign,
                modifier = if (centered) Modifier.widthIn(max = 320.dp) else Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun OnboardingIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    val metrics = LocalNativeOnboardingMetrics.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = if (tiomeIsDark()) .10f else .05f),
        modifier = Modifier.size(metrics.iconSize),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(metrics.iconSize / 2)) }
    }
}

private data class BackdropSpec(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val alignment: Alignment,
    val x: Dp,
    val y: Dp,
    val size: Dp,
    val rotation: Float,
)

@Composable
private fun OnboardingBackdrop(step: Int) {
    val specs = when (step) {
        1 -> listOf(
            BackdropSpec(tiomeLucideVector("user-round"), Alignment.TopStart, 8.dp, 96.dp, 64.dp, -12f),
            BackdropSpec(tiomeLucideVector("sparkles"), Alignment.TopEnd, (-24).dp, 144.dp, 48.dp, 12f),
            BackdropSpec(tiomeLucideVector("message-circle"), Alignment.BottomStart, 32.dp, (-144).dp, 56.dp, 6f),
            BackdropSpec(tiomeLucideVector("target"), Alignment.BottomEnd, (-20).dp, (-208).dp, 64.dp, -6f),
        )
        2 -> listOf(
            BackdropSpec(tiomeLucideVector("calendar-days"), Alignment.TopStart, 12.dp, 96.dp, 64.dp, 6f),
            BackdropSpec(tiomeLucideVector("trophy"), Alignment.TopEnd, (-20).dp, 160.dp, 56.dp, -12f),
            BackdropSpec(tiomeLucideVector("sparkles"), Alignment.BottomStart, 32.dp, (-192).dp, 48.dp, 12f),
            BackdropSpec(tiomeLucideVector("circle-check"), Alignment.BottomEnd, (-28).dp, (-128).dp, 64.dp, -6f),
        )
        3 -> listOf(
            BackdropSpec(tiomeLucideVector("users"), Alignment.TopStart, 12.dp, 112.dp, 80.dp, -6f),
            BackdropSpec(tiomeLucideVector("target"), Alignment.TopEnd, (-20).dp, 176.dp, 64.dp, 12f),
            BackdropSpec(tiomeLucideVector("heart-handshake"), Alignment.BottomStart, 24.dp, (-176).dp, 64.dp, 6f),
            BackdropSpec(tiomeLucideVector("sparkles"), Alignment.BottomEnd, (-32).dp, (-128).dp, 48.dp, -12f),
        )
        4 -> listOf(
            BackdropSpec(tiomeLucideVector("map-pin"), Alignment.TopStart, 16.dp, 96.dp, 64.dp, -12f),
            BackdropSpec(tiomeLucideVector("target"), Alignment.TopEnd, (-16).dp, 144.dp, 80.dp, 12f),
            BackdropSpec(tiomeLucideVector("footprints"), Alignment.BottomStart, 28.dp, (-160).dp, 64.dp, 6f),
            BackdropSpec(tiomeLucideVector("shield-check"), Alignment.BottomEnd, (-32).dp, (-112).dp, 56.dp, -6f),
        )
        6 -> listOf(
            BackdropSpec(tiomeLucideVector("message-circle"), Alignment.TopStart, 16.dp, 96.dp, 64.dp, -12f),
            BackdropSpec(tiomeLucideVector("palette"), Alignment.TopEnd, (-28).dp, 176.dp, 56.dp, 12f),
            BackdropSpec(tiomeLucideVector("book-open"), Alignment.BottomStart, 32.dp, (-144).dp, 64.dp, 6f),
            BackdropSpec(tiomeLucideVector("sparkles"), Alignment.BottomEnd, (-32).dp, (-208).dp, 48.dp, -6f),
        )
        7 -> listOf(
            BackdropSpec(tiomeLucideVector("heart-handshake"), Alignment.TopStart, 12.dp, 96.dp, 64.dp, -6f),
            BackdropSpec(tiomeLucideVector("users"), Alignment.TopEnd, (-20).dp, 160.dp, 64.dp, 12f),
            BackdropSpec(tiomeLucideVector("message-circle"), Alignment.BottomStart, 32.dp, (-144).dp, 56.dp, 6f),
            BackdropSpec(tiomeLucideVector("sparkles"), Alignment.BottomEnd, (-32).dp, (-192).dp, 48.dp, -12f),
        )
        8 -> listOf(
            BackdropSpec(tiomeLucideVector("briefcase-business"), Alignment.TopStart, 8.dp, 96.dp, 64.dp, -12f),
            BackdropSpec(tiomeLucideVector("graduation-cap"), Alignment.TopEnd, (-20).dp, 144.dp, 80.dp, 12f),
            BackdropSpec(tiomeLucideVector("book-open"), Alignment.BottomStart, 32.dp, (-160).dp, 56.dp, 6f),
            BackdropSpec(tiomeLucideVector("sparkles"), Alignment.BottomEnd, (-36).dp, (-224).dp, 48.dp, -6f),
        )
        10 -> listOf(
            BackdropSpec(tiomeLucideVector("camera"), Alignment.TopStart, 16.dp, 112.dp, 64.dp, -12f),
            BackdropSpec(tiomeLucideVector("shield-check"), Alignment.TopEnd, (-24).dp, 160.dp, 64.dp, 12f),
            BackdropSpec(tiomeLucideVector("circle-check"), Alignment.BottomStart, 32.dp, (-160).dp, 56.dp, 6f),
            BackdropSpec(tiomeLucideVector("sparkles"), Alignment.BottomEnd, (-32).dp, (-224).dp, 48.dp, -6f),
        )
        else -> emptyList()
    }
    Box(Modifier.fillMaxSize().alpha(.20f)) {
        specs.forEach { spec ->
            Icon(
                spec.icon,
                null,
                Modifier.align(spec.alignment).offset(spec.x, spec.y).size(spec.size).graphicsLayer(rotationZ = spec.rotation),
                tint = Color.Black.copy(alpha = .58f),
            )
        }
    }
}

@Composable
private fun FieldLabel(label: String) {
    Text(
        tr(label).uppercase(tiomeUiLocale()),
        style = MaterialTheme.typography.labelMedium,
        color = Color(0xFFA3A3A3),
    )
}

@Composable
private fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    prefix: String = "",
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    trailing: @Composable () -> Unit = {},
    centerText: Boolean = false,
    minHeight: Dp = 54.dp,
    singleLine: Boolean = true,
    fill: Color = MaterialTheme.colorScheme.surfaceVariant,
    fontSize: TextUnit = 18.sp,
    onFocused: () -> Unit = {},
    requestFocus: Boolean = false,
    onNext: (() -> Unit)? = null,
) {
    val metrics = LocalNativeOnboardingMetrics.current
    val inputFocus = remember { FocusRequester() }
    LaunchedEffect(requestFocus) { if (requestFocus) inputFocus.requestFocus() }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = fill,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (minHeight == 54.dp) metrics.buttonHeight else minHeight).padding(horizontal = 16.dp, vertical = metrics.dimension(12f, 10f, 6f)),
            verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
        ) {
            if (leadingIcon != null) {
                Icon(leadingIcon, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
            }
            if (prefix.isNotBlank()) { Text(prefix, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp)); Spacer(Modifier.width(4.dp)) }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f).focusRequester(inputFocus).onFocusChanged { if (it.isFocused) onFocused() }.testTag("onboarding-input-$placeholder"),
                singleLine = singleLine,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = if (onNext != null) ImeAction.Next else ImeAction.Done),
                keyboardActions = KeyboardActions(onNext = { onNext?.invoke() }),
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    fontSize = if (fontSize == 18.sp && metrics.tier > 0) 16.sp else fontSize,
                    lineHeight = if (fontSize == 18.sp) 28.sp else 24.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = if (centerText) TextAlign.Center else TextAlign.Start,
                ),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) {
                        if (value.isBlank()) {
                            Text(
                                tr(placeholder),
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = fontSize),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .65f),
                                textAlign = if (centerText) TextAlign.Center else TextAlign.Start,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        inner()
                    }
                },
            )
            trailing()
        }
    }
}

@Composable
private fun ChoiceGrid(label: String, selected: String, options: List<String>, columns: Int, onSelect: (String) -> Unit) {
    val metrics = LocalNativeOnboardingMetrics.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(metrics.dimension(12f, 8f, 6f)), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(tr(label), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 14.sp, lineHeight = 20.sp))
        options.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (columns == 2) 12.dp else 8.dp)) {
                row.forEach { option ->
                    Surface(
                        modifier = Modifier.weight(1f).height(metrics.dimension(64f, 56f, 48f)).clickable { onSelect(option) },
                        shape = RoundedCornerShape(22.dp),
                        color = if (selected == option) MaterialTheme.colorScheme.primary.copy(alpha = .08f) else MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, if (selected == option) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline),
                    ) { Box(contentAlignment = Alignment.Center) { Text(tr(option), style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp), textAlign = TextAlign.Center) } }
                }
            }
        }
    }
}

@Composable
private fun RelationshipCard(goal: RelationshipGoal, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val metrics = LocalNativeOnboardingMetrics.current
    Surface(
        modifier = modifier.then(if (metrics.extraShort) Modifier.heightIn(min = 64.dp) else Modifier.height(metrics.dimension(144f, 116f, 96f))).clickable(onClick = onClick),
        shape = RoundedCornerShape(26.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .08f) else MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline),
    ) {
        if (metrics.extraShort) Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(goal.icon, null, Modifier.size(20.dp))
            Text(tr(goal.label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 13.sp, lineHeight = 18.sp), textAlign = TextAlign.Center)
        } else Column(Modifier.padding(metrics.dimension(16f, 12f, 8f)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(goal.icon, null, Modifier.size(metrics.dimension(32f, 24f, 20f)))
            Spacer(Modifier.height(metrics.dimension(12f, 8f, 4f)))
            Text(tr(goal.label), style = MaterialTheme.typography.bodyLarge.copy(fontSize = if (metrics.tier == 2) 13.sp else 16.sp, lineHeight = if (metrics.tier == 2) 18.sp else 24.sp), textAlign = TextAlign.Center)
            Spacer(Modifier.height(metrics.dimension(4f, 4f, 2f)))
            if (!metrics.extraShort) Text(tr(goal.description), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 10.sp, lineHeight = 16.25.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun CategoryPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val metrics = LocalNativeOnboardingMetrics.current
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        border = null,
    ) { Text(tr(label), Modifier.padding(horizontal = 16.dp, vertical = metrics.dimension(8f, 8f, 6f)), style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp)) }
}

private fun interestIcon(option: String): androidx.compose.ui.graphics.vector.ImageVector {
    val normalized = option.lowercase(Locale.forLanguageTag("tr-TR"))
    return when {
        normalized.contains("fitness") || normalized.contains("spor") || normalized.contains("pilates") -> tiomeLucideVector("dumbbell")
        normalized.contains("futbol") || normalized.contains("basket") || normalized.contains("voley") -> tiomeLucideVector("trophy")
        normalized.contains("koş") || normalized.contains("yürüy") -> tiomeLucideVector("footprints")
        normalized.contains("foto") -> tiomeLucideVector("camera")
        normalized.contains("müzik") || normalized.contains("konser") -> tiomeLucideVector("music-2")
        normalized.contains("seyahat") || normalized.contains("gezi") -> tiomeLucideVector("plane")
        normalized.contains("kahve") -> tiomeLucideVector("coffee")
        normalized.contains("kitap") -> tiomeLucideVector("book-open")
        normalized.contains("film") || normalized.contains("dizi") -> tiomeLucideVector("film")
        normalized.contains("oyun") -> tiomeLucideVector("gamepad-2")
        normalized.contains("yemek") || normalized.contains("mutfak") -> tiomeLucideVector("utensils")
        normalized.contains("doğa") || normalized.contains("kamp") -> tiomeLucideVector("mountain")
        normalized.contains("sanat") || normalized.contains("tasarım") -> tiomeLucideVector("palette")
        else -> tiomeLucideVector("sparkles")
    }
}

@Composable
private fun HobbyAmbientBackdrop() {
    val monochrome = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    Box(Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.tiome_flame),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().alpha(.34f).graphicsLayer(scaleX = 1.12f, scaleY = 1.12f),
            contentScale = ContentScale.Crop,
            colorFilter = monochrome,
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background.copy(alpha = .54f),
                        Color.Black.copy(alpha = .32f),
                        MaterialTheme.colorScheme.background.copy(alpha = .72f),
                        MaterialTheme.colorScheme.background,
                    ),
                ),
            ),
        )
    }
}

@Composable
private fun InterestCard(option: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val metrics = LocalNativeOnboardingMetrics.current
    val photoAlpha by animateFloatAsState(if (selected) .92f else 0f, tween(260), label = "hobby-photo")
    Surface(
        modifier = modifier.then(if (metrics.extraShort) Modifier.heightIn(min = 48.dp) else Modifier.height(metrics.dimension(96f, 76f, 56f, 48f))).tiomeCssShadow(24.dp, if (selected) 34.dp else 12.dp, if (selected) 16.dp else 3.dp, Color.Black.copy(alpha = if (selected) .18f else if (tiomeIsDark()) .12f else .03f)).clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        color = if (selected) Color(0xBD121212) else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) Color.White else if (tiomeIsDark()) Color(0xFFD4D4D8) else Color(0xFF52525B),
        border = BorderStroke(1.dp, if (selected) Color.White.copy(alpha = .42f) else MaterialTheme.colorScheme.outline),
    ) {
        Box(if (metrics.extraShort) Modifier.fillMaxWidth() else Modifier.fillMaxSize()) {
            if (photoAlpha > 0f) {
                val monochrome = remember { ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
                    .1574496f, .528528f, .0532224f, 0f, -10.098f,
                    .1574496f, .528528f, .0532224f, 0f, -10.098f,
                    .1574496f, .528528f, .0532224f, 0f, -10.098f,
                    0f, 0f, 0f, 1f, 0f,
                ))) }
                Image(
                    painter = painterResource(R.drawable.tiome_flame),
                    contentDescription = null,
                    modifier = Modifier.matchParentSize().alpha(photoAlpha),
                    contentScale = ContentScale.Crop,
                    colorFilter = monochrome,
                )
                Box(Modifier.matchParentSize().alpha(photoAlpha / .92f).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .14f), Color.Black.copy(alpha = .48f)))))
                Canvas(Modifier.matchParentSize().alpha(photoAlpha / .92f)) {
                    drawRect(Brush.radialGradient(listOf(Color(0xFF414141).copy(alpha = .24f), Color.Transparent), center = Offset(size.width * .5f, size.height * .16f), radius = maxOf(size.width, size.height) * .58f))
                }
            }
            Column((if (metrics.extraShort) Modifier.fillMaxWidth() else Modifier.fillMaxSize()).padding(metrics.dimension(12f, 8f, 6f, 4f)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(interestIcon(option), null, Modifier.size(metrics.dimension(28f, 24f, 20f, 16f)))
                Spacer(Modifier.height(metrics.dimension(8f, 6f, 4f, 2f)))
                Text(tr(option), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun SelectedInterestChip(label: String, onRemove: () -> Unit) {
    val compact = LocalNativeOnboardingMetrics.current.extraShort
    Surface(
        modifier = Modifier.clickable(onClick = onRemove),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Row(Modifier.padding(horizontal = 11.dp, vertical = if (compact) 4.dp else 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr(label), style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Outlined.Close, tr("Kaldır"), Modifier.size(13.dp))
        }
    }
}

@Composable
private fun GlassPanel(content: @Composable ColumnScope.() -> Unit) {
    val metrics = LocalNativeOnboardingMetrics.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) { Column(Modifier.padding(metrics.dimension(20f, 16f, 12f)), content = content) }
}

@Composable
private fun DistanceMapScene(distance: Float) {
    val progress = ((distance - 1f) / 99f).coerceIn(0f, 1f)
    Surface(
        modifier = Modifier.fillMaxWidth().height(230.dp),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surfaceVariant)))) {
            repeat(3) { ring ->
                Box(
                    Modifier.align(Alignment.Center).size((90 + ring * 52).dp).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .48f), CircleShape),
                )
            }
            OnboardingIconAt(tiomeLucideVector("user-round"), Alignment.CenterStart, (14 + progress * 74).dp)
            OnboardingIconAt(tiomeLucideVector("map-pin"), Alignment.CenterEnd, (-14 - progress * 74).dp)
            Text("${distance.toInt()} km", Modifier.align(Alignment.BottomCenter).padding(16.dp), style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun DistanceMapBackdrop(distance: Float) {
    val progress = ((distance - 1f) / 99f).coerceIn(0f, 1f)
    val dark = tiomeIsDark()
    val canvas = MaterialTheme.colorScheme.background
    val viewportWidth = with(LocalDensity.current) { LocalView.current.width.toDp() }
        .takeIf { it > 0.dp } ?: LocalConfiguration.current.screenWidthDp.dp
    BoxWithConstraints(Modifier.fillMaxSize().requiredWidth(viewportWidth).clipToBounds().testTag("onboarding-distance-preview")) {
        val mapWidth = maxWidth + 224.dp
        val mapHeight = maxHeight + 880.dp
        val mapScale = 1.03f + progress * .06f
        val originY = -420.dp + mapHeight * .54f
        fun mapY(fraction: Float) = originY + (-420.dp + mapHeight * fraction - originY) * mapScale
        fun mapX(fraction: Float) = maxWidth / 2 + (-112.dp + mapWidth * fraction - maxWidth / 2) * mapScale
        val routeY = mapY(.5f)
        val radiusY = mapY(.49f)
        val radiusScale = (.48f + progress * .58f) * mapScale
        val routeInk = Color(0xFF414141)
        Canvas(Modifier.fillMaxSize()) {
            if (dark) rotate(-8f) {
                val spacing = 76.dp.toPx() * (1 + progress * .12f)
                for (i in -15..15) {
                    val x = size.width / 2 + i * spacing
                    val y = size.height / 2 + i * spacing
                    drawLine(Color.White.copy(alpha = .055f * .52f), Offset(x, -size.height), Offset(x, size.height * 2), 1.dp.toPx())
                    drawLine(Color.White.copy(alpha = .05f * .52f), Offset(-size.width, y), Offset(size.width * 2, y), 1.dp.toPx())
                }
            }
            val center = Offset(size.width / 2, radiusY.toPx())
            val radius = 155.dp.toPx() * radiusScale
            drawCircle(routeInk.copy(alpha = .055f), radius + (24 + progress * 44).dp.toPx() * radiusScale, center)
            drawCircle(canvas, radius, center)
            drawCircle(Brush.radialGradient(listOf(Color.Transparent, routeInk.copy(alpha = .04f)), center, radius), radius, center)
            drawCircle(routeInk.copy(alpha = .34f), radius, center, style = Stroke(1.dp.toPx() * radiusScale))
            val y = routeY.toPx()
            rotate(-10f + progress * 20f, Offset(size.width / 2, y)) {
                drawLine(Brush.horizontalGradient(listOf(Color.Transparent, routeInk.copy(alpha = .18f), routeInk.copy(alpha = .48f), routeInk.copy(alpha = .18f), Color.Transparent)), Offset(mapX(.1f).toPx(), y), Offset(mapX(.9f).toPx(), y), 4.dp.toPx() * mapScale)
            }
        }
        listOf("user-round" to (.14f + progress * .22f), "map-pin" to (.86f - progress * .22f)).forEach { (icon, left) ->
            Surface(Modifier.offset(x = mapX(left) - 23.dp * mapScale, y = routeY - 23.dp * mapScale).size(46.dp * mapScale), CircleShape,
                color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Box(contentAlignment = Alignment.Center) { TiomeLucide(icon, Modifier.size(20.dp * mapScale)) }
            }
        }
    }
}

@Composable
private fun BoxScope.OnboardingIconAt(icon: androidx.compose.ui.graphics.vector.ImageVector, alignment: Alignment, x: Dp) {
    Surface(
        modifier = Modifier.align(alignment).offset(x = x).size(42.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) { Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp)) } }
}

@Composable
private fun PhotoIntroCard(index: Int) {
    val metrics = LocalNativeOnboardingMetrics.current
    Surface(
        modifier = Modifier.widthIn(max = 330.dp).fillMaxWidth().heightIn(min = metrics.dimension(220f, 196f, 172f)),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = metrics.dimension(34f, 24f, 16f)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(tiomeLucideVector("shield-check"), null, Modifier.size(metrics.dimension(48f, 40f, 32f)))
            Spacer(Modifier.height(metrics.dimension(22f, 16f, 10f)))
            Text(tr(PHOTO_SECURITY_MESSAGES[index.coerceIn(PHOTO_SECURITY_MESSAGES.indices)]), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, lineHeight = 23.2.sp), textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 260.dp))
            Spacer(Modifier.height(metrics.dimension(24f, 16f, 12f)))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PHOTO_SECURITY_MESSAGES.indices.forEach { dot ->
                    Box(Modifier.width(if (dot == index) 32.dp else 8.dp).height(6.dp).clip(CircleShape).background(if (dot == index) MaterialTheme.colorScheme.onSurface else if (tiomeIsDark()) Color(0xFF3F3F46) else Color(0xFFD4D4D8)))
                }
            }
        }
    }
}

@Composable
private fun ProfilePhotoPicker(uri: Uri?, verified: Boolean, busy: Boolean, onClick: () -> Unit) {
    val metrics = LocalNativeOnboardingMetrics.current
    Surface(
        modifier = Modifier.size(width = metrics.photoHeight * .75f, height = metrics.photoHeight).testTag("onboarding-photo-picker").clickable(enabled = !busy, onClick = onClick),
        shape = RoundedCornerShape(34.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 1.dp,
    ) {
        Box(Modifier.fillMaxSize()) {
            if (uri != null) AsyncImage(uri, tr("Seçilen ana fotoğraf"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else {
                Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(MaterialTheme.colorScheme.onBackground.copy(alpha = .06f), Color.Transparent), center = Offset(141f, 105f), radius = 120f)))
                Surface(Modifier.align(Alignment.Center), RoundedCornerShape(26.dp),
                    color = if (tiomeIsDark()) Color(0xFF111113) else Color(0xFFFAFAFA),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .35f))) {
                    Column(Modifier.padding(horizontal = metrics.dimension(28f, 20f, 16f), vertical = metrics.dimension(24f, 20f, 16f)), horizontalAlignment = Alignment.CenterHorizontally) {
                        TiomeLucide("camera", Modifier.size(metrics.dimension(40f, 32f, 28f)))
                        Spacer(Modifier.height(metrics.dimension(12f, 10f, 8f)))
                        Text(tr("Fotoğraf Seç"), style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp))
                    }
                }
            }
            if (busy) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = .76f)), contentAlignment = Alignment.Center) { FlameLoader(34.dp) }
            if (verified) {
                Surface(Modifier.align(Alignment.BottomStart).padding(12.dp), CircleShape, MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                    Row(Modifier.padding(horizontal = 11.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(tiomeLucideVector("circle-check"), null, Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("AI", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun SavingProfileOverlay() {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = .88f)), contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier.padding(28.dp).fillMaxWidth().widthIn(max = 320.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) { Box(contentAlignment = Alignment.Center) { FlameLoader(24.dp) } }
                Spacer(Modifier.height(16.dp))
                Text(tr("Profil kaydediliyor"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(tr("Bilgilerin güvenli şekilde hazırlanıyor. Lütfen ekranda kal."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun StatusPanel(text: String, positive: Boolean, action: (() -> Unit)? = null) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (positive) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error.copy(alpha = .4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr(text), textAlign = TextAlign.Center, color = if (positive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
            if (action != null) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = action, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) { Text(tr("GPS Ayarlarını Aç")) }
            }
        }
    }
}

@Composable
private fun DateOfBirthWheel(value: String, onChange: (String) -> Unit) {
    val maximum = remember { LocalDate.now().minusYears(18) }
    val selected = remember(value) { runCatching { LocalDate.parse(value) }.getOrDefault(maximum) }
    val years = remember(maximum.year) { (maximum.year downTo maximum.year - 82).toList() }
    val months = remember { (1..12).toList() }
    val days = remember(selected.year, selected.monthValue) { (1..LocalDate.of(selected.year, selected.monthValue, 1).lengthOfMonth()).toList() }
    val language = LocalTiomeLanguage.current
    val monthNames = remember(language) { DateFormatSymbols(Locale.forLanguageTag(language)).shortMonths }

    fun emit(year: Int, month: Int, day: Int) {
        val safeDay = day.coerceAtMost(LocalDate.of(year, month, 1).lengthOfMonth())
        onChange(LocalDate.of(year, month, safeDay).toString())
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DateWheelColumn(
            label = "Gün",
            values = days,
            value = selected.dayOfMonth.coerceAtMost(days.last()),
            modifier = Modifier.weight(1f),
            onChange = { emit(selected.year, selected.monthValue, it) },
        )
        DateWheelColumn(
            label = "Ay",
            values = months,
            value = selected.monthValue,
            modifier = Modifier.weight(1f),
            format = { monthNames.getOrNull(it - 1).orEmpty().replaceFirstChar { char -> char.titlecase(Locale.forLanguageTag(language)) } },
            onChange = { emit(selected.year, it, selected.dayOfMonth) },
        )
        DateWheelColumn(
            label = "Yıl",
            values = years,
            value = selected.year,
            modifier = Modifier.weight(1f),
            onChange = { emit(it, selected.monthValue, selected.dayOfMonth) },
        )
    }
}

@Composable
private fun DateWheelColumn(
    label: String,
    values: List<Int>,
    value: Int,
    modifier: Modifier = Modifier,
    format: (Int) -> String = { it.toString() },
    onChange: (Int) -> Unit,
) {
    val metrics = LocalNativeOnboardingMetrics.current
    val halfRowPx = with(LocalDensity.current) { (metrics.wheelRowHeight / 2).roundToPx() }
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onChange)
    val initial = values.indexOf(value).coerceAtLeast(0)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = initial)
    val fling = rememberSnapFlingBehavior(state)
    LaunchedEffect(values, value) {
        val target = values.indexOf(value).coerceAtLeast(0)
        if (!state.isScrollInProgress && state.firstVisibleItemIndex != target) state.scrollToItem(target)
    }
    LaunchedEffect(state, values, halfRowPx) {
        snapshotFlow { state.isScrollInProgress }
            .distinctUntilChanged()
            .filter { !it }
            .collect {
                val index = (state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > halfRowPx) 1 else 0).coerceIn(values.indices)
                if (values[index] != currentValue) currentOnChange(values[index])
            }
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(tr(label).uppercase(tiomeUiLocale()), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 10.sp, lineHeight = 15.sp), color = Color(0xFFA3A3A3))
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(metrics.wheelHeight).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))) {
            Box(Modifier.fillMaxWidth().height(metrics.wheelRowHeight - 2.dp).align(Alignment.Center).padding(horizontal = 5.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.onBackground.copy(alpha = .05f)).border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = .3f), RoundedCornerShape(16.dp)))
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = state,
                flingBehavior = fling,
                contentPadding = PaddingValues(vertical = metrics.wheelRowHeight + 2.dp),
            ) {
                itemsIndexed(values, key = { _, item -> item }) { _, item ->
                    Box(Modifier.fillMaxWidth().height(metrics.wheelRowHeight).clickable { onChange(item) }, contentAlignment = Alignment.Center) {
                        Text(
                            format(item),
                            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                            color = if (item == value) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

private suspend fun importProfilePhotoDraft(context: Context, uid: String, source: Uri): Uri = withContext(Dispatchers.IO) {
    require(uid.isNotBlank()) { "Oturum bulunamadı. Google hesabınla tekrar giriş yap." }
    val resolver = context.contentResolver
    val declaredType = resolver.getType(source).orEmpty().lowercase(Locale.ROOT)
    require(declaredType.isBlank() || declaredType.startsWith("image/")) { "Ana profil için bir fotoğraf seçmelisin." }
    prepareNativeFacePhoto(context, uid, source)
}

@Composable
private fun OnboardingLivenessScreen(photo: Uri, onCancel: () -> Unit, onComplete: (NativeFaceReceipt) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val verifier = remember { NativeFaceVerification() }
    var consent by remember(photo) { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    var challenge by remember(photo) { mutableStateOf<NativeFaceChallenge?>(null) }
    var preparing by remember { mutableStateOf(false) }
    val samples = remember(photo) { mutableMapOf<String, ByteArray>() }
    var sequence by remember(photo) { mutableStateOf(NativeFacePoseSequence()) }
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var step by remember(photo) { mutableStateOf(0) }
    var faceVisible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var finishing by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val order = challenge?.order ?: listOf("front", "right", "left")
    val labels = order.map { when (it) { "front" -> "Düz bak"; "right" -> "Sağa bak"; else -> "Sola bak" } }
    val instructions = order.map { when (it) { "front" -> "Yüzünü çerçevenin içinde tut."; "right" -> "Başını sağa doğru çevir."; else -> "Başını sola doğru çevir." } }
    DisposableEffect(photo) { onDispose { samples.values.forEach { it.fill(0) }; samples.clear() } }
    LaunchedEffect(consent, attempt) {
        if (!consent) return@LaunchedEffect
        samples.values.forEach { it.fill(0) }; samples.clear()
        sequence = NativeFacePoseSequence(); step = 0; challenge = null; error = ""; preparing = true
        try { challenge = verifier.challenge(context, photo) }
        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (failure: Exception) { error = nativeFaceErrorLabel(failure.message.orEmpty()) }
        finally { preparing = false }
    }
    val onYaw: (Float?) -> Int? = { yaw ->
        faceVisible = yaw != null
        if (challenge == null || finishing || preparing) null else sequence.observe(yaw, SystemClock.elapsedRealtime())
    }

    val sheetColor = MaterialTheme.colorScheme.background.copy(alpha = .97f)
    val glassColor = MaterialTheme.colorScheme.background.copy(alpha = .78f)
    Surface(Modifier.fillMaxSize(), color = Color(0xFF252525)) {
        Box(Modifier.fillMaxSize()) {
            if (granted && consent && challenge != null) NativeFaceCamera(Modifier.fillMaxSize(), onYaw,
                { if (!finishing) error = it },
                { phase, bytes ->
                    val active = challenge
                    if (active == null || finishing || phase != sequence.phase) bytes.fill(0)
                    else {
                        samples[active.order[phase]]?.fill(0)
                        samples[active.order[phase]] = bytes
                        if (sequence.captured(phase)) {
                            finishing = true
                            scope.launch {
                                try { onComplete(verifier.verify(context, photo, active, samples)) }
                                catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                                catch (failure: Exception) { error = nativeFaceErrorLabel(failure.message.orEmpty()); challenge = null }
                                finally { finishing = false; samples.values.forEach { it.fill(0) }; samples.clear() }
                            }
                        } else step = sequence.phase
                    }
                })
            else if (!granted && consent) Column(Modifier.fillMaxSize().padding(28.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text(tr("Kamera izni gerekli"), color = Color.White, style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(14.dp))
                Button(onClick = { request.launch(Manifest.permission.CAMERA) }) { Text(tr("Kameraya izin verin")) }
            }
            Surface(
                modifier = Modifier.fillMaxWidth().systemBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp).height(58.dp),
                shape = RoundedCornerShape(24.dp),
                color = glassColor,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = .12f)),
            ) {
                Row(Modifier.fillMaxSize().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("tiome", color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    Text(tr("Vazgeç"), color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clickable(enabled = !finishing, onClick = onCancel).padding(vertical = 14.dp))
                }
            }
            Text(
                "${step + 1} / 3",
                color = Color.Black,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 112.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = .92f)).padding(horizontal = 11.dp, vertical = 6.dp),
            )
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 146.dp).size(width = 270.dp, height = 352.dp)
                    .border(1.5.dp, if (faceVisible) Color.White else Color.White.copy(alpha = .6f), CircleShape),
            )
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 58.dp, topEnd = 58.dp),
                color = sheetColor,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = .12f)),
            ) {
                Column(Modifier.padding(horizontal = 40.dp, vertical = 28.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(tr("YÜZ DOĞRULAMA"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Text(tr(labels[step]), style = MaterialTheme.typography.displayMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Text(tr(if (error.isNotBlank()) error else instructions[step]), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = if (error.isNotBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(24.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(3) { index ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(if (index <= step) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline))
                                Spacer(Modifier.height(9.dp))
                                Text(tr(when (order[index]) { "front" -> "Düz"; "right" -> "Sağ"; else -> "Sol" }), style = MaterialTheme.typography.labelMedium, color = if (index == step) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (consent && challenge == null && !preparing && !finishing && error.isNotBlank()) {
                        TextButton(onClick = { attempt += 1 }) { Text(tr("Tekrar dene")) }
                    }
                    Spacer(Modifier.height(26.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (error.isBlank()) FaceDotSpinner()
                        Text(
                            tr(if (finishing) "Yüz eşleşmesi kontrol ediliyor" else if (error.isNotBlank()) "Doğrulama duraklatıldı" else "Doğrulama devam ediyor"),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
    if (!consent) AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(tr("YÜZ DOĞRULAMA")) },
        text = { Text(tr("Profil fotoğrafın ve üç kamera görüntüsü yüz eşleştirmesi için Tiome sunucusunda işlenir. Kamera görüntüleri ve yüz özellikleri kaydedilmez. Profil fotoğrafın profilinde saklanır. SFace tek başına sahte video saldırılarına karşı kesin koruma sağlamaz. Devam etmeyi kabul ediyor musun?")) },
        confirmButton = { TextButton(onClick = { consent = true }) { Text(tr("Kabul Et")) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(tr("Vazgeç")) } },
    )
}

internal fun nativeFaceErrorLabel(code: String): String = when (code) {
    "username_taken" -> "Bu kullanıcı adı zaten kullanılıyor."
    "face_mismatch" -> "Profil fotoğrafındaki yüz ile kameradaki yüz eşleşmedi. Kendi fotoğrafınla tekrar dene."
    "repeat_head_movements", "three_camera_samples_required" -> "Başını iki farklı yöne çevirerek tekrar dene."
    "no_face", "multiple_faces", "face_too_small_or_invalid", "face_alignment_failed", "invalid_photo", "photo_too_large" -> "Net bir fotoğraf seç ve kadrajda yalnızca sen ol."
    "photo_changed", "verification_expired", "verification_required", "verification_already_used" -> "Yüz doğrulamasını yeniden başlat."
    "try_later" -> "Çok fazla deneme. Bir süre sonra tekrar dene."
    "sign_in" -> "Yeniden giriş yap"
    else -> "Yüz doğrulama servisine ulaşılamadı. Bağlantını kontrol edip tekrar dene."
}

@Composable
private fun FaceDotSpinner() {
    val transition = rememberInfiniteTransition(label = "face-spinner")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1_400, easing = androidx.compose.animation.core.LinearEasing), RepeatMode.Restart),
        label = "face-spinner-rotation",
    )
    Box(Modifier.size(24.dp).graphicsLayer(rotationZ = rotation)) {
        repeat(10) { index ->
            Box(
                Modifier.align(Alignment.TopCenter).graphicsLayer {
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 4f)
                    rotationZ = index * 36f
                }.size(3.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onBackground.copy(alpha = .2f + index * .08f)),
            )
        }
    }
}

internal fun normalizeOnboardingUsername(value: String): String = value
    .trimStart('@')
    .lowercase(Locale.ROOT)
    .filter { it in 'a'..'z' || it.isDigit() || it == '.' || it == '_' }
    .take(10)

internal fun normalizeOnboardingDisplayName(value: String): String = value
    .replace(Regex("\\s+"), " ")
    .trim()
    .take(32)

internal fun isOnboardingUsernameSubmitEnabled(
    usernameValid: Boolean,
    displayName: String,
    checkedUsername: String,
    currentUsername: String,
    availability: NativeUsernameAvailability,
): Boolean = usernameValid && normalizeOnboardingDisplayName(displayName).length >= 2 &&
    checkedUsername == currentUsername &&
    availability in setOf(NativeUsernameAvailability.Available, NativeUsernameAvailability.Error)

private fun calculateAge(value: String): Int = runCatching {
    Period.between(LocalDate.parse(value), LocalDate.now()).years.coerceAtLeast(0)
}.getOrDefault(0)
