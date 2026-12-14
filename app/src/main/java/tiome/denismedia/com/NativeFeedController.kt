package tiome.denismedia.com

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import tiome.denismedia.com.data.*
import java.util.UUID

data class NativeFeedState(
    val uid: String = "", val own: Boolean = false, val posts: List<NativeFeedPost> = emptyList(),
    val loading: Boolean = false, val loadingMore: Boolean = false, val hasMore: Boolean = false,
    val cursor: String = "", val sending: Boolean = false, val error: String? = null,
    val ownerUid: String = "", val category: String = "image", val likingIds: Set<String> = emptySet(),
)

class NativeFeedController(context: Context, private val scope: CoroutineScope, private val onlyOwn: Boolean = false) {
    internal var backend: NativeFeedBackend = NativeFeedApi(context.applicationContext)
    internal var onMutation: (NativeFeedPost, Boolean) -> Unit = { _, _ -> }
    private val cache = NativeFeedCache(context.applicationContext)
    private val mutable = MutableStateFlow(NativeFeedState(own = onlyOwn))
    val state = mutable.asStateFlow()
    private var loadJob: Job? = null
    private var pollJob: Job? = null
    private var sendJob: Job? = null
    private val likeJobs = mutableMapOf<String, Job>()
    private var revision = 0
    private var draftId = ""
    private var draftUri = ""
    private var draftUpload: NativeFeedUpload? = null
    var lastPublishedPost: NativeFeedPost? = null
        private set

