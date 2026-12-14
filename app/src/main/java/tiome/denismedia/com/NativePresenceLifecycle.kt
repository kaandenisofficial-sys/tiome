package tiome.denismedia.com

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.google.firebase.auth.FirebaseAuth

/** Covers all native pages, including the incoming-call Activity; no transition flicker. */
internal class NativePresenceLifecycle : Application.ActivityLifecycleCallbacks {
    private val handler = Handler(Looper.getMainLooper())
    private val session = NativePresenceSession()
    private var started = 0
    private val stop = Runnable { if (started == 0) session.stop() }
    init {
        FirebaseAuth.getInstance().addAuthStateListener { auth ->
            handler.removeCallbacks(stop)
            if (started > 0 && auth.currentUser != null) session.start(auth.currentUser!!.uid) else session.stop()
        }
    }
    override fun onActivityStarted(activity: Activity) {
        started += 1; handler.removeCallbacks(stop)
        FirebaseAuth.getInstance().currentUser?.uid?.let(session::start)
    }
    override fun onActivityStopped(activity: Activity) { started = (started - 1).coerceAtLeast(0); if (started == 0) handler.postDelayed(stop, 400L) }
    override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
