package tiome.denismedia.com

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational

/** PiP reuses the existing call engine and microphone/camera foreground service. */
class NativeCallPipController(private val activity: Activity) {
    private var call: NativeCallUiState? = null

    fun update(value: NativeCallUiState?) {
        call = value
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !supported()) return
        runCatching { activity.setPictureInPictureParams(params()) }
        if (value == null && activity.isInPictureInPictureMode) activity.finish()
    }

    fun onUserLeaveHint() {
        if (Build.VERSION.SDK_INT in 26..30 && nativeCallCanMinimize(call) && supported()) {
            runCatching { activity.enterPictureInPictureMode(params()) }
        }
    }

    private fun supported() = Build.VERSION.SDK_INT >= 26 &&
        activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    @androidx.annotation.RequiresApi(26)
    private fun params(): PictureInPictureParams {
        val decor = activity.window.decorView
        val builder = PictureInPictureParams.Builder().setAspectRatio(Rational(3, 4))
        if (decor.width > 0 && decor.height > 0) builder.setSourceRectHint(Rect(0, 0, decor.width, decor.height))
        if (Build.VERSION.SDK_INT >= 31) builder.setAutoEnterEnabled(nativeCallCanMinimize(call)).setSeamlessResizeEnabled(false)
        val current = call
        if (current != null) {
            val intent = Intent(activity, NativeCallActionReceiver::class.java)
                .setAction(ACTION_HANGUP).putExtra("callId", current.callId)
                .setData(android.net.Uri.parse("tiome-call:${android.net.Uri.encode(current.callId)}"))
            val pending = PendingIntent.getBroadcast(activity, 0x7110, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val label = NativeI18n.text(activity, "system", "Aramayı Bitir")
            builder.setActions(listOf(RemoteAction(Icon.createWithResource(activity, android.R.drawable.ic_menu_close_clear_cancel), label, label, pending)))
        }
        return builder.build()
    }

    companion object { const val ACTION_HANGUP = "tiome.denismedia.com.HANGUP_PIP_CALL" }
}
