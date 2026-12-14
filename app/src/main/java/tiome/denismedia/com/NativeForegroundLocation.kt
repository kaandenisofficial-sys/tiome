package tiome.denismedia.com

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import tiome.denismedia.com.data.NativeLocation

/** Foreground-only location. No background permission or background worker is used. */
object NativeForegroundLocation {
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun read(context: Context): NativeLocation? {
        if (!hasPermission(context)) return null
        val client = LocationServices.getFusedLocationProviderClient(context.applicationContext)
        val cancellation = CancellationTokenSource()
        try {
            val request = CurrentLocationRequest.Builder().setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                .setMaxUpdateAgeMillis(0L).setDurationMillis(15_000L).build()
            val current = withTimeoutOrNull(18_000L) { client.getCurrentLocation(request, cancellation.token).await() }
            return current?.takeIf { point ->
                point.latitude.isFinite() && point.longitude.isFinite() && point.latitude in -90.0..90.0 && point.longitude in -180.0..180.0 &&
                    (SystemClock.elapsedRealtimeNanos() - point.elapsedRealtimeNanos) in 0L..20_000_000_000L
            }?.let { NativeLocation(it.latitude, it.longitude, if (it.hasAccuracy()) it.accuracy.toDouble() else null, it.time) }
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { return null }
        finally { cancellation.cancel() }
    }
}
