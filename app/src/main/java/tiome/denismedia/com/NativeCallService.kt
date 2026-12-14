package tiome.denismedia.com

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout

/** Starts only after a visible user call action, never opens camera/mic on an incoming push. */
class NativeCallService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) { stopSelf(); return START_NOT_STICKY }
        try {
            val video = intent.getStringExtra("type") == "video"
            val types = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                (if (video) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0) else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(this, intent.getStringExtra("name").orEmpty()), types)
            running = true
            ready?.complete(Unit)
        } catch (failure: Exception) {
            ready?.completeExceptionally(failure)
            stopSelf()
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        running = false
        ready?.cancel()
        ready = null
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 0x7104
        @Volatile private var running = false
        private var ready: CompletableDeferred<Unit>? = null
        suspend fun ensureStarted(context: Context, state: NativeCallUiState) {
            if (running) return
            val request = CompletableDeferred<Unit>()
            ready = request
            ContextCompat.startForegroundService(context, Intent(context, NativeCallService::class.java)
                .putExtra("type", state.type).putExtra("name", state.peerName))
            withTimeout(3_000L) { request.await() }
        }
        fun update(context: Context, state: NativeCallUiState) {
            if (!running) return
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                    android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
            try {
                androidx.core.app.NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification(context, state.peerName))
            } catch (_: SecurityException) { /* Permission can be revoked between checking and posting. */ }
        }
        fun stop(context: Context) { context.stopService(Intent(context, NativeCallService::class.java)) }
        private fun notification(context: Context, name: String): Notification {
            NativeNotificationCenter.ensureChannels(context)
            val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val open = android.app.PendingIntent.getActivity(context, NOTIFICATION_ID, intent,
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
            return NotificationCompat.Builder(context, NativeNotificationCenter.ACTIVE_CALL_CHANNEL)
                .setSmallIcon(tiome.denismedia.com.R.mipmap.ic_launcher).setContentTitle(name.ifBlank { "Tiome" })
                .setContentText("Tiome • ${NativeCallLabels.ongoing(context)}").setCategory(NotificationCompat.CATEGORY_CALL)
                .setOngoing(true).setSilent(true).setContentIntent(open).build()
        }
    }
}