    fun activate(uid: String) {
        if (uid.isBlank()) return
        if (mutable.value.uid != uid) { reset(); mutable.value = NativeFeedState(uid = uid, own = onlyOwn) }
        refresh()
    }
    fun activateProfile(uid: String, owner: String) {
        if (uid.isBlank() || owner.isBlank()) return
        if (mutable.value.uid != uid || mutable.value.ownerUid != owner) {
            reset(); mutable.value = NativeFeedState(uid = uid, own = owner == uid, ownerUid = owner)
        }
        refresh()
    }
    fun setCategory(type: String) {
        val category = nativeProfilePostType(type)
        if (mutable.value.ownerUid.isBlank() || mutable.value.category == category) return
        loadJob?.cancel(); revision++
        mutable.value = mutable.value.copy(category = category, posts = emptyList(), cursor = "", hasMore = false, loadingMore = false, error = null)
        refresh()
    }
    private suspend fun page(snapshot: NativeFeedState, cursor: String = ""): NativeFeedPage =
        if (snapshot.ownerUid.isNotBlank()) backend.listOwner(snapshot.uid, snapshot.ownerUid, snapshot.category, cursor)
        else backend.list(snapshot.uid, snapshot.own, cursor)
    fun setOwn(own: Boolean) {
        if (onlyOwn && !own) return
        if (mutable.value.own == own || mutable.value.sending) return
        loadJob?.cancel(); revision++
        mutable.value = mutable.value.copy(own = own, posts = emptyList(), cursor = "", hasMore = false, error = null)
        refresh()
    }
    fun refresh(quiet: Boolean = false) {
        if (loadJob?.isActive == true || mutable.value.uid.isBlank()) return
        val snapshot = mutable.value; val token = ++revision
        mutable.value = snapshot.copy(loading = !quiet, error = if (quiet) snapshot.error else null)
        loadJob = scope.launch {
            try {
                if (snapshot.posts.isEmpty() && snapshot.ownerUid.isBlank()) { val cached = cache.read(snapshot.uid, snapshot.own); if (token == revision) mutable.value = mutable.value.copy(posts = cached) }
                val page = page(snapshot)
                if (token == revision) {
                    // Keep already-loaded older pages; refresh only the bounded head.
                    val headBoundary = page.posts.lastOrNull()?.createdAt ?: Long.MAX_VALUE
                    val older = if (snapshot.cursor.isNotBlank()) mutable.value.posts.filter { it.createdAt < headBoundary } else emptyList()
                    val rows = mergeNativeFeedPosts(older, page.posts)
                    mutable.value = mutable.value.copy(posts = rows, cursor = if (older.isNotEmpty()) snapshot.cursor else page.nextCursor, hasMore = if (older.isNotEmpty()) snapshot.hasMore else page.hasMore, error = null)
                    if (snapshot.ownerUid.isBlank()) cache.write(snapshot.uid, snapshot.own, rows)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { if (token == revision && !quiet) mutable.value = mutable.value.copy(error = error.message ?: "Feed could not be loaded. Please try again.") }
            finally { if (token == revision) mutable.value = mutable.value.copy(loading = false, loadingMore = false) }
        }
    }
    fun loadMore() {
        val snapshot = mutable.value
        if (!snapshot.hasMore || snapshot.cursor.isBlank() || loadJob?.isActive == true) return
        val token = ++revision
        mutable.value = snapshot.copy(loadingMore = true)
        loadJob = scope.launch {
            try {
                val page = page(snapshot, snapshot.cursor)
                if (token == revision) { val rows = mergeNativeFeedPosts(mutable.value.posts, page.posts); mutable.value = mutable.value.copy(posts = rows, cursor = page.nextCursor, hasMore = page.hasMore); if (snapshot.ownerUid.isBlank()) cache.write(snapshot.uid, snapshot.own, rows) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { if (token == revision) mutable.value = mutable.value.copy(error = error.message ?: "Feed could not be loaded. Please try again.") }
            finally { if (token == revision) mutable.value = mutable.value.copy(loadingMore = false) }
        }
    }
    fun setVisible(visible: Boolean) {
        pollJob?.cancel()
        if (visible) pollJob = scope.launch { while (isActive) { delay(30_000); refresh(quiet = true) } }
    }
    fun reset() {
        likeJobs.values.forEach { it.cancel() }; likeJobs.clear()
        loadJob?.cancel(); pollJob?.cancel(); sendJob?.cancel(); revision++
        draftId = ""; draftUri = ""; draftUpload = null; lastPublishedPost = null; mutable.value = NativeFeedState(own = onlyOwn)
    }
    /** Each profile owns its paging/scroll state; committed edits update both lists. */
    internal fun syncMutation(post: NativeFeedPost, deleted: Boolean) {
        val snapshot = mutable.value
        if (snapshot.uid.isBlank() || (snapshot.ownerUid.isNotBlank() && post.ownerUid != snapshot.ownerUid) ||
            (snapshot.ownerUid.isBlank() && snapshot.own && post.ownerUid != snapshot.uid)) return
        loadJob?.cancel(); revision++
        val rows = if (deleted) snapshot.posts.filterNot { it.id == post.id }
            else if (snapshot.ownerUid.isNotBlank() && post.type != snapshot.category) snapshot.posts.filterNot { it.id == post.id }
            else mergeNativeFeedPosts(snapshot.posts, listOf(post))
        mutable.value = snapshot.copy(posts = rows, loading = false, loadingMore = false)
        if (snapshot.ownerUid.isBlank()) scope.launch { cache.write(snapshot.uid, snapshot.own, rows) }
    }
    fun toggleLike(post: NativeFeedPost) {
        val snapshot = mutable.value; val uid = snapshot.uid
        if (uid.isBlank() || post.id in snapshot.likingIds) return
        val wanted = !post.liked
        val preview = post.copy(liked = wanted, likeCount = nativePostLikeCount(post.likeCount, post.liked, wanted))
        mutable.value = snapshot.copy(posts = snapshot.posts.map { if (it.id == post.id) preview else it }, likingIds = snapshot.likingIds + post.id)
        likeJobs[post.id] = scope.launch {
            try {
                val updated = backend.setPostLike(uid, post.id, wanted)
                if (mutable.value.uid == uid) { syncMutation(updated, false); onMutation(updated, false) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (mutable.value.uid == uid) mutable.value = mutable.value.copy(posts = mutable.value.posts.map {
                    if (it.id == post.id) it.copy(liked = post.liked, likeCount = post.likeCount) else it
                }, error = error.message ?: "Could not like post")
            } finally {
                likeJobs.remove(post.id)
                if (mutable.value.uid == uid) mutable.value = mutable.value.copy(likingIds = mutable.value.likingIds - post.id)
            }
        }
    }
    fun discardDraft() {
        val uid = mutable.value.uid; val upload = draftUpload
        draftId = ""; draftUri = ""; draftUpload = null
        if (uid.isNotBlank() && upload != null) scope.launch { runCatching { backend.discardUpload(uid, upload.id) } }
    }
    fun publish(text: String, previous: NativeFeedPost?, attachment: Uri?, voice: Boolean, removedMedia: Boolean, onDone: () -> Unit) {
        val uid = mutable.value.uid
        if (uid.isBlank() || mutable.value.sending) return
        if (draftId.isBlank()) draftId = previous?.id ?: "${uid}_${UUID.randomUUID()}"
        val id = draftId
        mutable.value = mutable.value.copy(sending = true, error = null)
        sendJob = scope.launch {
            try {
                if (attachment != null && (draftUpload == null || draftUri != attachment.toString())) {
                    draftUpload?.let { runCatching { backend.discardUpload(uid, it.id) } }
                    draftUpload = backend.upload(uid, attachment, voice); draftUri = attachment.toString()
                }
                val uploadId = if (attachment != null) draftUpload?.id else if (removedMedia) "" else null
                val post = backend.publish(uid, id, text.trim(), uploadId, previous)
                if (mutable.value.uid == uid) {
                    lastPublishedPost = post; syncMutation(post, false); onMutation(post, false)
                    draftId = ""; draftUri = ""; draftUpload = null; onDone()
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { if (mutable.value.uid == uid) mutable.value = mutable.value.copy(error = error.message ?: "Post could not be shared") }
            finally { if (mutable.value.uid == uid) mutable.value = mutable.value.copy(sending = false) }
        }
    }
    fun delete(post: NativeFeedPost, onDone: () -> Unit) {
        val uid = mutable.value.uid
        if (uid != post.ownerUid || mutable.value.sending) return
        mutable.value = mutable.value.copy(sending = true, error = null)
        sendJob = scope.launch {
            try { backend.delete(uid, post); if (mutable.value.uid == uid) { syncMutation(post, true); onMutation(post, true); onDone() } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { if (mutable.value.uid == uid) mutable.value = mutable.value.copy(error = error.message ?: "Post could not be deleted") }
            finally { if (mutable.value.uid == uid) mutable.value = mutable.value.copy(sending = false) }
        }
    }
}
