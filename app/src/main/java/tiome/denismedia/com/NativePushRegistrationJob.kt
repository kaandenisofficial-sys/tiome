package tiome.denismedia.com

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.*

/** One network-constrained retry survives normal process eviction; no polling service. */
internal object NativePushRegistrationJobs {
    const val ID = 17494
    @Synchronized fun schedule(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        if (scheduler.getPendingJob(ID) != null) return
        scheduler.schedule(JobInfo.Builder(ID, ComponentName(context, NativePushRegistrationJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency(30_000L)
            .setBackoffCriteria(10_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL).build())
    }
    fun cancel(context: Context) { context.getSystemService(JobScheduler::class.java)?.cancel(ID) }
}

class NativePushRegistrationJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var work: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        work = scope.launch {
            val result = runCatching { NativePushRegistrar.performRegistration(applicationContext) }
            withContext(Dispatchers.Main.immediate) {
                jobFinished(params, result.getOrNull() != NativePushRegistrationResult.Complete)
            }
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel(); work = null
        return FirebaseAuth.getInstance().currentUser != null
    }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
