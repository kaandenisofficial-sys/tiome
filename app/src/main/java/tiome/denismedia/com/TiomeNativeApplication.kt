package tiome.denismedia.com

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.auth.FirebaseAuth
import java.io.File

/** Shared image cache keeps stable profile photos from reloading across screens. */
class TiomeNativeApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(NativeAppVisibility)
        NativeNotificationCenter.ensureChannels(this)
        runCatching {
            FirebaseDatabase.getInstance().setPersistenceCacheSizeBytes(10L * 1024L * 1024L)
            FirebaseDatabase.getInstance().setPersistenceEnabled(true)
        }
        registerActivityLifecycleCallbacks(NativePresenceLifecycle())
        // Calls belong to the signed-in application session, not a particular page
        // or the completion of the HTTP profile bootstrap.
        FirebaseAuth.getInstance().addAuthStateListener { auth ->
            val controller = NativeCallSession.controller(this)
            auth.currentUser?.uid?.let {
                controller.listenIncoming(it)
                NativePushRegistrar.registerCurrentUser(this)
            } ?: run {
                controller.reset()
                NativePushRegistrationJobs.cancel(this)
            }
        }
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.22)
                .strongReferencesEnabled(true)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(File(cacheDir, "tiome-profile-images"))
                .maxSizeBytes(96L * 1024L * 1024L)
                .build()
        }
        .crossfade(false)
        .build()
}
