package tiome.denismedia.com

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import tiome.denismedia.com.ui.TiomeLanguageProvider
import tiome.denismedia.com.ui.TiomeLucide
import tiome.denismedia.com.ui.tr
import tiome.denismedia.com.ui.theme.TiomeNativeTheme

private data class IncomingCallInfo(val id: String, val name: String, val photo: String, val type: String, val expiresAt: Long)

/** Notification-launched screen: no bootstrap/splash wait and no microphone before answering. */
class NativeIncomingCallActivity : ComponentActivity() {
    private val info = MutableStateFlow<IncomingCallInfo?>(null)
    private var expiry: Job? = null
    private var watching: (() -> Unit)? = null
    private var answerOnVisible = false
    private val answering = MutableStateFlow(false)
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val call = info.value ?: return@registerForActivityResult
        if (hasPermissions(call)) answer(call) else error.value = "Kamera/Mikrofon cihaz erişimi reddedildi veya hata oluştu."
    }
    private val error = MutableStateFlow("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        enableEdgeToEdge()
        bind(intent)
        setContent {
            val call by info.collectAsState()
            val problem by error.collectAsState()
            val isAnswering by answering.collectAsState()
            val tag = NativeAppPreferences(this).languageTag()
            androidx.activity.compose.BackHandler {
                call?.let { NativeCallActionReceiver.decline(this@NativeIncomingCallActivity, it.id) }
                finish()
            }
            TiomeLanguageProvider(tag) {
                TiomeNativeTheme(NativeThemeMode.Dark) {
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF090909), Color(0xFF181818))))) {
                        Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (!call?.photo.isNullOrBlank()) AsyncImage(call?.photo, null, Modifier.size(144.dp).clip(CircleShape))
                            else Box(Modifier.size(144.dp).background(Color(0xFF242424), CircleShape), contentAlignment = Alignment.Center) {
                                Text(call?.name?.take(1).orEmpty(), color = Color.White, style = MaterialTheme.typography.headlineLarge)
                            }
                            Spacer(Modifier.height(32.dp))
                            Text(call?.name.orEmpty(), color = Color.White, style = MaterialTheme.typography.titleLarge.copy(fontSize = 36.sp, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            Text(tr(if (call?.type == "video") "Görüntülü Arama" else "Sesli Arama"), color = Color.White.copy(alpha = .7f))
                            if (isAnswering) {
                                Spacer(Modifier.height(20.dp))
                                tiome.denismedia.com.ui.FlameLoader(24.dp, Color.White)
                                Text(tr("Arama bağlanıyor..."), color = Color.White)
                            }
                            if (problem.isNotBlank()) Text(tr(problem), color = Color.White, modifier = Modifier.padding(top = 20.dp), textAlign = TextAlign.Center)
                        }
                        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().fillMaxWidth().padding(40.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(onClick = { call?.let { NativeCallActionReceiver.decline(this@NativeIncomingCallActivity, it.id) }; finish() }, modifier = Modifier.size(64.dp).background(Color(0xFF525252), CircleShape)) {
                                    TiomeLucide("phone-off", Modifier.size(30.dp), Color.White, description = tr("Reddet"))
                                }
                                Spacer(Modifier.height(8.dp)); Text(tr("Reddet"), color = Color.White)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(enabled = !isAnswering, onClick = { call?.let { if (hasPermissions(it)) answer(it) else permissions.launch(if (it.type == "video") arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA) else arrayOf(Manifest.permission.RECORD_AUDIO)) } }, modifier = Modifier.size(64.dp).background(Color.White, CircleShape)) {
                                    TiomeLucide("phone", Modifier.size(30.dp), Color.Black, description = tr("Kabul Et"))
                                }
                                Spacer(Modifier.height(8.dp)); Text(tr("Kabul Et"), color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); bind(intent) }
    override fun onPostResume() {
        super.onPostResume()
        if (answerOnVisible) {
            answerOnVisible = false
            info.value?.let { call -> if (hasPermissions(call)) answer(call) else permissions.launch(
                if (call.type == "video") arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA) else arrayOf(Manifest.permission.RECORD_AUDIO)) }
        }
    }
    private fun bind(intent: Intent) {
        val id = intent.getStringExtra("callId").orEmpty()
        if (id.isBlank() || id.length > 180 || id.any { it in ".#$[]/" }) { finish(); return }
        val expires = intent.getLongExtra("expiresAt", System.currentTimeMillis() + 30_000L)
        if (expires <= System.currentTimeMillis()) { NativeNotificationCenter.dismissCall(this, id); finish(); return }
        info.value = IncomingCallInfo(id, intent.getStringExtra("senderName").orEmpty().ifBlank { "Tiome" },
            intent.getStringExtra("senderPhoto").orEmpty(), intent.getStringExtra("callType").orEmpty().ifBlank { "voice" }, expires)
        answerOnVisible = intent.getBooleanExtra("answerFromNotification", false)
        expiry?.cancel(); watching?.invoke()
        expiry = lifecycleScope.launch {
            delay((expires - System.currentTimeMillis()).coerceAtLeast(0L))
            if (!answering.value) { NativeNotificationCenter.dismissCall(this@NativeIncomingCallActivity, id); finish() }
        }
        if (FirebaseAuth.getInstance().currentUser != null) {
            val ref = FirebaseDatabase.getInstance().getReference("liveCalls/$id")
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (snapshot.exists() && snapshot.child("status").value?.toString() != "ringing" && !answering.value) { NativeNotificationCenter.dismissCall(this@NativeIncomingCallActivity, id); finish() }
                }
                override fun onCancelled(error: DatabaseError) = Unit
            }
            ref.addValueEventListener(listener); watching = { ref.removeEventListener(listener) }
        }
    }
    private fun hasPermissions(call: IncomingCallInfo) = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
        (call.type != "video" || ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    private fun answer(call: IncomingCallInfo) {
        if (answering.value) return
        if (call.expiresAt <= System.currentTimeMillis()) { finish(); return }
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) { error.value = "Arama için giriş yapmalısın."; return }
        answering.value = true
        error.value = ""
        lifecycleScope.launch {
            runCatching { NativeCallSession.answerIncoming(this@NativeIncomingCallActivity, call.id, uid).await() }
                .onSuccess {
                    NativeNotificationCenter.dismissCall(this@NativeIncomingCallActivity, call.id)
                    startActivity(Intent(this@NativeIncomingCallActivity, MainActivity::class.java).setAction(NativeNotificationCenter.ACTION_ANSWER_CALL)
                        .putExtra("callAnswerNonce", NativeCallAnswerGate.issue(call.id))
                        .putExtra("callId", call.id).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                    finish()
                }.onFailure { error.value = it.message ?: "Arama başlatılamadı." }
            answering.value = false
        }
    }
    override fun onDestroy() { watching?.invoke(); expiry?.cancel(); super.onDestroy() }
}

object NativeCallLabels {
    fun text(context: Context, value: String) = NativeI18n.text(context, NativeAppPreferences(context).languageTag(), value)
    fun ongoing(context: Context) = text(context, "Görüşme devam ediyor")
}
