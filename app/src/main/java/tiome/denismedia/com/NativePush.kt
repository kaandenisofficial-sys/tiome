package tiome.denismedia.com

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.media.AudioAttributes
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.google.gson.JsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import tiome.denismedia.com.data.NativeApi
import java.util.concurrent.TimeUnit

object NativePushRegistrar {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val registrationMutex = Mutex()
    private val requestRevision = java.util.concurrent.atomic.AtomicLong()
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    fun registerCurrentUser(context: Context) {
        requestRegistration(context.applicationContext, null)
    }

    fun onNewToken(context: Context, token: String) {
        if (token.isBlank()) return
        requestRegistration(context.applicationContext, token)
    }

    private fun requestRegistration(context: Context, token: String?) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val revision = requestRevision.incrementAndGet()
        // Schedule BEFORE async token/network work, so process death cannot lose a failed attempt.
        NativePushRegistrationJobs.schedule(context)
        scope.launch {
            val result = performRegistration(context, token)
            if (result == NativePushRegistrationResult.Complete && requestRevision.get() == revision && FirebaseAuth.getInstance().currentUser?.uid == uid)
                NativePushRegistrationJobs.cancel(context)
            else if (result == NativePushRegistrationResult.Retry && FirebaseAuth.getInstance().currentUser != null)
                NativePushRegistrationJobs.schedule(context)
        }
    }

    internal suspend fun performRegistration(context: Context, newToken: String? = null): NativePushRegistrationResult = registrationMutex.withLock {
        val preferences = context.getSharedPreferences("tiome-push-registration", Context.MODE_PRIVATE)
        val auth = FirebaseAuth.getInstance()
        NativePushRegistrationFlow(
            currentUid = { auth.currentUser?.uid },
            loadToken = { withTimeout(10_000L) { FirebaseMessaging.getInstance().token.await() } },
            register = { uid, token ->
                val user = auth.currentUser
                val idToken = if (user?.uid == uid) withTimeout(8_000L) { user.getIdToken(false).await().token }.orEmpty() else ""
                if (idToken.isBlank() || auth.currentUser?.uid != uid) false else {
                    val body = JsonObject().apply {
                        addProperty("uid", uid); addProperty("token", token); addProperty("platform", "android-native")
                    }.toString().toRequestBody(JSON)
                    val request = Request.Builder().url("${NativeApi.API_BASE}/api/push/register").post(body)
                        .header("Content-Type", "application/json").header("Authorization", "Bearer $idToken").build()
                    client.newCall(request).execute().use { nativePushRegistrationAccepted(it.code, it.body?.string().orEmpty(), uid) }
                }
            },
            synchronize = { uid, token -> withTimeout(15_000L) { NativeApi().synchronizeRegisteredPushToken(uid, token) } },
            readStamp = { NativePushRegistrationStamp(preferences.getString("owner", "").orEmpty(), preferences.getString("tokenHash", "").orEmpty(), preferences.getLong("registeredAt", 0L)) },
            saveStamp = { stamp -> check(preferences.edit().putString("owner", stamp.owner).putString("tokenHash", stamp.tokenHash).putLong("registeredAt", stamp.registeredAt).commit()) },
        ).run(newToken)
    }

    private val JSON = "application/json; charset=utf-8".toMediaType()
}

class TiomeMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        NativePushRegistrar.onNewToken(applicationContext, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val user = FirebaseAuth.getInstance().currentUser
        val recipientUid = data["recipientUid"].orEmpty()
        if (recipientUid.isNotBlank() && recipientUid != user?.uid) return
        val kind = data["kind"].orEmpty()
        if (kind == "missed_call") data["callId"]?.let { NativeNotificationCenter.dismissCall(applicationContext, it) }
        if (kind == "incoming_message" || kind == "incoming_call" || kind == "missed_call" || message.notification != null) {
            NativeNotificationCenter.show(applicationContext, data + ("sentAt" to message.sentTime.toString()), message.notification?.title, message.notification?.body)
        }
    }
}

object NativeNotificationCenter {
    private const val EVENTS_CHANNEL = "tiome-events-v2"
    internal const val CALLS_CHANNEL = "tiome-calls-ringtone-v3"
    internal const val ACTIVE_CALL_CHANNEL = "tiome-active-calls-v1"

