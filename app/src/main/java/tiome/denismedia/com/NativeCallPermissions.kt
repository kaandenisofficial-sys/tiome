package tiome.denismedia.com

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

object NativeCallPermissions {
    fun openSettings(context: Context) {
        val action = when {
            !NotificationManagerCompat.from(context).areNotificationsEnabled() -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
            Build.VERSION.SDK_INT >= 34 && !NativeNotificationCenter.canShowFullScreen(context) -> Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT
            else -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        else intent.data = Uri.parse("package:${context.packageName}")
        runCatching { context.startActivity(intent) }.onFailure {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
