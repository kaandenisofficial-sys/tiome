package tiome.denismedia.com

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import tiome.denismedia.com.data.*

data class NativeSocialProfileState(val uid: String = "", val owner: String = "", val info: NativeSocialProfile? = null,
    val loading: Boolean = false, val error: String? = null)

class NativeSocialProfileController(private val scope: CoroutineScope, val posts: NativeFeedController) {
    internal var backend: NativeFeedBackend
        get() = posts.backend
        set(value) { posts.backend = value }
    private val mutable = MutableStateFlow(NativeSocialProfileState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var revision = 0
    private var polling: Job? = null
    private var refreshPending = false
    fun open(uid: String, owner: String) {
        if (uid.isBlank() || owner.isBlank()) return
        job?.cancel(); posts.reset(); revision++; refreshPending = false
        mutable.value = NativeSocialProfileState(uid = uid, owner = owner)
        refresh()
    }
    fun refresh() {
        if (mutable.value.uid.isBlank()) return
        if (job?.isActive == true) { refreshPending = true; return }
        val snapshot = mutable.value; val token = revision
        mutable.value = snapshot.copy(loading = true, error = null)
        job = scope.launch {
            try {
                val info = withTimeout(15_000L) { backend.socialProfile(snapshot.uid, snapshot.owner) }
                if (token == revision) {
                    mutable.value = mutable.value.copy(info = info, error = null)
                    if (info.locked) posts.reset() else posts.activateProfile(snapshot.uid, snapshot.owner)
                }
            } catch (cancelled: CancellationException) { if (cancelled !is TimeoutCancellationException) throw cancelled
                if (token == revision) mutable.value = mutable.value.copy(error = "Profile could not be loaded") }
            catch (error: Exception) { if (token == revision) mutable.value = mutable.value.copy(error = error.message ?: "Profile could not be loaded") }
            finally {
                if (token == revision) {
                    mutable.value = mutable.value.copy(loading = false)
                    if (refreshPending) { refreshPending = false; job = null; refresh() }
                }
            }
        }
    }
    fun setVisible(visible: Boolean) {
        polling?.cancel(); posts.setVisible(visible)
        if (visible) polling = scope.launch { while (isActive) { delay(30_000); refresh() } }
    }
    fun reset() { polling?.cancel(); job?.cancel(); posts.reset(); revision++; refreshPending = false; mutable.value = NativeSocialProfileState() }
}