    @SuppressLint("MissingPermission")
    fun show(context: Context, data: Map<String, String>, fallbackTitle: String?, fallbackBody: String?) {
        val kind = data["kind"].orEmpty()
        val isCall = kind == "incoming_call"
        val callId = data["callId"].orEmpty()
        if (isCall && callId.isBlank()) return
        val sentAt = data["sentAt"]?.toLongOrNull()?.takeIf { it > 0L } ?: System.currentTimeMillis()
        val expiresAt = sentAt + 30_000L
        if (isCall && expiresAt <= System.currentTimeMillis()) return
        val title = data["title"].orEmpty().ifBlank {
            fallbackTitle.orEmpty().ifBlank {
                if (isCall) "Incoming Tiome call" else "New Tiome message"
            }
        }
        val body = data["body"].orEmpty().ifBlank {
            fallbackBody.orEmpty().ifBlank {
                data["text"].orEmpty().ifBlank { if (isCall) "Someone is calling you." else "You have a new message." }
            }
        }
        val id = if (isCall) callNotificationId(callId) else stableId("message:${data["messageId"] ?: data["callId"] ?: data["chatId"] ?: System.currentTimeMillis()}")
        val intent = Intent(context, if (isCall) NativeIncomingCallActivity::class.java else MainActivity::class.java).apply {
            action = if (isCall) ACTION_OPEN_CALL else ACTION_OPEN_MESSAGE
            putExtra("chatId", data["chatId"])
            putExtra("senderId", data["senderId"] ?: data["callerId"])
            putExtra("senderName", data["senderName"] ?: data["callerName"])
            putExtra("senderPhoto", data["senderPhoto"] ?: data["callerPhoto"] ?: data["imageUrl"])
            putExtra("callId", data["callId"])
            putExtra("callType", data["callType"])
            putExtra("expiresAt", expiresAt)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        if (isCall) NativeAppVisibility.presentIncoming(intent, callId)
        if (!canNotify(context)) return
        ensureChannels(context)
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, if (isCall) CALLS_CHANNEL else EVENTS_CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (isCall) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(if (isCall) NotificationCompat.CATEGORY_CALL else NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(!isCall)
            .setContentIntent(pendingIntent)
        if (isCall) {
            val answerIntent = PendingIntent.getActivity(context, stableId("answer:$callId"),
                Intent(intent).putExtra("answerFromNotification", true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val declineIntent = PendingIntent.getBroadcast(context, stableId("decline:$callId"),
                Intent(context, NativeCallActionReceiver::class.java).setAction(ACTION_DECLINE_CALL).putExtra("callId", callId),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            // Android rejects CallStyle without a foreground service or full-screen intent.
            // Do not open the microphone just to display a ringing notification.
            if (canShowFullScreen(context)) {
                builder.setStyle(NotificationCompat.CallStyle.forIncomingCall(
                    Person.Builder().setName(data["callerName"].orEmpty().ifBlank { data["senderName"].orEmpty().ifBlank { "Tiome" } }).setImportant(true).build(),
                    declineIntent, answerIntent).setIsVideo(data["callType"] == "video"))
                    .setFullScreenIntent(pendingIntent, true)
            } else {
                builder.addAction(0, NativeCallLabels.text(context, "Reddet"), declineIntent)
                    .addAction(0, NativeCallLabels.text(context, "Kabul Et"), answerIntent)
            }
            builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setTimeoutAfter((expiresAt - System.currentTimeMillis()).coerceAtLeast(1L))
                .setOnlyAlertOnce(true).setOngoing(true)
        }
        val notification = builder.build()
        if (isCall) notification.flags = notification.flags or android.app.Notification.FLAG_INSISTENT
        if (Build.VERSION.SDK_INT < 26) notification.sound = if (isCall) Settings.System.DEFAULT_RINGTONE_URI else Settings.System.DEFAULT_NOTIFICATION_URI
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
            if (isCall) NativeCallRingingWatcher.watch(context.applicationContext, callId, expiresAt)
        }
        catch (_: SecurityException) { /* User can revoke notification access while posting. */ }
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(EVENTS_CHANNEL, "Tiome notifications", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Messages and activity from Tiome"
                enableVibration(true)
                setSound(Settings.System.DEFAULT_NOTIFICATION_URI, AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            },
        )
        manager.createNotificationChannel(NotificationChannel(ACTIVE_CALL_CHANNEL, "Tiome active calls", NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null) })
        val previous = manager.getNotificationChannel("tiome-calls-ringtone-v2")
        manager.createNotificationChannel(
            NotificationChannel(CALLS_CHANNEL, "Tiome calls", previous?.importance ?: NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Incoming Tiome calls"
                enableVibration(previous?.shouldVibrate() ?: true)
                previous?.vibrationPattern?.let { vibrationPattern = it }
                // Upgrade the default beep to a ringtone, but retain deliberate silence/custom sound.
                val preserveSound = previous != null && (previous.sound == null ||
                    (Build.VERSION.SDK_INT >= 30 && previous.hasUserSetSound()))
                setSound(if (preserveSound) previous?.sound else Settings.System.DEFAULT_RINGTONE_URI,
                    if (preserveSound) previous?.audioAttributes else AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            },
        )
    }

    private fun canNotify(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    internal fun stableId(value: String): Int = nativeNotificationId(value)
    private fun callNotificationId(callId: String) = stableId("call:$callId")
    fun dismissCall(context: Context, callId: String) {
        NativeCallRingingWatcher.stop(callId)
        if (callId.isNotBlank()) NotificationManagerCompat.from(context).cancel(callNotificationId(callId))
    }
    fun canShowFullScreen(context: Context): Boolean = Build.VERSION.SDK_INT < 34 ||
        context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() == true

    const val ACTION_OPEN_MESSAGE = "tiome.denismedia.com.OPEN_MESSAGE"
    const val ACTION_OPEN_CALL = "tiome.denismedia.com.OPEN_CALL"
    const val ACTION_ANSWER_CALL = "tiome.denismedia.com.ANSWER_CALL"
    const val ACTION_DECLINE_CALL = "tiome.denismedia.com.DECLINE_CALL"
}
