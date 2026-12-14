package tiome.denismedia.com

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.content.Intent
import android.os.Handler
import android.os.Looper
import java.lang.ref.WeakReference

object NativeAppVisibility : Application.ActivityLifecycleCallbacks {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var started = 0
    private var resumed = WeakReference<Activity>(null)
    private var presentedCallId = ""
    private var presentedAt = 0L
    val visible get() = started > 0
    override fun onActivityStarted(activity: Activity) { started += 1 }
    override fun onActivityStopped(activity: Activity) { started = (started - 1).coerceAtLeast(0) }
    override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) { resumed = WeakReference(activity) }
    override fun onActivityPaused(activity: Activity) { if (resumed.get() === activity) resumed.clear() }
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) { if (resumed.get() === activity) resumed.clear() }

    /** Foreground only: a separate Activity also releases the page's camera/mic lifecycle. */
    fun presentIncoming(intent: Intent, callId: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post { presentIncoming(intent, callId) }; return }
        val activity = resumed.get() as? MainActivity ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        val now = System.currentTimeMillis()
        if (presentedCallId == callId && now - presentedAt < 30_000L) return
        runCatching { activity.startActivity(intent) }.onSuccess { presentedCallId = callId; presentedAt = now }
    }
}
