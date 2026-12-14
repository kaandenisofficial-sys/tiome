package tiome.denismedia.com.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import tiome.denismedia.com.data.NativeDownloadedMedia

/** A playing video/voice never changes its source mid-play when its download finishes. */
@Composable
internal fun rememberNativeDownloadedUrl(owner: String, url: String, mime: String, gallery: Boolean, enabled: Boolean = true, expiresAt: Long = 0L, switchWhenReady: Boolean = true): String {
    val context = LocalContext.current
    val archive = remember(context) { NativeDownloadedMedia.get(context) }
    var resolved by remember(owner, url, mime) { mutableStateOf(if (enabled) archive.cachedFile(owner, url, mime)?.let { Uri.fromFile(it).toString() } ?: url else url) }
    var legacyPermission by remember { mutableStateOf(Build.VERSION.SDK_INT >= 29 || ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { legacyPermission = it }
    LaunchedEffect(owner, url, enabled, gallery, legacyPermission, expiresAt) {
        if (!enabled || owner.isBlank() || !url.startsWith("http")) return@LaunchedEffect
        if (gallery && Build.VERSION.SDK_INT < 29 && !legacyPermission) {
            val settings = context.getSharedPreferences("tiome-download-settings", android.content.Context.MODE_PRIVATE)
            if (!settings.getBoolean("legacy-gallery-asked", false)) {
                settings.edit().putBoolean("legacy-gallery-asked", true).apply()
                permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
        runCatching { archive.ensureFile(owner, url, mime, gallery, expiresAt) }
            .onSuccess { if (switchWhenReady) resolved = Uri.fromFile(it).toString() }
    }
    return resolved
}
