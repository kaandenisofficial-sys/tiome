package tiome.denismedia.com

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.firebase.auth.FirebaseAuth
import tiome.denismedia.com.ui.TiomeNativeApp

class MainActivity : ComponentActivity() {
    private val viewModel: NativeAppViewModel by viewModels()
    private var callLockDeadline: Job? = null
    private val callPip by lazy { NativeCallPipController(this) }

    private val googleSignIn = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data: Intent? = result.data
        val task = GoogleSignIn.getSignedInAccountFromIntent(data)
        runCatching { task.getResult(Exception::class.java) }
            .onSuccess { account -> viewModel.signInWithGoogleIdToken(account.idToken.orEmpty()) }
            .onFailure { viewModel.signInWithGoogleIdToken("") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        hideSystemBars()
        setContent {
            TiomeNativeApp(
                viewModel = viewModel,
                onGoogleSignIn = ::startGoogleSignIn,
            )
        }
        routeNotificationIntent(intent)
        lifecycleScope.launch {
            var sawCall = false
            NativeCallSession.state.collect { call ->
                callPip.update(call)
                if (call != null) sawCall = true
                else if (sawCall) applyCallLockScreen(false)
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        if (android.os.Build.VERSION.SDK_INT >= 26 && !isInPictureInPictureMode) viewModel.setCallPictureInPicture(false)
        NativePushRegistrar.registerCurrentUser(applicationContext)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        callPip.onUserLeaveHint()
    }

    override fun onPictureInPictureModeChanged(inPip: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(inPip, newConfig)
        viewModel.setCallPictureInPicture(inPip)
    }

    override fun onPictureInPictureUiStateChanged(state: android.app.PictureInPictureUiState) {
        super.onPictureInPictureUiStateChanged(state)
        if (android.os.Build.VERSION.SDK_INT >= 35 && state.isTransitioningToPip) viewModel.setCallPictureInPicture(true)
    }

    override fun onStop() {
        if (!isChangingConfigurations) viewModel.onQuickVideoPageBackground()
        super.onStop()
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        routeNotificationIntent(intent)
    }

    private fun startGoogleSignIn() {
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        googleSignIn.launch(GoogleSignIn.getClient(this, options).signInIntent)
    }

    private fun routeNotificationIntent(intent: Intent?) {
        if (NativeCallSession.state.value != null) viewModel.restoreCall()
        callLockDeadline?.cancel()
        val trustedAnswer = intent?.action == NativeNotificationCenter.ACTION_ANSWER_CALL && NativeCallAnswerGate.consume(
            intent.getStringExtra("callId").orEmpty(), intent.getStringExtra("callAnswerNonce").orEmpty())
        if (trustedAnswer) {
            applyCallLockScreen(true)
            callLockDeadline = lifecycleScope.launch {
                delay(30_000L)
                if (NativeCallSession.state.value == null) applyCallLockScreen(false)
            }
        } else applyCallLockScreen(false)
        when (intent?.action) {
            NativeNotificationCenter.ACTION_OPEN_MESSAGE -> viewModel.openChatFromNotification(
                chatId = intent.getStringExtra("chatId").orEmpty(),
                otherUid = intent.getStringExtra("senderId").orEmpty(),
                otherName = intent.getStringExtra("senderName").orEmpty(),
                otherPhoto = intent.getStringExtra("senderPhoto").orEmpty(),
            )
            NativeNotificationCenter.ACTION_OPEN_CALL -> viewModel.openIncomingCallFromNotification(
                intent.getStringExtra("callId").orEmpty(),
            )
            NativeNotificationCenter.ACTION_ANSWER_CALL -> viewModel.openIncomingCallFromNotification(
                intent.getStringExtra("callId").orEmpty(), answer = trustedAnswer,
            )
        }
    }
    private fun applyCallLockScreen(enabled: Boolean) {
        if (android.os.Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(enabled); setTurnScreenOn(enabled) }
        else if (enabled) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
    }
}
