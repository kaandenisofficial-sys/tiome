package tiome.denismedia.com

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import tiome.denismedia.com.data.NativeApi
import tiome.denismedia.com.data.NativeAccountRealtime
import tiome.denismedia.com.data.NativeRealtimeStories
import tiome.denismedia.com.data.NativeRealtimeStoryViewers
import tiome.denismedia.com.data.mergeNativeStories
import tiome.denismedia.com.data.mergeNativeStoryViewers
import tiome.denismedia.com.data.NativeInteractions
import tiome.denismedia.com.data.mergeNativeAccountProfile
import tiome.denismedia.com.data.NativeApiException
import tiome.denismedia.com.data.NativeDailyFeature
import tiome.denismedia.com.data.NativeDailyUsage
import tiome.denismedia.com.data.NativeDailyLimitException
import tiome.denismedia.com.data.NativeChatMessage
import tiome.denismedia.com.data.NativeChatSummary
import tiome.denismedia.com.data.mergeNativeMessages
import tiome.denismedia.com.data.nativeChatSummaries
import tiome.denismedia.com.data.NATIVE_CHAT_PAGE_SIZE
import tiome.denismedia.com.data.NativeBlock
import tiome.denismedia.com.data.NativeDiscoveryBatch
import tiome.denismedia.com.data.NativeLocation
import tiome.denismedia.com.data.NativeMediaStore
import tiome.denismedia.com.data.NativeProfile
import tiome.denismedia.com.data.NativeQuickVideoAssignment
import tiome.denismedia.com.data.NativeQuickVideoBackend
import tiome.denismedia.com.data.nativeQuickVideoSeconds
import tiome.denismedia.com.data.nativeQuickVideoDuration
import tiome.denismedia.com.data.NativeRealtimeChat
import tiome.denismedia.com.data.NativeStory
import tiome.denismedia.com.data.NativeContentRef
import tiome.denismedia.com.data.NativeFeedPost
import tiome.denismedia.com.data.fromJson
import tiome.denismedia.com.data.NativeStoryViewers
import tiome.denismedia.com.data.newNativeId
import tiome.denismedia.com.data.nativeSameGps
import tiome.denismedia.com.data.nativeValidGps
import tiome.denismedia.com.data.nativeDiscoveryFingerprint
import tiome.denismedia.com.data.nativeDiscoveryCardAllowed
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Date
import java.io.File

enum class NativeRoot {
    Splash,
    Login,
    ProfileRecovery,
    Onboarding,
    Home,
}

enum class NativeTab {
    Discover,
    Feed,
    Chats,
    Video,
    Settings,
}

enum class NativeOverlay {
    None,
    Chat,
    Premium,
    PremiumCenter,
    ProfileEditor,
    FaceVerification,
    StoryComposer,
    StoryViewer,
    StoryViewers,
    DiscoveryFilters,
    ProfilePreview,
    BlockedAccounts,
    Policies,
    SharedPost,
    OwnPosts,
    TranslationSettings,
    PostComposer,
}

enum class NativeThemeMode {
    System,
    Light,
    Dark,
}

enum class NativeUsernameAvailability {
    Idle,
    Checking,
    Available,
    Taken,
    Invalid,
    Error,
}

data class NativeSession(
    val uid: String,
    val email: String,
    val displayName: String,
)

data class NativeAppState(
    val root: NativeRoot = NativeRoot.Splash,
    val session: NativeSession? = null,
    val profile: NativeProfile? = null,
    val tab: NativeTab = NativeTab.Discover,
    val overlay: NativeOverlay = NativeOverlay.None,
    val selectedChat: NativeChatSummary? = null,
    val selectedStory: NativeStory? = null,
    val selectedStoryViewers: NativeStoryViewers? = null,
    val storySocialLoading: Boolean = false,
    val storyLikeBusy: Boolean = false,
    val storyHighlightBusy: Boolean = false,
    val storyGateLoading: Boolean = false,
    val highlightStories: List<NativeStory> = emptyList(),
    val selectedProfile: NativeProfile? = null,
    val discovery: List<NativeProfile> = emptyList(),
    val discoveryExhaustedFor: String? = null,
    val worldwidePromptDismissedFor: String? = null,
    val stories: List<NativeStory> = emptyList(),
    val viewedStoryIds: Set<String> = emptySet(),
    val chats: List<NativeChatSummary> = emptyList(),
    val hiddenChatUserIds: Set<String> = emptySet(),
    val likedYou: List<NativeProfile> = emptyList(),
    val matches: List<NativeProfile> = emptyList(),
    val likedProfiles: List<NativeProfile> = emptyList(),
    val passedProfiles: List<NativeProfile> = emptyList(),
    val lastPassedProfile: NativeProfile? = null,
    val blockedUsers: List<NativeBlock> = emptyList(),
    val messages: List<NativeChatMessage> = emptyList(),
    val dissolvingMessages: Map<String, NativeChatMessage> = emptyMap(),
    val hasMoreMessages: Boolean = false,
    val visibleMessageLimit: Int = NATIVE_CHAT_PAGE_SIZE,
    val isLoadingOlderMessages: Boolean = false,
    val usernameSearch: List<NativeProfile> = emptyList(),
    val newMatchProfile: NativeProfile? = null,
    val usernameAvailability: NativeUsernameAvailability = NativeUsernameAvailability.Idle,
    val usernameAvailabilityFor: String = "",
    val quickVideoSearching: Boolean = false,
    val quickVideoAssignment: NativeQuickVideoAssignment? = null,
    val quickVideoSecondsRemaining: Int = 120,
    val quickVideoSwitching: Boolean = false,
    val quickVideoLikeSending: Boolean = false,
    val activeCall: NativeCallUiState? = null,
    val callMinimized: Boolean = false,
    val callInPictureInPicture: Boolean = false,
    val otherUserTyping: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isSending: Boolean = false,
    val discoverySettingsSaving: Boolean = false,
    val discoveryFilterRefreshing: Boolean = false,
    val error: String? = null,
    val themeMode: NativeThemeMode = NativeThemeMode.Dark,
    val languageTag: String = "system",
    val callLaunchRequested: Boolean = false,
    val contentShareRef: NativeContentRef? = null,
    val contentShareSending: Boolean = false,
    val contentShareError: String? = null,
    val sharedPost: NativeFeedPost? = null,
    val sharedContentLoading: Boolean = false,
    val sharedContentError: String? = null,
    val dailyUsage: NativeDailyUsage? = null,
    val premiumFeature: NativeDailyFeature? = null,
    val premiumWelcome: Boolean = false,
    val premiumVerifying: Boolean = false,
)

class NativeAppViewModel(application: Application) : AndroidViewModel(application) {
    val feed = NativeFeedController(application.applicationContext, viewModelScope)
    val ownFeed = NativeFeedController(application.applicationContext, viewModelScope, onlyOwn = true)
    val socialProfile = NativeSocialProfileController(viewModelScope, ownFeed)
    private var shareOperationId = ""
    private var contentShareJob: Job? = null
    private var contentOpenJob: Job? = null
    private var sharedContentReturnOverlay: NativeOverlay? = null
    private var profileEditorReturnOverlay: NativeOverlay? = null
    private var settingsReturnTab = NativeTab.Discover
    private var videoReturnTab = NativeTab.Chats
    private val auth = FirebaseAuth.getInstance()
    private val api = NativeApi()
    private var dailyUsageJob: Job? = null
    private var premiumReturnOverlay = NativeOverlay.None
    private var premiumOfferedUid = ""
    private var outgoingCallJob: Job? = null
    private var storyGateJob: Job? = null
    private val chatDrafts = mutableMapOf<String, String>()
    fun chatDraft(chatId: String) = chatDrafts[chatId].orEmpty()
    fun saveChatDraft(chatId: String, text: String) { if (text.isBlank()) chatDrafts.remove(chatId) else chatDrafts[chatId] = text.take(1000) }
    val translations = NativeTranslationController(NativeTranslationStorage(application.applicationContext), api::translateMessage)
    private var quickVideoBackend: NativeQuickVideoBackend = api
    private var quickVideoClock: () -> Long = android.os.SystemClock::elapsedRealtime
    private val heartMutex = Mutex()
    private var heartWriter: suspend (NativeChatMessage, String) -> NativeChatMessage = api::toggleHeart
    private var reactionWriter: suspend (NativeChatMessage, String, String) -> NativeChatMessage = api::toggleReaction
    private var messageRecaller: suspend (NativeChatMessage) -> NativeChatMessage = api::recallMessage
    private var messageDeleter: suspend (NativeChatMessage, String) -> NativeChatMessage = api::deleteMessageForUser
    private var storyViewersLoader: suspend (String) -> NativeStoryViewers = api::loadStoryViewers
    private var messagePageLoader: suspend (String, NativeChatMessage?) -> Pair<List<NativeChatMessage>, Boolean> = api::loadChatMessages
    private var usernameSearcher: suspend (String) -> List<NativeProfile> = api::searchUsers
    private val cachedMessageVersions = linkedMapOf<String, Map<String, NativeChatMessage>>()
    private val media = NativeMediaStore(application.applicationContext)
    private val realtimeChat = NativeRealtimeChat()
    private val storyViewCache = NativeStoryViewCache(application.applicationContext)
    private val preferences = NativeAppPreferences(application.applicationContext)
    private val profileCache = NativeProfileCache(application.applicationContext)
    private val chatCache = NativeChatCache(application.applicationContext)
    private val discoveryCache = NativeDiscoveryCache(application.applicationContext)
    private val locationCommits = NativeLocationCommitCache(application.applicationContext)
    private val locationWriteMutex = Mutex()
    private var locationWriteJob: Job? = null
    private var pendingGps: NativeLocation? = null
    private var discoveryGpsRefreshPending = false
    private var locationWriter: suspend (String, NativeLocation) -> Unit = { uid, point -> api.updateForegroundGps(uid, point) }
    private var discoveryPreferencesWriter: suspend (NativeProfile) -> Unit = api::saveDiscoveryPreferences
    private var discoveryBatchLoader: suspend (NativeProfile, Int, String, Set<String>) -> NativeDiscoveryBatch = { viewer, limit, geoCursor, excluded ->
        api.loadDiscoveryBatch(viewer, limit, discoveryCursor, excluded, geoCursor)
    }
    private val matchCache = NativeMatchCache(application.applicationContext)
    private val accountCache = NativeAccountCache(application.applicationContext)
    private val accountRealtime = NativeAccountRealtime()
    private var accountRealtimeUid = ""
    private var accountInteractionJob: Job? = null
    private var accountInteractionRevision = 0
    private var accountBlocksRevision = 0
    private val realtimeStories = NativeRealtimeStories()
    private val realtimeStoryViewers = NativeRealtimeStoryViewers()
    private val deletedStoryIds = linkedSetOf<String>()
    private var storyExpiryJob: Job? = null
    private var unfilteredInteractions: NativeInteractions? = null
    private var blocksFreshAt = 0L
    private val _state = MutableStateFlow(
        NativeAppState(
            themeMode = preferences.themeMode(),
            languageTag = preferences.languageTag(),
        ),
    )
    val state: StateFlow<NativeAppState> = _state.asStateFlow()
    private var autoAcceptingQuickCallId = ""
    private var pendingNotificationCallId = ""
    private var pendingNotificationAnswer = false
    private val calls: NativeCallController by lazy {
        NativeCallSession.controller(application.applicationContext)
    }
    val callEglContext get() = calls.eglContext

    private fun handleCallState(call: NativeCallUiState?) {
        val previousCall = _state.value.activeCall
        _state.value = _state.value.copy(activeCall = call,
            callMinimized = call != null && call.callId == previousCall?.callId && _state.value.callMinimized,
            callLaunchRequested =
            if (call == null && previousCall != null) false else _state.value.callLaunchRequested)
        val assignment = _state.value.quickVideoAssignment
        val profile = _state.value.profile
        if (previousCall?.quickMatchSessionId?.isNotBlank() == true &&
            previousCall.quickMatchSessionId == assignment?.sessionId &&
            (call == null || call.status in setOf("ended", "rejected", "no_answer"))) {
            nextQuickVideo()
        }
        if (call?.incoming == true && call.status == "ringing" && pendingNotificationAnswer &&
            pendingNotificationCallId == call.callId && auth.currentUser != null) {
            pendingNotificationAnswer = false
            pendingNotificationCallId = ""
            acceptIncomingCall()
            return
        }
        if (
            call != null && call.incoming && call.status == "ringing" &&
            call.quickMatchSessionId.isNotBlank() &&
            assignment?.role == "callee" && assignment.sessionId == call.quickMatchSessionId &&
            profile != null && autoAcceptingQuickCallId != call.callId
        ) {
            autoAcceptingQuickCallId = call.callId
            viewModelScope.launch {
                runCatching<Unit> { calls.acceptIncoming(profile) }
                    .onFailure { setError("Arama teklif verisi alınamadı.") }
                autoAcceptingQuickCallId = ""
            }
        }
    }

    private val servedDiscoveryIds = linkedSetOf<String>()
    private var swipeHistoryRevision = 0
    private var discoveryCursor = 0L
    private var discoveryGeoCursor = ""
    private var discoveryRevision = 0
    private var discoveryEndReached = false
    private var discoveryResultFingerprint: String? = null
    private val discoveryLoadMutex = Mutex()
    private var discoveryRefillJob: Job? = null
    private var discoveryFilterJob: Job? = null
    private var discoveryFilterRevision = 0
    private var quickVideoJob: Job? = null
    private var quickVideoTimer: Job? = null
    private var quickVideoMediaJob: Job? = null
    private var quickVideoSubscription: (() -> Unit)? = null
    private var quickVideoRevision = 0
    private val retiredQuickVideoSessions = linkedSetOf<String>()
    private val quickVideoHistory = tiome.denismedia.com.data.NativeQuickVideoSessionHistory()
    private var activeChatJob: Job? = null
    private var storyViewersJob: Job? = null
    private var storySocialJob: Job? = null
    private var storyLikeJob: Job? = null
    private var storyHighlightJob: Job? = null
    private var storyReturnOverlay: NativeOverlay? = null
    private var typingIdleJob: Job? = null
    private var remoteTypingExpiryJob: Job? = null
    private var lastTypingSentAt = 0L
    private var lastTypingState = false
    private val markingReadIds = mutableSetOf<String>()
    private val pendingSwipeIds = mutableSetOf<String>()
    private var inboxUid = ""
    private var inboxMessages = emptyList<NativeChatMessage>()
    private val bootstrapFence = NativeBootstrapFence()
    private var bootstrapJob: Job? = null
    private var profileContentJob: Job? = null

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val firebaseUser = firebaseAuth.currentUser
        if (firebaseUser == null || (_state.value.session != null && _state.value.session?.uid != firebaseUser.uid)) {
            bootstrapFence.clear()
            bootstrapJob?.cancel(); profileContentJob?.cancel()
            translations.clearSession()
            dailyUsageJob?.cancel(); outgoingCallJob?.cancel(); premiumOfferedUid = ""
            storyGateJob?.cancel()
            chatDrafts.clear()
            contentShareJob?.cancel(); contentOpenJob?.cancel(); sharedContentReturnOverlay = null
            feed.reset(); socialProfile.reset()
            accountRealtime.close()
            realtimeStories.close()
            realtimeStoryViewers.close()
            storyExpiryJob?.cancel()
            storyViewersJob?.cancel()
            storySocialJob?.cancel(); storyLikeJob?.cancel(); storyHighlightJob?.cancel(); storyReturnOverlay = null
            deletedStoryIds.clear()
            accountInteractionRevision++
            accountBlocksRevision++
            accountRealtimeUid = ""
            unfilteredInteractions = null
            blocksFreshAt = 0L
            accountInteractionJob?.cancel()
            realtimeChat.close()
            realtimeChat.closeInbox()
            inboxUid = ""
            inboxMessages = emptyList()
            calls.reset()
            closeQuickVideoState()
            retiredQuickVideoSessions.clear()
            quickVideoHistory.clear()
            activeChatJob?.cancel()
            typingIdleJob?.cancel()
            remoteTypingExpiryJob?.cancel()
            discoveryRefillJob?.cancel()
            discoveryFilterJob?.cancel(); discoveryFilterRevision++
            locationWriteJob?.cancel(); pendingGps = null; discoveryGpsRefreshPending = false
            lastTypingState = false
            servedDiscoveryIds.clear()
            pendingSwipeIds.clear()
            discoveryCursor = 0L
            discoveryGeoCursor = ""; discoveryRevision++
            discoveryEndReached = false
            discoveryResultFingerprint = null
            _state.value = NativeAppState(root = NativeRoot.Login, themeMode = _state.value.themeMode, languageTag = _state.value.languageTag)
        }
        if (firebaseUser != null) bootstrap(firebaseUser)
    }

    init {
        feed.backend = tiome.denismedia.com.data.NativeFeedApi(application.applicationContext, api)
        ownFeed.backend = tiome.denismedia.com.data.NativeFeedApi(application.applicationContext, api)
        api.onDailyUsage = { uid, usage -> viewModelScope.launch { acceptDailyUsage(uid, usage) } }
        api.onDailyLimit = { uid, feature -> viewModelScope.launch { if (profileId() == uid) openPremiumFor(feature) } }
        feed.onMutation = { post, removed -> ownFeed.syncMutation(post, removed); if (socialProfile.state.value.owner == post.ownerUid) socialProfile.refresh() }
        ownFeed.onMutation = { post, removed -> feed.syncMutation(post, removed); if (socialProfile.state.value.owner == post.ownerUid) socialProfile.refresh() }
        viewModelScope.launch { NativeCallSession.state.collect(::handleCallState) }
        auth.addAuthStateListener(authListener)
    }

    override fun onCleared() {
        bootstrapFence.clear()
        bootstrapJob?.cancel(); profileContentJob?.cancel()
        translations.close()
        contentShareJob?.cancel(); contentOpenJob?.cancel()
        feed.reset(); socialProfile.reset()
        accountRealtime.close()
        realtimeStories.close()
        realtimeStoryViewers.close()
        storyExpiryJob?.cancel()
        storyViewersJob?.cancel()
        storySocialJob?.cancel(); storyLikeJob?.cancel(); storyHighlightJob?.cancel(); storyReturnOverlay = null
        accountInteractionJob?.cancel()
        auth.removeAuthStateListener(authListener)
        realtimeChat.close()
        realtimeChat.closeInbox()
        // The application/session and foreground service own active calls.
        // Destroying a screen must not stop a call in the background.
        discoveryRefillJob?.cancel()
        discoveryFilterJob?.cancel()
        quickVideoJob?.cancel()
        closeQuickVideoState()
        activeChatJob?.cancel()
        typingIdleJob?.cancel()
        remoteTypingExpiryJob?.cancel()
        super.onCleared()
    }

    fun signInWithGoogleIdToken(idToken: String) {
        if (idToken.isBlank()) {
            setError("Google hesap secimi tamamlandi ancak Firebase icin idToken alinamadi.")
            return
        }
        viewModelScope.launch {
            setLoading(true)
            runCatching {
                auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            }.onFailure { error ->
                setError("Google girisi baslatilamadi. Lutfen tekrar deneyin.")
            }
            setLoading(false)
        }
    }

    fun signOut() {
        auth.signOut()
    }

    fun retryBootstrap() {
        auth.currentUser?.let(::bootstrap)
    }

    fun openChatFromNotification(chatId: String, otherUid: String, otherName: String, otherPhoto: String) {
        if (chatId.isBlank() || otherUid.isBlank()) return
        val summary = NativeChatSummary(
            chatId = chatId,
            otherUserId = otherUid,
            otherName = otherName.ifBlank { "Tiome" },
            otherPhoto = otherPhoto,
            lastMessage = NativeChatMessage(
                id = "notification",
                chatId = chatId,
                senderId = otherUid,
                receiverId = _state.value.profile?.id.orEmpty(),
                senderName = otherName,
                senderPhoto = otherPhoto,
                text = "",
                type = "text",
                mediaUrl = "",
                mediaPath = "",
                mediaContentType = "",
                timestamp = System.currentTimeMillis(),
                read = true,
                deleted = false,
                recalled = false,
                replyToText = "",
                replyToSender = "",
                reactions = emptyMap(),
            ),
            unreadCount = 0,
        )
        openChat(summary)
    }

    fun openIncomingCallFromNotification(callId: String, answer: Boolean = false) {
        if (callId.isBlank()) return
        pendingNotificationCallId = callId
        pendingNotificationAnswer = answer
        _state.value = _state.value.copy(callLaunchRequested = true)
        val uid = auth.currentUser?.uid ?: return
        viewModelScope.launch {
            runCatching {
                if (answer) {
                    pendingNotificationAnswer = false; pendingNotificationCallId = ""
                    NativeCallSession.answerIncoming(getApplication(), callId, uid).await()
                } else calls.openIncoming(callId, uid)
            }.onFailure {
                _state.value = _state.value.copy(callLaunchRequested = false)
                setError(it.message ?: "Arama teklif verisi alınamadı.")
            }
        }
    }

    fun refresh() {
        val profile = _state.value.profile ?: return
        profileContentJob?.cancel()
        profileContentJob = viewModelScope.launch {
            _state.value = _state.value.copy(isRefreshing = true, error = null)
            discoveryRefillJob?.cancel()
            resetDiscoveryPaging()
            refreshContent(profile, initial = false)
            _state.value = _state.value.copy(isRefreshing = false)
        }
    }

    fun selectTab(tab: NativeTab) {
        storyGateJob?.cancel()
        if (tab == NativeTab.Video) videoReturnTab = nativeVideoReturnTab(_state.value.tab, videoReturnTab)
        if (_state.value.tab == NativeTab.Video && tab != NativeTab.Video) leaveQuickVideo()
        _state.value = _state.value.copy(tab = tab, overlay = NativeOverlay.None, storyGateLoading = false, error = null)
        if (tab == NativeTab.Chats && _state.value.chats.isEmpty()) refresh()
    }

    fun openSettings() {
        if (_state.value.tab != NativeTab.Settings) settingsReturnTab = _state.value.tab
        selectTab(NativeTab.Settings)
    }
    fun closeSettings() = selectTab(settingsReturnTab)
    fun closeVideoPage() = selectTab(videoReturnTab)

    fun sharePost(post: NativeFeedPost) = openContentShare(NativeContentRef("post", post.id))
    fun likeSharedPost() {
        val post = _state.value.sharedPost ?: return
        val uid = profileId()
        if (uid.isBlank() || _state.value.isSending) return
        val wanted = !post.liked
        _state.value = _state.value.copy(isSending = true, sharedPost = post.copy(liked = wanted,
            likeCount = tiome.denismedia.com.data.nativePostLikeCount(post.likeCount, post.liked, wanted)))
        viewModelScope.launch {
            try {
                val updated = feed.backend.setPostLike(uid, post.id, wanted)
                if (profileId() == uid) {
                    feed.syncMutation(updated, false); ownFeed.syncMutation(updated, false)
                    if (_state.value.sharedPost?.id == post.id) _state.value = _state.value.copy(sharedPost = updated)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { if (profileId() == uid && _state.value.sharedPost?.id == post.id) _state.value = _state.value.copy(sharedPost = post, error = "Could not like post") }
            finally { if (profileId() == uid) _state.value = _state.value.copy(isSending = false) }
        }
    }
    fun openOwnPosts() {
        val me = _state.value.profile ?: return
        socialProfile.open(me.id, me.id)
        updateOverlay(NativeOverlay.OwnPosts)
    }
    fun openPostAuthor(post: NativeFeedPost) {
        if (post.ownerUid == _state.value.profile?.id) { openOwnPosts(); return }
        val value = com.google.gson.JsonObject().apply {
            addProperty("id", post.ownerUid); addProperty("name", post.authorName); addProperty("username", post.authorUsername)
        }
        openProfilePreview(NativeProfile.fromJson(value))
    }
    fun likeSocialProfile() {
        val info = socialProfile.state.value.info ?: return
        if (info.profileLiked || info.matched) return
        _state.value = _state.value.copy(selectedProfile = info.profile)
        likeSelectedProfile()
    }
    fun allowPostCreation(): Boolean = !dailyLimitReached(NativeDailyFeature.Posts)
    fun openPostComposer() {
        val profile = _state.value.profile ?: return
        if (feed.state.value.sending) return
        if (!allowPostCreation()) return
        if (_state.value.quickVideoSearching || _state.value.quickVideoAssignment != null) leaveQuickVideo()
        if (feed.state.value.uid != profile.id) feed.activate(profile.id)
        feed.discardDraft()
        updateOverlay(NativeOverlay.PostComposer)
    }
    fun shareStory(story: NativeStory) = openContentShare(NativeContentRef(if (story.isHighlight) "highlight" else "story", story.id))
    private fun openContentShare(ref: NativeContentRef) {
        if (_state.value.contentShareSending) return
        shareOperationId = newNativeId(profileId())
        _state.value = _state.value.copy(contentShareRef = ref, contentShareError = null)
    }
    fun closeContentShare() {
        if (!_state.value.contentShareSending) _state.value = _state.value.copy(contentShareRef = null, contentShareError = null)
    }
    fun sendContentShare(recipients: List<String>) {
        val source = _state.value.contentShareRef ?: return
        val uid = profileId(); val ids = recipients.distinct()
        val allowed = _state.value.matches.mapTo(hashSetOf()) { it.id } - _state.value.blockedUsers.map { it.toId }.toSet()
        if (_state.value.contentShareSending || ids.isEmpty() || ids.size > 10) return
        if (ids.any { it !in allowed }) { _state.value = _state.value.copy(contentShareError = "Only matched users can receive shares"); return }
        _state.value = _state.value.copy(contentShareSending = true, contentShareError = null)
        contentShareJob = viewModelScope.launch {
            try {
                val messages = feed.backend.share(uid, source, ids, shareOperationId)
                if (profileId() == uid) {
                    // The server sends sharing notifications, including when this app closes.
                    updateInbox(messages)
                    mergeRealtimeMessages(messages.filter { it.chatId == _state.value.selectedChat?.chatId })
                    _state.value = _state.value.copy(contentShareRef = null, contentShareError = null)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) { if (profileId() == uid) _state.value = _state.value.copy(contentShareError = error.message ?: "Paylaşım gönderilemedi") }
            finally { if (profileId() == uid) _state.value = _state.value.copy(contentShareSending = false) }
        }
    }
    fun openSharedContent(message: NativeChatMessage) {
        if (message.recalled || message.deleted || message.sharedContentId.isBlank() || message.sharedContentKind !in setOf("story", "post", "highlight")) return
        if (!message.sharedContentId.matches(Regex("[A-Za-z0-9_-]{1,180}"))) return
        contentOpenJob?.cancel()
        val uid = profileId(); val ref = NativeContentRef(message.sharedContentKind, message.sharedContentId)
        _state.value = _state.value.copy(sharedContentLoading = true, sharedContentError = null)
        contentOpenJob = viewModelScope.launch {
            try {
                val content = feed.backend.resolve(uid, ref)
                if (profileId() != uid) return@launch
                sharedContentReturnOverlay = _state.value.overlay
                if (ref.kind == "post") _state.value = _state.value.copy(sharedPost = com.google.gson.Gson().fromJson(content, NativeFeedPost::class.java), overlay = NativeOverlay.SharedPost)
                else {
                    val story = NativeStory.fromJson(content)
                    if (!story.isHighlight) _state.value = _state.value.copy(stories = mergeNativeStories(_state.value.stories, listOf(story), emptySet(), System.currentTimeMillis()))
                    openStory(story)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) { if (profileId() == uid) _state.value = _state.value.copy(sharedContentError = if ((error as? NativeApiException)?.statusCode == 410) { if (ref.kind != "post") "Hikaye artık mevcut değil" else "Gönderi artık mevcut değil" } else error.message ?: "Paylaşım gönderilemedi") }
            finally { if (profileId() == uid) _state.value = _state.value.copy(sharedContentLoading = false) }
        }
    }
    fun closeSharedContentError() { _state.value = _state.value.copy(sharedContentError = null) }

    fun startQuickVideo() {
        val profile = _state.value.profile ?: return
        if (_state.value.quickVideoSearching || _state.value.quickVideoAssignment != null || _state.value.quickVideoSwitching) return
        if (dailyLimitReached(NativeDailyFeature.QuickVideo)) return
        if (profile.location == null) {
            setError("Yakındaki kişilerle eşleşmek için canlı konumunu açmalısın.")
            return
        }
        quickVideoBackend.beginQuickVideoSearch(quickVideoHistory.snapshot())
        _state.value = _state.value.copy(quickVideoSearching = true, error = null)
        quickVideoJob?.cancel()
        val revision = ++quickVideoRevision
        observeQuickVideo(profile.id, revision)
        quickVideoJob = viewModelScope.launch {
            var heartbeat = false
            var transientFailures = 0
            while (isActive && _state.value.quickVideoSearching) {
                val liveProfile = _state.value.profile?.takeIf { it.id == profile.id } ?: return@launch
                val result = runCatching { withTimeout(24_000L) { quickVideoBackend.joinQuickVideo(liveProfile, heartbeat) } }
                if (!isActive || quickVideoRevision != revision) return@launch
                if (_state.value.quickVideoAssignment != null) return@launch
                result.onSuccess { assignment ->
                    transientFailures = 0
                    if (assignment != null && assignment.sessionId !in retiredQuickVideoSessions &&
                        tiome.denismedia.com.data.nativeQuickVideoAssignmentUsable(assignment, quickVideoBackend.serverNow())) {
                        installQuickVideoAssignment(profile, assignment, revision)
                        return@launch
                    }
                }.onFailure { error ->
                    // The server may already have paired us while the HTTP
                    // reply was lost. Keep the assignment listener and queue
                    // alive instead of ignoring its later realtime callback.
                    if (tiome.denismedia.com.data.nativeQuickVideoRetryable(error)) {
                        transientFailures++
                        if (transientFailures < 3) return@onFailure
                        leaveQuickVideo()
                        setError("Görüntülü eşleşme sunucusuna bağlanılamadı. Tekrar dene.")
                        return@launch
                    }
                    leaveQuickVideo()
                    if (error is NativeDailyLimitException) { openPremiumFor(NativeDailyFeature.QuickVideo); return@launch }
                    setError(error.message ?: "Görüntülü eşleşme başlatılamadı.")
                    return@launch
                }
                if (result.isSuccess) heartbeat = true
                delay(if (transientFailures > 0) 1_500L else 9_000L)
            }
        }
    }

    fun leaveQuickVideo() {
        quickVideoHistory.clear()
        val sessionId = _state.value.quickVideoAssignment?.sessionId.orEmpty()
        retireQuickVideoSession(sessionId)
        closeQuickVideoState()
        _state.value = _state.value.copy(quickVideoSearching = false, quickVideoAssignment = null, quickVideoSwitching = false, quickVideoLikeSending = false, quickVideoSecondsRemaining = 120)
        viewModelScope.launch {
            if (sessionId.isNotBlank() && _state.value.activeCall?.quickMatchSessionId == sessionId) runCatching { calls.hangup(profileId()) }
            runCatching { quickVideoBackend.leaveQuickVideo(sessionId) }
        }
    }

    /** Waiting is foreground-only. Existing voice/video calls remain service-owned. */
    fun onQuickVideoPageBackground() {
        if (_state.value.quickVideoSearching || _state.value.quickVideoSwitching) leaveQuickVideo()
    }

    fun nextQuickVideo() {
        if (_state.value.quickVideoSwitching) return
        val sessionId = _state.value.quickVideoAssignment?.sessionId ?: return
        retireQuickVideoSession(sessionId)
        closeQuickVideoState()
        val revision = quickVideoRevision
        _state.value = _state.value.copy(quickVideoSearching = false, quickVideoAssignment = null, quickVideoSwitching = true, quickVideoLikeSending = false, error = null)
        viewModelScope.launch {
            if (_state.value.activeCall?.quickMatchSessionId == sessionId) runCatching { calls.hangup(profileId()) }
            val left = runCatching { quickVideoBackend.leaveQuickVideo(sessionId) }
            if (quickVideoRevision != revision || _state.value.tab != NativeTab.Video) return@launch
            _state.value = _state.value.copy(quickVideoSwitching = false)
            if (left.isSuccess) startQuickVideo() else setError(left.exceptionOrNull()?.message ?: "Görüntülü eşleşme başlatılamadı.")
        }
    }

    fun likeQuickVideo() {
        val assignment = _state.value.quickVideoAssignment ?: return
        if (assignment.likedByMe || _state.value.quickVideoLikeSending) return
        val revision = quickVideoRevision
        _state.value = _state.value.copy(quickVideoLikeSending = true)
        viewModelScope.launch {
            val result = runCatching { quickVideoBackend.likeQuickVideo(assignment.sessionId) }
            if (quickVideoRevision != revision || _state.value.quickVideoAssignment?.sessionId != assignment.sessionId) return@launch
            _state.value = _state.value.copy(quickVideoLikeSending = false)
            result.onSuccess(::applyQuickVideoAssignment).onFailure { error ->
                if (_state.value.quickVideoAssignment?.likedByMe != true) setError(error.message ?: "Görüntülü eşleşme beğenisi kaydedilemedi.")
            }
        }
    }

    private fun closeQuickVideoState() {
        quickVideoRevision++
        quickVideoJob?.cancel(); quickVideoJob = null
        quickVideoTimer?.cancel(); quickVideoTimer = null
        quickVideoMediaJob?.cancel(); quickVideoMediaJob = null
        quickVideoSubscription?.invoke(); quickVideoSubscription = null
    }

    private fun retireQuickVideoSession(sessionId: String) {
        if (sessionId.isBlank()) return
        retiredQuickVideoSessions += sessionId
        while (retiredQuickVideoSessions.size > 32) retiredQuickVideoSessions.remove(retiredQuickVideoSessions.first())
    }

    private fun applyQuickVideoAssignment(updated: NativeQuickVideoAssignment) {
        val previous = _state.value.quickVideoAssignment ?: return
        if (previous.sessionId != updated.sessionId) return
        val merged = updated.copy(likedByMe = previous.likedByMe || updated.likedByMe,
            likedByPeer = previous.likedByPeer || updated.likedByPeer, mutualMatch = previous.mutualMatch || updated.mutualMatch)
        val current = _state.value
        _state.value = current.copy(quickVideoAssignment = merged,
            matches = if (merged.mutualMatch) (current.matches + merged.peerProfile).distinctBy { it.id } else current.matches,
            likedProfiles = if (merged.likedByMe) (current.likedProfiles + merged.peerProfile).distinctBy { it.id } else current.likedProfiles)
    }

    private fun installQuickVideoAssignment(profile: NativeProfile, assignment: NativeQuickVideoAssignment, revision: Int) {
        if (quickVideoRevision != revision || assignment.sessionId in retiredQuickVideoSessions ||
            !tiome.denismedia.com.data.nativeQuickVideoAssignmentUsable(assignment, quickVideoBackend.serverNow()) ||
            !_state.value.quickVideoSearching || _state.value.quickVideoAssignment != null) return
        quickVideoHistory.remember(assignment.peerUid)
        _state.value = _state.value.copy(quickVideoSearching = false, quickVideoAssignment = assignment, quickVideoLikeSending = false, error = null)
        refreshDailyUsage()
        startQuickVideoTimer(assignment, revision)
        if (quickVideoRevision != revision) return
        handleCallState(_state.value.activeCall)
        if (assignment.role == "caller") quickVideoMediaJob = viewModelScope.launch {
            runCatching { calls.startOutgoing(profile, assignment.peerProfile, "video", assignment.sessionId) }.onFailure { error ->
                if (quickVideoRevision == revision) { leaveQuickVideo(); setError(error.message ?: "Görüntülü eşleşme başlatılamadı.") }
            }
        }
    }

    private fun observeQuickVideo(uid: String, revision: Int) {
        quickVideoSubscription?.invoke()
        var seen = false
        quickVideoSubscription = quickVideoBackend.observeQuickVideo(uid, { updated ->
            // RTDB can immediately replay the prior cached assignment when a new
            // listener is attached after Skip. It must not replace the new peer.
            if (quickVideoRevision == revision && updated?.sessionId !in retiredQuickVideoSessions) {
                val current = _state.value.quickVideoAssignment
                if (updated != null && tiome.denismedia.com.data.nativeQuickVideoAssignmentUsable(updated, quickVideoBackend.serverNow()) && current == null && _state.value.quickVideoSearching) {
                    _state.value.profile?.let { installQuickVideoAssignment(it, updated, revision) }; seen = true
                } else if (current != null) {
                    if (updated?.sessionId == current.sessionId && updated.status != "ended") { seen = true; applyQuickVideoAssignment(updated) }
                    else if (seen || updated?.status == "ended") nextQuickVideo()
                }
            }
        }, { if (quickVideoRevision == revision) setError(it) })
    }

    private fun startQuickVideoTimer(assignment: NativeQuickVideoAssignment, revision: Int) {
        quickVideoTimer?.cancel()
        val deadline = quickVideoClock() + nativeQuickVideoDuration(assignment.expiresAt, quickVideoBackend.serverNow())
        quickVideoTimer = viewModelScope.launch {
            while (isActive && quickVideoRevision == revision && _state.value.quickVideoAssignment?.sessionId == assignment.sessionId) {
                val seconds = nativeQuickVideoSeconds(deadline, quickVideoClock())
                _state.value = _state.value.copy(quickVideoSecondsRemaining = seconds)
                if (seconds == 0) { nextQuickVideo(); return@launch }
                delay(250L)
            }
        }
    }

    fun openPremium() = openPremiumFor(null)
    fun openPremiumFor(feature: NativeDailyFeature?, welcome: Boolean = false) {
        if (_state.value.overlay != NativeOverlay.Premium) premiumReturnOverlay = _state.value.overlay
        _state.value = _state.value.copy(overlay = NativeOverlay.Premium, premiumFeature = feature, premiumWelcome = welcome, contentShareRef = null, error = null)
    }
    private fun dailyLimitReached(feature: NativeDailyFeature): Boolean {
        if (_state.value.dailyUsage?.exhausted(feature) != true) return false
        openPremiumFor(feature)
        return true
    }
    private fun acceptDailyUsage(uid: String, usage: NativeDailyUsage) {
        if (profileId() != uid) return
        val previous = _state.value.dailyUsage
        if (previous == null || usage.day != previous.day && usage.serverNow >= previous.serverNow ||
            usage.day == previous.day && usage.revision >= previous.revision && usage.serverNow >= previous.serverNow) {
            _state.value = _state.value.copy(dailyUsage = usage)
        }
    }
    private fun refreshDailyUsage(offer: Boolean = false) {
        val uid = profileId().takeIf { it.isNotBlank() } ?: return
        if (dailyUsageJob?.isActive == true) return
        dailyUsageJob = viewModelScope.launch {
            runCatching { api.loadDailyUsage() }.onSuccess { usage ->
                if (profileId() != uid) return@onSuccess
                acceptDailyUsage(uid, usage)
                if (offer && !usage.premium && premiumOfferedUid != uid && _state.value.root == NativeRoot.Home &&
                    _state.value.overlay == NativeOverlay.None && _state.value.activeCall == null && pendingNotificationCallId.isBlank()) {
                    premiumOfferedUid = uid
                    openPremiumFor(null, welcome = true)
                }
            }
        }
    }
    fun openPremiumCenter() = updateOverlay(NativeOverlay.PremiumCenter)
    fun openProfileEditor() {
        profileEditorReturnOverlay = _state.value.overlay.takeIf { it in setOf(NativeOverlay.OwnPosts, NativeOverlay.ProfilePreview) }
        updateOverlay(NativeOverlay.ProfileEditor)
    }
    fun openFaceVerification() = updateOverlay(NativeOverlay.FaceVerification)
    fun openOwnProfilePreview() {
        _state.value.profile?.let(::openProfilePreview)
    }
    fun openBlockedAccounts() {
        val uid = _state.value.profile?.id ?: return
        val cached = accountCache.blocks(uid)
        _state.value = _state.value.copy(overlay = NativeOverlay.BlockedAccounts, blockedUsers = cached ?: _state.value.blockedUsers, isLoading = cached == null && _state.value.blockedUsers.isEmpty(), error = null)
        if (cached != null && System.currentTimeMillis() - blocksFreshAt < 60_000L) return
        val revision = accountBlocksRevision
        viewModelScope.launch {
            runCatching { api.loadBlocks(uid) }
                .onSuccess { blocks -> if (profileId() == uid) { if (revision == accountBlocksRevision) applyLiveBlocks(uid, blocks); if (_state.value.overlay == NativeOverlay.BlockedAccounts) _state.value = _state.value.copy(isLoading = false) } }
                .onFailure { if (profileId() == uid && _state.value.overlay == NativeOverlay.BlockedAccounts) _state.value = _state.value.copy(isLoading = false, error = if (cached == null) "Veri kaynakları yanıt vermedi." else null) }
        }
    }
    fun openPolicies() = updateOverlay(NativeOverlay.Policies)

    fun unblock(block: NativeBlock) {
        if (block.id.isBlank()) return
        val uid = profileId()
        viewModelScope.launch {
            runCatching { api.deleteBlock(block.id) }
                .onSuccess { if (profileId() == uid) applyLiveBlocks(uid, _state.value.blockedUsers.filterNot { it.id == block.id }) }
                .onFailure { if (profileId() == uid) setError("Engel kaldırılırken bir hata oluştu.") }
        }
    }

    fun setDiscoveryHidden(hidden: Boolean) {
        val profile = _state.value.profile ?: return
        val updated = profile.copy(isDiscoveryHidden = hidden, updatedAt = System.currentTimeMillis())
        _state.value = _state.value.copy(profile = updated, isSending = true, error = null)
        viewModelScope.launch {
            runCatching { api.saveProfile(updated) }
                .onSuccess { profileCache.write(updated); _state.value = _state.value.copy(isSending = false) }
                .onFailure {
                    _state.value = _state.value.copy(profile = profile, isSending = false)
                    setError("Ayarlar kaydedilirken bir hata oluştu.")
                }
        }
    }

    /** Same country fields as the 1.8.93 Passport preference; no location rewrite. */
    fun setPassportCountry(code: String, name: String) {
        val profile = _state.value.profile ?: return
        if (!profile.isPremium) { openPremium(); return }
        if (_state.value.isSending) return
        val updated = profile.copy(passportEnabled = code.isNotBlank(), passportCountryCode = code, passportCountryName = name, updatedAt = System.currentTimeMillis())
        _state.value = _state.value.copy(profile = updated, isSending = true, error = null)
        viewModelScope.launch {
            runCatching { api.saveProfile(updated) }
                .onSuccess { profileCache.write(updated); _state.value = _state.value.copy(isSending = false) }
                .onFailure {
                    _state.value = _state.value.copy(profile = profile, isSending = false)
                    setError("Premium tercihi kaydedilemedi. Lütfen tekrar dene.")
                }
        }
    }

    /** Premium unlike/rewind action. Removes only the selected swipe record. */
    fun removeSwipe(target: NativeProfile, restoreToDiscovery: Boolean = false) {
        val viewer = _state.value.profile ?: return
        if (viewer.id.isBlank() || target.id.isBlank() || target.id in pendingSwipeIds) return
        _state.value = _state.value.copy(isSending = true, error = null)
        viewModelScope.launch {
            runCatching { api.deleteSwipe(viewer.id, target.id) }
                .onSuccess {
                    if (profileId() != viewer.id) return@onSuccess
                    swipeHistoryRevision++
                    servedDiscoveryIds.remove(target.id)
                    discoveryCache.remove(viewer.id, target.id)
                    val current = _state.value
                    val deck = if (restoreToDiscovery) {
                        mergeDiscoveryDeck(listOf(target) + current.discovery, emptyList())
                    } else current.discovery
                    _state.value = current.copy(
                        likedProfiles = current.likedProfiles.filterNot { it.id == target.id },
                        passedProfiles = current.passedProfiles.filterNot { it.id == target.id },
                        discovery = deck,
                        lastPassedProfile = current.lastPassedProfile?.takeUnless { it.id == target.id },
                        isSending = false,
                    )
                    scheduleInteractionRefresh(viewer.id)
                }
                .onFailure {
                    _state.value = _state.value.copy(isSending = false)
                    setError("İşlem kaydedilemedi. Tekrar dene.")
                }
        }
    }

    fun deleteAccount() {
        val uid = _state.value.profile?.id ?: return
        _state.value = _state.value.copy(isSending = true, error = null)
        viewModelScope.launch {
            runCatching { api.deleteAccount(uid) }
                .onSuccess {
                    translations.removeAccount(uid)
                    profileCache.remove(uid)
                    chatCache.removeUser(uid)
                    discoveryCache.removeUser(uid)
                    locationCommits.remove(uid)
                    matchCache.removeUser(uid)
                    auth.signOut()
                }
                .onFailure {
                    _state.value = _state.value.copy(isSending = false)
                    setError("Hesap silme işlemi tamamlanamadı.")
                }
        }
    }
    fun openStoryComposer() {
        if (_state.value.quickVideoSearching || _state.value.quickVideoAssignment != null) leaveQuickVideo()
        updateOverlay(NativeOverlay.StoryComposer)
    }
    fun openDiscoveryFilters() {
        if (_state.value.tab == NativeTab.Discover) updateOverlay(NativeOverlay.DiscoveryFilters)
    }
    fun openProfilePreview(profile: NativeProfile) {
        val me = _state.value.profile ?: return
        socialProfile.open(me.id, profile.id)
        _state.value = _state.value.copy(selectedProfile = profile, overlay = NativeOverlay.ProfilePreview, error = null)
    }
    fun closeOverlay() {
        storyGateJob?.cancel()
        _state.value = _state.value.copy(storyGateLoading = false)
        if (_state.value.overlay == NativeOverlay.Premium) {
            _state.value = _state.value.copy(overlay = premiumReturnOverlay, premiumFeature = null, premiumWelcome = false, error = null)
            premiumReturnOverlay = NativeOverlay.None
            return
        }
        if (_state.value.overlay == NativeOverlay.ProfileEditor) profileEditorReturnOverlay?.let { previous ->
            profileEditorReturnOverlay = null; socialProfile.refresh(); updateOverlay(previous); return
        }
        if (_state.value.overlay in setOf(NativeOverlay.OwnPosts, NativeOverlay.ProfilePreview)) socialProfile.reset()
        sharedContentReturnOverlay?.let { previous ->
            if (_state.value.overlay in setOf(NativeOverlay.SharedPost, NativeOverlay.StoryViewer, NativeOverlay.StoryViewers)) {
                sharedContentReturnOverlay = null; storyReturnOverlay = null
                realtimeStoryViewers.close()
                _state.value = _state.value.copy(overlay = previous, sharedPost = null, selectedStory = null, selectedStoryViewers = null)
                return
            }
        }
        if (_state.value.overlay == NativeOverlay.StoryViewers) { closeStoryViewers(); return }
        if (_state.value.overlay == NativeOverlay.StoryViewer && storyReturnOverlay != null) {
            val previous = storyReturnOverlay!!; storyReturnOverlay = null
            storySocialJob?.cancel(); realtimeStoryViewers.close()
            _state.value = _state.value.copy(overlay = previous, selectedStory = null, selectedStoryViewers = null, storySocialLoading = false)
            socialProfile.refresh(); return
        }
        storySocialJob?.cancel()
        storyViewersJob?.cancel()
        realtimeStoryViewers.close()
        if (_state.value.overlay == NativeOverlay.Chat) {
            val profile = _state.value.profile
            val chat = _state.value.selectedChat
            stopTypingState()
            activeChatJob?.cancel()
            if (profile != null && chat != null) {
                viewModelScope.launch {
                    runCatching { realtimeChat.publishActiveChat(profile.id, chat.chatId, chat.otherUserId, false) }
                }
            }
            realtimeChat.close()
        }
        _state.value = _state.value.copy(
            overlay = NativeOverlay.None,
            selectedStory = null,
            selectedStoryViewers = null,
            selectedProfile = null,
            otherUserTyping = false,
            dissolvingMessages = emptyMap(),
        )
    }

    fun setTheme(mode: NativeThemeMode) {
        preferences.saveTheme(mode)
        _state.value = _state.value.copy(themeMode = NativeThemeMode.Dark)
    }

    fun setLanguage(tag: String) {
        val normalized = tag.trim().ifBlank { "system" }
        preferences.saveLanguage(normalized)
        _state.value = _state.value.copy(languageTag = normalized)
    }

    fun openTranslationSettings() = updateOverlay(NativeOverlay.TranslationSettings)

    /** Stores only foreground permission results; the app never requests background location. */
    fun updateForegroundLocation(location: NativeLocation) {
        val current = _state.value.profile ?: return
        if (!nativeValidGps(location) || nativeSameGps(pendingGps, location)) return
        if (nativeSameGps(locationCommits.read(current.id), location) && nativeSameGps(current.location, location) && !discoveryGpsRefreshPending) return
        val moved = !nativeSameGps(current.location, location)
        if (moved) discoveryGpsRefreshPending = true
        val changed = current.copy(location = location, updatedAt = System.currentTimeMillis())
        profileCache.write(changed)
        _state.value = _state.value.copy(profile = changed)
        locationWriteJob?.cancel()
        pendingGps = location
        locationWriteJob = viewModelScope.launch {
            try {
                locationWriteMutex.withLock {
                    if (_state.value.profile?.id != current.id) return@withLock
                    if (!nativeSameGps(locationCommits.read(current.id), location)) {
                        locationWriter(current.id, location)
                        locationCommits.write(current.id, location)
                    }
                    val latest = _state.value.profile ?: return@withLock
                    if (latest.id == current.id && nativeSameGps(latest.location, location) && discoveryGpsRefreshPending) {
                        discoveryRefillJob?.cancel()
                        resetDiscoveryPaging()
                        discoveryGpsRefreshPending = !refreshDiscoveryOnly(latest, 10, replace = true)
                    }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { setError("Konum ayarları açılamadı. Tekrar deneyin.") }
            finally { if (nativeSameGps(pendingGps, location)) pendingGps = null }
        }
    }

    fun dismissWorldwideDiscoveryPrompt() {
        val profile = _state.value.profile ?: return
        _state.value = _state.value.copy(worldwidePromptDismissedFor = nativeDiscoveryFingerprint(profile))
    }

    fun enableWorldwideDiscoveryFromEmptyDeck() {
        val current = _state.value
        if (!nativeShouldOfferWorldwideDiscovery(current)) return
        val profile = current.profile ?: return
        dismissWorldwideDiscoveryPrompt()
        saveDiscoveryFilters(profile.interestedIn, profile.maxDistance, true)
    }

    fun saveDiscoveryFilters(interestedIn: String, maxDistance: Int, globalDiscoveryEnabled: Boolean) {
        val current = _state.value.profile ?: return
        if (_state.value.discoverySettingsSaving) return
        val previousDeck = _state.value.discovery
        val updated = current.copy(
            interestedIn = interestedIn,
            maxDistance = maxDistance.coerceIn(1, 100),
            globalDiscoveryEnabled = globalDiscoveryEnabled,
            updatedAt = System.currentTimeMillis(),
            lastActive = System.currentTimeMillis(),
        )
        val visibleDeck = previousDeck.filter { nativeDiscoveryCardAllowed(updated, it) }
        discoveryRefillJob?.cancel()
        // Fence any old page immediately, even if its network request still
        // holds the paging mutex. Never let its result replace the new deck.
        discoveryRevision++
        discoveryCursor = 0L
        discoveryGeoCursor = ""
        discoveryEndReached = false
        discoveryResultFingerprint = null
        profileCache.write(updated)
        discoveryCache.writeDeck(updated, visibleDeck)
        _state.value = _state.value.copy(profile = updated, discovery = visibleDeck, overlay = NativeOverlay.None,
            discoveryExhaustedFor = null, discoverySettingsSaving = true, discoveryFilterRefreshing = true, error = null)
        val revision = ++discoveryFilterRevision
        discoveryFilterJob = viewModelScope.launch {
            val saved = runCatching { withTimeout(20_000L) { discoveryPreferencesWriter(updated) } }
            if (!isActive || revision != discoveryFilterRevision || profileId() != current.id) return@launch
            if (saved.isFailure) {
                val active = _state.value.profile ?: current
                val restored = active.copy(interestedIn = current.interestedIn, maxDistance = current.maxDistance,
                    globalDiscoveryEnabled = current.globalDiscoveryEnabled, updatedAt = current.updatedAt)
                val deck = mergeDiscoveryDeck(previousDeck, emptyList())
                profileCache.write(restored)
                discoveryCache.writeDeck(restored, deck)
                _state.value = _state.value.copy(profile = restored, discovery = deck,
                    discoverySettingsSaving = false, discoveryFilterRefreshing = false)
                setError("Arama ayarları kaydedilemedi. Tekrar dene.")
                return@launch
            }
            _state.value = _state.value.copy(discoverySettingsSaving = false)
            val latest = _state.value.profile ?: updated
            val refreshed = withTimeoutOrNull(22_000L) {
                resetDiscoveryPaging()
                refreshDiscoveryOnly(latest, 10, replace = true)
            } == true
            if (revision != discoveryFilterRevision || profileId() != current.id) return@launch
            _state.value = _state.value.copy(discoveryFilterRefreshing = false)
            if (!refreshed && _state.value.error == null) setError("Yeni profiller yüklenemedi. Tekrar dene.")
        }
    }

    fun likeCurrentProfile() = moveCurrentProfile("liked")
    fun passCurrentProfile() = moveCurrentProfile("passed")
    fun rewindLastPassedProfile() {
        val current = _state.value
        if (current.profile?.isPremium != true) { openPremium(); return }
        current.lastPassedProfile?.let { removeSwipe(it, restoreToDiscovery = true) }
    }

    fun likeCurrentProfileWithNote(note: String) {
        if (_state.value.profile?.isPremium != true) { openPremium(); return }
        val clean = note.trim().take(20)
        if (clean.isNotEmpty()) moveCurrentProfile("liked", clean)
    }

    fun dismissNewMatch() {
        _state.value = _state.value.copy(newMatchProfile = null)
    }

    fun messageNewMatch() {
        val matched = _state.value.newMatchProfile ?: return
        _state.value = _state.value.copy(newMatchProfile = null, tab = NativeTab.Chats)
        openProfileChat(matched)
    }

    fun likeSelectedProfile() = decideSelectedProfile("liked")
    fun passSelectedProfile() = decideSelectedProfile("passed")

    private fun decideSelectedProfile(status: String) {
        val stateValue = _state.value
        val viewer = stateValue.profile ?: return
        val target = stateValue.selectedProfile ?: return
        if (target.id.isBlank() || target.id == viewer.id) {
            closeOverlay()
            return
        }
        if (!pendingSwipeIds.add(target.id)) return
        val isLike = status in setOf("liked", "like")
        if (dailyLimitReached(NativeDailyFeature.Discovery)) {
            pendingSwipeIds.remove(target.id)
            return
        }
        val updatedViewer = viewer
        _state.value = stateValue.copy(
            profile = updatedViewer,
            discovery = stateValue.discovery.filterNot { it.id == target.id },
            discoveryExhaustedFor = null,
            selectedProfile = null,
            overlay = NativeOverlay.None,
            error = null,
        )
        viewModelScope.launch {
            val swipeResult = runCatching { api.saveSwipe(viewer, target, status) }
            if (profileId() != viewer.id) return@launch
            pendingSwipeIds.remove(target.id)
            if (swipeResult.isFailure) {
                val latest = _state.value
                if (latest.profile?.id == viewer.id) {
                    _state.value = latest.copy(
                        selectedProfile = target,
                        overlay = NativeOverlay.ProfilePreview,
                        error = if (swipeResult.exceptionOrNull() is NativeDailyLimitException) null else "Ayarlar kaydedilirken bir hata oluştu.",
                    )
                    if (swipeResult.exceptionOrNull() is NativeDailyLimitException) openPremiumFor(NativeDailyFeature.Discovery)
                }
                publishDiscoveryExhaustion()
                return@launch
            }
            refreshInteractionsAfterSwipe(viewer, target, isLike)
            scheduleDiscoveryRefill(updatedViewer)
            publishDiscoveryExhaustion()
        }
    }

    private fun moveCurrentProfile(status: String, note: String = "") {
        val stateValue = _state.value
        val viewer = stateValue.profile ?: return
        val current = stateValue.discovery.firstOrNull() ?: return
        if (!pendingSwipeIds.add(current.id)) return
        val isLike = status in setOf("liked", "like")
        if (dailyLimitReached(NativeDailyFeature.Discovery)) {
            pendingSwipeIds.remove(current.id)
            return
        }
        val updatedViewer = viewer
        _state.value = stateValue.copy(profile = updatedViewer, discovery = stateValue.discovery.drop(1), discoveryExhaustedFor = null)
        viewModelScope.launch {
            val swipeResult = runCatching { api.saveSwipe(viewer, current, status, note) }
            if (profileId() != viewer.id) return@launch
            pendingSwipeIds.remove(current.id)
            if (swipeResult.isFailure) {
                val latest = _state.value
                if (latest.profile?.id == viewer.id) {
                    _state.value = latest.copy(
                        discovery = (listOf(current) + latest.discovery).distinctBy { it.id }.take(10),
                        error = if (swipeResult.exceptionOrNull() is NativeDailyLimitException) null else "Ayarlar kaydedilirken bir hata oluştu.",
                    )
                    if (swipeResult.exceptionOrNull() is NativeDailyLimitException) openPremiumFor(NativeDailyFeature.Discovery)
                }
                publishDiscoveryExhaustion()
                return@launch
            }
            refreshInteractionsAfterSwipe(updatedViewer, current, isLike)
            scheduleDiscoveryRefill(updatedViewer)
            publishDiscoveryExhaustion()
        }
    }

    private suspend fun refreshInteractionsAfterSwipe(viewer: NativeProfile, target: NativeProfile, isLike: Boolean) {
        swipeHistoryRevision++
        servedDiscoveryIds += target.id
        discoveryCache.addAll(viewer.id, listOf(target.id))
        accountInteractionRevision++
        accountInteractionJob?.cancel()
        val current = _state.value
        if (!isLike) _state.value = current.copy(lastPassedProfile = target)
        val interactions = unfilteredInteractions ?: NativeInteractions(
            current.likedYou, current.matches, current.likedProfiles, current.passedProfiles,
        )
        applyInteractions(viewer.id, interactions.afterSwipe(target, isLike))

        val mutual = isLike && runCatching { api.hasIncomingLike(viewer.id, target.id) }.getOrDefault(false)
        if (profileId() != viewer.id) return
        val allowedMutual = mutual && _state.value.blockedUsers.none { it.toId == target.id }
        if (allowedMutual) unfilteredInteractions?.let { applyInteractions(viewer.id, it.afterSwipe(target, liked = true, matched = true)) }
        if (allowedMutual && !matchCache.contains(viewer.id, target.id)) {
            matchCache.markSeen(viewer.id, target.id)
            _state.value = _state.value.copy(newMatchProfile = target)
        }
        scheduleInteractionRefresh(viewer.id)
    }

    fun openChat(summary: NativeChatSummary) {
        activeChatJob?.cancel()
        typingIdleJob?.cancel()
        remoteTypingExpiryJob?.cancel()
        lastTypingState = false
        val ownerUid = _state.value.profile?.id.orEmpty()
        _state.value = _state.value.copy(
            selectedChat = summary,
            selectedProfile = null,
            overlay = NativeOverlay.Chat,
            messages = emptyList(),
            dissolvingMessages = emptyMap(),
            visibleMessageLimit = NATIVE_CHAT_PAGE_SIZE,
            isLoadingOlderMessages = false,
            hasMoreMessages = true,
            otherUserTyping = false,
            isLoading = true,
            error = null,
        )
        realtimeChat.listen(
            chatId = summary.chatId,
            onMessages = { incoming ->
                if (_state.value.overlay == NativeOverlay.Chat && _state.value.selectedChat?.chatId == summary.chatId) mergeRealtimeMessages(incoming)
            },
            onError = { message ->
                if (_state.value.overlay == NativeOverlay.Chat && _state.value.selectedChat?.chatId == summary.chatId && _state.value.messages.isEmpty()) setError(message.ifBlank { "Live messages could not update." })
            },
        )
        realtimeChat.listenTyping(
            chatId = summary.chatId,
            otherUserId = summary.otherUserId,
            onTyping = { active, expiresAt ->
                remoteTypingExpiryJob?.cancel()
                _state.value = _state.value.copy(otherUserTyping = active)
                if (active) {
                    remoteTypingExpiryJob = viewModelScope.launch {
                        delay((expiresAt - System.currentTimeMillis()).coerceAtLeast(100L) + 120L)
                        if (_state.value.selectedChat?.chatId == summary.chatId) {
                            _state.value = _state.value.copy(otherUserTyping = false)
                        }
                    }
                }
            },
            onError = { _state.value = _state.value.copy(otherUserTyping = false) },
        )
        viewModelScope.launch {
            val cached = runCatching { chatCache.readMessages(ownerUid, summary.chatId) }.getOrDefault(emptyList())
            if (_state.value.selectedChat?.chatId != summary.chatId || profileId() != ownerUid || _state.value.overlay != NativeOverlay.Chat) return@launch
            if (cached.isNotEmpty()) _state.value = _state.value.copy(messages = mergeMessages(cached, _state.value.messages), isLoading = false, error = null)
            runCatching { messagePageLoader(summary.chatId, null) }
                .onSuccess { (messages, hasMore) ->
                    if (_state.value.selectedChat?.chatId != summary.chatId || profileId() != ownerUid || _state.value.overlay != NativeOverlay.Chat) return@onSuccess
                    val merged = mergeMessages(_state.value.messages, messages)
                    _state.value = _state.value.copy(
                        messages = merged,
                        hasMoreMessages = hasMore,
                        isLoading = false,
                    )
                    cacheSelectedMessages(merged)
                    runCatching { chatCache.savePage(ownerUid, summary.chatId, null, messages, hasMore) }
                    syncChatProgress(merged)
                    markIncomingMessagesRead(merged)
                }
                .onFailure { error ->
                    if (_state.value.selectedChat?.chatId != summary.chatId || profileId() != ownerUid || _state.value.overlay != NativeOverlay.Chat) return@onFailure
                    _state.value = _state.value.copy(isLoading = false)
                    if (_state.value.messages.isEmpty()) setError("Veri kaynakları yanıt vermedi.")
                }
        }
        val profile = _state.value.profile
        if (profile != null) {
            activeChatJob = viewModelScope.launch {
                while (isActive && _state.value.selectedChat?.chatId == summary.chatId) {
                    runCatching { realtimeChat.publishActiveChat(profile.id, summary.chatId, summary.otherUserId, true) }
                    delay(10_000L)
                }
            }
        }
    }

    fun openSelectedChatProfile() {
        val chat = _state.value.selectedChat ?: return
        val cached = (_state.value.matches + _state.value.likedYou + _state.value.usernameSearch + _state.value.discovery)
            .firstOrNull { it.id == chat.otherUserId }
        if (cached != null) {
            _state.value = _state.value.copy(selectedProfile = cached, error = null)
            return
        }
        viewModelScope.launch {
            runCatching { api.loadUser(chat.otherUserId) }
                .onSuccess { profile -> _state.value = _state.value.copy(selectedProfile = profile, error = null) }
                .onFailure { setError("Profil yüklenemedi. Lütfen tekrar dene.") }
        }
    }

    fun closeSelectedChatProfile() {
        _state.value = _state.value.copy(selectedProfile = null)
    }

    fun updateTyping(hasText: Boolean) {
        val profile = _state.value.profile ?: return
        val chat = _state.value.selectedChat ?: return
        if (_state.value.overlay != NativeOverlay.Chat) return
        if (!hasText) {
            stopTypingState()
            return
        }
        val now = System.currentTimeMillis()
        if (!lastTypingState || now - lastTypingSentAt >= 700L) {
            sendTypingState(profile.id, chat, true)
        }
        typingIdleJob?.cancel()
        typingIdleJob = viewModelScope.launch {
            delay(1_200L)
            sendTypingState(profile.id, chat, false)
        }
    }

    private fun stopTypingState() {
        typingIdleJob?.cancel()
        val profile = _state.value.profile ?: return
        val chat = _state.value.selectedChat ?: return
        if (lastTypingState) sendTypingState(profile.id, chat, false)
    }

    private fun sendTypingState(userId: String, chat: NativeChatSummary, active: Boolean) {
        val now = System.currentTimeMillis()
        lastTypingState = active
        lastTypingSentAt = now
        viewModelScope.launch {
            runCatching { realtimeChat.setTyping(chat.chatId, userId, chat.otherUserId, active) }
        }
    }

    fun openProfileChat(other: NativeProfile) {
        val current = _state.value.profile ?: return
        val chatId = listOf(current.id, other.id).sorted().joinToString("_")
        openChat(
            NativeChatSummary(
                chatId = chatId,
                otherUserId = other.id,
                otherName = other.displayName,
                otherPhoto = other.primaryImage,
                lastMessage = NativeChatMessage(
                    id = "empty-$chatId",
                    chatId = chatId,
                    senderId = other.id,
                    receiverId = current.id,
                    senderName = other.displayName,
                    senderPhoto = other.primaryImage,
                    text = "",
                    type = "text",
                    mediaUrl = "",
                    mediaPath = "",
                    mediaContentType = "",
                    timestamp = 0L,
                    read = true,
                    deleted = false,
                    recalled = false,
                    replyToText = "",
                    replyToSender = "",
                    reactions = emptyMap(),
                ),
                unreadCount = 0,
            ),
        )
    }

    fun openUsernameSearchResult(other: NativeProfile) {
        val current = _state.value
        if (current.blockedUsers.any { it.toId == other.id }) return
        if (current.matches.none { it.id == other.id }) {
            openProfilePreview(other)
            return
        }
        _state.value = current.copy(tab = NativeTab.Chats)
        val existing = (current.chats + chatCache.readChatList(current.profile?.id.orEmpty()))
            .firstOrNull { it.otherUserId == other.id }
        if (existing != null) openChat(existing) else openProfileChat(other)
    }

    fun loadOlderMessages() {
        val chat = _state.value.selectedChat ?: return
        if (_state.value.isLoadingOlderMessages || _state.value.isLoading) return
        val visible = _state.value.messages.filter { _state.value.profile?.id !in it.deletedFor }
        if (_state.value.visibleMessageLimit < visible.size) {
            _state.value = _state.value.copy(visibleMessageLimit = _state.value.visibleMessageLimit + NATIVE_CHAT_PAGE_SIZE)
            return
        }
        val oldest = _state.value.messages.firstOrNull() ?: return
        if (!_state.value.hasMoreMessages) return
        val ownerUid = _state.value.profile?.id ?: return
        _state.value = _state.value.copy(isLoadingOlderMessages = true)
        viewModelScope.launch {
            runCatching {
                runCatching { chatCache.readPage(ownerUid, chat.chatId, oldest) }.getOrNull() ?: messagePageLoader(chat.chatId, oldest).also { (page, more) ->
                    runCatching { chatCache.savePage(ownerUid, chat.chatId, oldest, page, more) }
                }
            }
                .onSuccess { (older, hasMore) ->
                    if (_state.value.selectedChat?.chatId != chat.chatId || profileId() != ownerUid || _state.value.overlay != NativeOverlay.Chat) return@onSuccess
                    val merged = mergeMessages(older, _state.value.messages)
                    _state.value = _state.value.copy(messages = merged, hasMoreMessages = hasMore, isLoadingOlderMessages = false, visibleMessageLimit = _state.value.visibleMessageLimit + NATIVE_CHAT_PAGE_SIZE)
                    cacheSelectedMessages(merged)
                    syncChatProgress(merged)
                }
                .onFailure { error ->
                    if (_state.value.selectedChat?.chatId != chat.chatId || profileId() != ownerUid || _state.value.overlay != NativeOverlay.Chat) return@onFailure
                    val fallback = runCatching { chatCache.readOlder(ownerUid, chat.chatId, oldest) }.getOrDefault(emptyList())
                    if (_state.value.selectedChat?.chatId != chat.chatId || profileId() != ownerUid || _state.value.overlay != NativeOverlay.Chat) return@onFailure
                    if (fallback.isNotEmpty()) {
                        _state.value = _state.value.copy(messages = mergeMessages(fallback, _state.value.messages), isLoadingOlderMessages = false, visibleMessageLimit = _state.value.visibleMessageLimit + NATIVE_CHAT_PAGE_SIZE)
                        return@onFailure
                    }
                    _state.value = _state.value.copy(isLoadingOlderMessages = false)
                    setError("Veri kaynakları yanıt vermedi.")
                }
        }
    }

    fun sendMessage(text: String, replyTo: NativeChatMessage? = null, onComplete: (Boolean) -> Unit = {}) {
        val sender = _state.value.profile ?: return
        val chat = _state.value.selectedChat ?: return
        if (text.trim().isBlank() || _state.value.isSending) return
        if (dailyLimitReached(NativeDailyFeature.Messages)) { onComplete(false); return }
        stopTypingState()
        val receiver = receiverFor(chat)
        _state.value = _state.value.copy(isSending = true)
        viewModelScope.launch {
            runCatching { api.sendTextMessage(sender, receiver, text, replyTo) }
                .onSuccess { sent ->
                    onMessageSent(sent)
                    _state.value = _state.value.copy(isSending = false)
                    if (chatDraft(chat.chatId) == text) saveChatDraft(chat.chatId, "")
                    onComplete(true)
                }
                .onFailure { error ->
                    _state.value = _state.value.copy(isSending = false)
                    if (error !is NativeDailyLimitException) setError("Mesaj kaydedilemedi. Canlı veri sunucusu veya bağlantı ayarını kontrol et.")
                    onComplete(false)
                }
        }
    }

    fun replyToStory(story: NativeStory, text: String) {
        val sender = _state.value.profile ?: return
        val reply = text.trim().take(500)
        if (reply.isBlank() || story.userId.isBlank() || story.userId == sender.id || _state.value.isSending) return
        if (dailyLimitReached(NativeDailyFeature.Messages)) return
        val receiver = sender.copy(
            id = story.userId,
            name = story.userName.ifBlank { "Tiome" },
            username = "",
            images = listOfNotNull(story.userPhoto.takeIf { it.isNotBlank() }),
            email = "",
        )
        _state.value = _state.value.copy(isSending = true, error = null)
        viewModelScope.launch {
            runCatching {
                api.sendTextMessage(sender, receiver, "Hikayene yanıt verdi: \"$reply\"")
            }.onSuccess { sent ->
                onMessageSent(sent)
                val summary = NativeChatSummary(
                    chatId = sent.chatId,
                    otherUserId = receiver.id,
                    otherName = receiver.displayName,
                    otherPhoto = receiver.primaryImage,
                    lastMessage = sent,
                    unreadCount = 0,
                )
                val chats = (listOf(summary) + chatCache.readChatList(sender.id).filterNot { it.chatId == sent.chatId })
                    .sortedByDescending { it.lastMessage.timestamp }
                chatCache.writeChatList(sender.id, chats)
                _state.value = _state.value.copy(chats = chatCache.visibleChats(sender.id, chats),
                    hiddenChatUserIds = chatCache.hiddenChats(sender.id).values.mapTo(hashSetOf()) { it.otherUserId }, isSending = false)
            }.onFailure { error ->
                _state.value = _state.value.copy(isSending = false)
                if (error !is NativeDailyLimitException) setError("Yanıt gönderilemedi.")
            }
        }
    }

    fun sendMedia(uri: Uri, caption: String = "", viewLimit: Int = 0, onComplete: (Boolean) -> Unit = {}) {
        val sender = _state.value.profile ?: return
        val chat = _state.value.selectedChat ?: return
        if (_state.value.isSending) return
        if (dailyLimitReached(NativeDailyFeature.Messages)) { onComplete(false); return }
        val normalizedViewLimit = viewLimit.coerceIn(0, 2)
        _state.value = _state.value.copy(isSending = true)
        viewModelScope.launch {
            runCatching {
                val uploaded = media.uploadUri(sender.id, uri, ephemeral = normalizedViewLimit > 0)
                api.sendMediaMessage(sender, receiverFor(chat), uploaded, caption, normalizedViewLimit)
            }.onSuccess { sent ->
                onMessageSent(sent)
                _state.value = _state.value.copy(isSending = false)
                onComplete(true)
            }.onFailure { error ->
                _state.value = _state.value.copy(isSending = false)
                if (error !is NativeDailyLimitException) setError("Fotoğraf gönderilemedi.")
                onComplete(false)
            }
        }
    }

    fun openMessageMedia(
        message: NativeChatMessage,
        onOpened: (NativeChatMessage, String, File?) -> Unit,
        onFinished: () -> Unit,
    ) {
        val viewerUid = _state.value.profile?.id ?: return onFinished()
        if (message.type !in setOf("image", "video") || message.mediaUrl.isBlank() || message.mediaExpired || message.recalled || message.deleted || viewerUid in message.deletedFor) return onFinished()
        val limit = message.mediaViewLimit.coerceIn(0, 2)
        if (limit == 0) {
            val mime = message.mediaContentType.ifBlank { if (message.type == "video") "video/mp4" else "image/jpeg" }
            val archive = tiome.denismedia.com.data.NativeDownloadedMedia.get(getApplication())
            val source = archive.cachedFile(viewerUid, message.mediaUrl, mime)?.let { Uri.fromFile(it).toString() } ?: message.mediaUrl
            onOpened(message, source, null) // Only ephemeral final-view files are deleted on close.
            viewModelScope.launch { runCatching { archive.ensureFile(viewerUid, message.mediaUrl, mime,
                tiome.denismedia.com.data.nativeShouldSaveMessageToGallery(message, viewerUid)) } }
            onFinished()
            return
        }
        if (message.senderId == viewerUid || (message.mediaViewCounts[viewerUid] ?: 0) >= limit) return onFinished()

        viewModelScope.launch {
            var finalViewFile: File? = null
            runCatching {
                val used = message.mediaViewCounts[viewerUid] ?: 0
                if (used + 1 >= limit) {
                    finalViewFile = media.cacheFinalView(message.mediaUrl, message.mediaContentType)
                }
                realtimeChat.consumeTimedMediaView(message, viewerUid)
                    ?: throw IllegalStateException("Bu içeriğin görüntüleme hakkı başka bir cihazda kullanıldı.")
            }.onSuccess { updated ->
                replaceMessage(updated)
                val playbackUrl = finalViewFile?.let { Uri.fromFile(it).toString() }
                    ?: updated.mediaUrl.ifBlank { message.mediaUrl }
                onOpened(
                    if (updated.mediaExpired) updated.copy(mediaExpired = false, mediaUrl = playbackUrl) else updated,
                    playbackUrl,
                    finalViewFile,
                )
                finalViewFile = null
                viewModelScope.launch { runCatching { api.persistTimedMediaState(updated) } }
            }.onFailure { error ->
                finalViewFile?.delete()
                setError(error.message ?: "Fotoğraf görüntüleme hakkı kaydedilemedi. Tekrar dene.")
            }
            onFinished()
        }
    }

    fun sendVoice(file: File, onResult: (Boolean) -> Unit = {}) {
        val sender = _state.value.profile ?: return
        val chat = _state.value.selectedChat ?: return
        if (_state.value.isSending) return
        if (dailyLimitReached(NativeDailyFeature.Messages)) { onResult(false); return }
        _state.value = _state.value.copy(isSending = true)
        viewModelScope.launch {
            runCatching {
                val uploaded = media.uploadVoiceFile(sender.id, file)
                api.sendMediaMessage(sender, receiverFor(chat), uploaded)
            }.onSuccess { sent ->
                onMessageSent(sent)
                file.delete()
                _state.value = _state.value.copy(isSending = false)
                onResult(true)
            }.onFailure { error ->
                _state.value = _state.value.copy(isSending = false)
                if (error !is NativeDailyLimitException) setError("Ses kaydı gönderilemedi. Tekrar deneyebilirsin.")
                onResult(false)
            }
        }
    }

    fun startSelectedChatCall(type: String) {
        val profile = _state.value.profile ?: return
        val chat = _state.value.selectedChat ?: return
        if (_state.value.activeCall != null || outgoingCallJob?.isActive == true || dailyLimitReached(NativeDailyFeature.Calls)) return
        _state.value = _state.value.copy(error = null)
        outgoingCallJob = viewModelScope.launch {
            val callId = newNativeId("call")
            runCatching {
                api.withDailyUsage(NativeDailyFeature.Calls, callId) {
                    calls.startOutgoing(profile, receiverFor(chat), if (type == "video") "video" else "voice", callId = callId)
                }
            }.onFailure { error ->
                if (profileId() == profile.id && error !is NativeDailyLimitException && error !is CancellationException) setError("Arama başlatılamadı.")
            }
        }
    }

    fun acceptIncomingCall() {
        val uid = auth.currentUser?.uid ?: return
        val callId = _state.value.activeCall?.callId ?: return
        viewModelScope.launch {
            runCatching { NativeCallSession.answerIncoming(getApplication(), callId, uid).await() }
                .onFailure { setError(it.message ?: "Arama teklif verisi alınamadı.") }
        }
    }

    fun rejectIncomingCall() {
        viewModelScope.launch { runCatching { calls.rejectIncoming(profileId()) } }
    }

    fun hangupCall() {
        viewModelScope.launch { runCatching { calls.hangup(profileId()) } }
    }

    fun minimizeCall() {
        if (nativeCallCanMinimize(_state.value.activeCall)) _state.value = _state.value.copy(callMinimized = true)
    }

    fun restoreCall() { _state.value = _state.value.copy(callMinimized = false) }

    fun setCallPictureInPicture(visible: Boolean) {
        _state.value = _state.value.copy(callInPictureInPicture = visible,
            callMinimized = if (visible) _state.value.callMinimized else false)
    }

    fun toggleCallMicrophone() = calls.toggleMicrophone()
    fun toggleCallCamera() = calls.toggleCamera()
    fun switchCallCamera() = calls.switchCamera()
    fun toggleCallSpeaker() = calls.toggleSpeaker()
    fun reportMediaError(message: String) = setError(message)

    fun performChatAction(action: String, reason: String, details: String, onResult: (Boolean, String) -> Unit) {
        val self = _state.value.profile ?: return
        val chat = _state.value.selectedChat ?: return
        if (action == "Sohbeti Temizle") {
            clearChatHistory(chat) { onResult(it, "") }
            return
        }
        val evidence = _state.value.messages.toList()
        viewModelScope.launch {
            runCatching {
                when (action) {
                    "Engelle" -> {
                        val block = api.blockUser(self, chat)
                        if (profileId() == self.id) {
                            applyLiveBlocks(self.id, _state.value.blockedUsers.filterNot { it.toId == chat.otherUserId } + block)
                            if (_state.value.selectedChat?.chatId == chat.chatId) closeOverlay()
                        }
                        ""
                    }
                    else -> api.reportUser(self, chat, reason, details, evidence)
                }
            }.onSuccess { onResult(true, it) }.onFailure { setError("Veri kaynakları yanıt vermedi."); onResult(false, "") }
        }
    }

    private var conversationClearer: suspend (tiome.denismedia.com.data.NativeProfile, tiome.denismedia.com.data.NativeChatSummary) -> NativeChatMessage = api::clearConversation
    private val clearingChatIds = mutableSetOf<String>()

    fun hideChatRow(chat: NativeChatSummary, onComplete: (Boolean) -> Unit) {
        val uid = _state.value.profile?.id ?: return onComplete(false)
        // Retain the last-message boundary and identity for cache/realtime restoration.
        val all = (chatCache.readChatList(uid) + _state.value.chats).associateBy { it.chatId }.values.toList()
        chatCache.writeChatList(uid, all)
        chatCache.hideChat(uid, chat)
        _state.value = _state.value.copy(chats = _state.value.chats.filterNot { it.chatId == chat.chatId },
            hiddenChatUserIds = chatCache.hiddenChats(uid).values.mapTo(hashSetOf()) { it.otherUserId })
        onComplete(true)
    }

    fun clearChatHistory(chat: tiome.denismedia.com.data.NativeChatSummary, onComplete: (Boolean) -> Unit) {
        val self = _state.value.profile ?: return onComplete(false)
        if (!clearingChatIds.add(chat.chatId)) return onComplete(false)
        viewModelScope.launch {
            try {
                val marker = conversationClearer(self, chat)
                if (profileId() != self.id) { onComplete(false); return@launch }
                // Also replace the disk snapshot when clearing from the list,
                // where the selected-chat cache writer is not running.
                val remaining = mergeNativeMessages(chatCache.readMessages(self.id, chat.chatId), listOf(marker))
                chatCache.writeMessages(self.id, chat.chatId, remaining)
                updateInbox(listOf(marker))
                // Chat progress is intentionally NOT reset or re-created.
                onComplete(true)
            } catch (error: Throwable) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                if (profileId() == self.id) setError("Veri kaynakları yanıt vermedi.")
                onComplete(false)
            } finally { clearingChatIds.remove(chat.chatId) }
        }
    }

    fun toggleHeart(message: NativeChatMessage) {
        toggleMessageReaction(message, "❤️")
    }

    fun toggleMessageReaction(message: NativeChatMessage, emoji: String) {
        if (emoji !in tiome.denismedia.com.data.nativeMessageEmojis || message.recalled || message.deleted) return
        val uid = _state.value.profile?.id ?: return
        viewModelScope.launch {
            heartMutex.withLock {
                if (_state.value.profile?.id != uid) return@withLock
                val current = _state.value.messages.firstOrNull { it.id == message.id } ?: return@withLock
                val optimistic = current.copy(reactions = tiome.denismedia.com.data.nativeToggledReaction(current.reactions, uid, emoji))
                replaceMessage(optimistic)
                runCatching { if (emoji == "❤️") heartWriter(current, uid) else reactionWriter(current, uid, emoji) }
                    .onSuccess { updated -> if (_state.value.profile?.id == uid) replaceMessage(updated) }
                    .onFailure {
                        // Restore only this user's reaction; never discard a concurrent peer update.
                        val latest = _state.value.messages.firstOrNull { it.id == current.id }
                        if (_state.value.profile?.id == uid && latest != null && latest.reactions[uid] == optimistic.reactions[uid]) {
                            val restored = latest.reactions.toMutableMap().apply {
                                current.reactions[uid]?.let { put(uid, it) } ?: remove(uid)
                            }
                            replaceMessage(latest.copy(reactions = restored))
                        }
                        if (it is kotlinx.coroutines.CancellationException) throw it
                        if (_state.value.profile?.id == uid) setError("Beğeni geri alınamadı. Lütfen tekrar dene.")
                    }
            }
        }
    }

    fun recallMessage(message: NativeChatMessage) {
        val uid = _state.value.profile?.id ?: return
        if (message.senderId != uid) return
        viewModelScope.launch {
            runCatching { messageRecaller(message) }
                .onSuccess(::replaceMessage)
                .onFailure { setError("Mesaj kaydedilemedi. Canlı veri sunucusu veya bağlantı ayarını kontrol et.") }
        }
    }

    fun editMessage(message: NativeChatMessage, text: String) {
        val uid = _state.value.profile?.id ?: return
        if (message.senderId != uid || message.type != "text" || text.isBlank()) return
        viewModelScope.launch {
            runCatching { api.editMessage(message, text) }
                .onSuccess(::replaceMessage)
                .onFailure { setError("Mesaj düzeltilemedi. Lütfen tekrar dene.") }
        }
    }

    fun deleteMessageForMe(message: NativeChatMessage) {
        val uid = _state.value.profile?.id ?: return
        viewModelScope.launch {
            runCatching { messageDeleter(message, uid) }
                .onSuccess(::replaceMessage)
                .onFailure { setError("Mesaj senden silinemedi. Lütfen tekrar dene.") }
        }
    }

    fun openStory(story: NativeStory) {
        val uid = profileId()
        if (uid.isBlank() || !story.isActive) return
        if (story.userId == uid) { storyGateJob?.cancel(); openAuthorizedStory(story); return }
        if (_state.value.dailyUsage?.storyLocked(story.userId, uid) == true) { openPremiumFor(NativeDailyFeature.Stories); return }
        storyGateJob?.cancel()
        _state.value = _state.value.copy(storyGateLoading = true, error = null)
        storyGateJob = viewModelScope.launch {
            try {
                api.withDailyUsage(NativeDailyFeature.Stories, story.id, owner = story.userId) {
                    if (profileId() == uid && story.isActive) openAuthorizedStory(story)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { if (profileId() == uid && error !is NativeDailyLimitException) setError("Hikaye yüklenemedi") }
            finally { if (profileId() == uid) _state.value = _state.value.copy(storyGateLoading = false) }
        }
    }

    private fun openAuthorizedStory(story: NativeStory) {
        if (_state.value.overlay in setOf(NativeOverlay.OwnPosts, NativeOverlay.ProfilePreview)) storyReturnOverlay = _state.value.overlay
        else if (_state.value.overlay !in setOf(NativeOverlay.StoryViewer, NativeOverlay.StoryViewers)) storyReturnOverlay = null
        storySocialJob?.cancel()
        realtimeStoryViewers.close()
        if (!story.isHighlight) _state.value.profile?.id?.let { viewerId -> storyViewCache.mark(viewerId, story.id, story.expiresAt) }
        _state.value = _state.value.copy(
            selectedStory = story,
            viewedStoryIds = _state.value.viewedStoryIds + story.id,
            overlay = NativeOverlay.StoryViewer,
            error = null,
            storySocialLoading = true,
            storyGateLoading = false,
        )
        if (!story.isHighlight) watchOwnStoryCount(story)
        val uid = profileId()
        storySocialJob = viewModelScope.launch {
            try {
                val social = withTimeout(12_000) { feed.backend.storySocial(uid, story) }
                if (profileId() == uid && _state.value.selectedStory?.id == story.id) _state.value = _state.value.copy(selectedStory =
                    if (story.isHighlight) social else _state.value.selectedStory!!.copy(likeCount = social.likeCount, liked = social.liked, highlighted = social.highlighted))
            } catch (cancelled: CancellationException) { if (cancelled !is TimeoutCancellationException) throw cancelled }
            catch (failure: Exception) {
                if (profileId() == uid && _state.value.selectedStory?.id == story.id && failure is tiome.denismedia.com.data.NativeApiException && failure.statusCode in setOf(403,404,410)) {
                    closeOverlay(); setError(failure.message ?: "Story could not be loaded")
                }
            } finally { if (profileId() == uid && _state.value.selectedStory?.id == story.id) _state.value = _state.value.copy(storySocialLoading = false) }
        }
        viewModelScope.launch {
            if (!story.isHighlight) runCatching { api.markStoryViewed(story.id, _state.value.profile) }
        }
    }

    fun openProfileHighlight(story: NativeStory) {
        _state.value = _state.value.copy(highlightStories = socialProfile.state.value.info?.highlights.orEmpty())
        openStory(story)
    }
    fun likeStory(story: NativeStory) {
        val uid = profileId(); if (uid.isBlank() || _state.value.storyLikeBusy || !story.isActive) return
        val wanted = !story.liked
        if (_state.value.selectedStory?.id != story.id) return
        _state.value = _state.value.copy(storyLikeBusy = true, selectedStory = story.copy(liked = wanted,
            likeCount = tiome.denismedia.com.data.nativePostLikeCount(story.likeCount, story.liked, wanted)))
        storyLikeJob = viewModelScope.launch {
            try {
                val result = feed.backend.likeStory(uid, story, wanted)
                if (profileId() == uid && _state.value.selectedStory?.id == story.id) _state.value = _state.value.copy(selectedStory =
                    _state.value.selectedStory!!.copy(liked = result.liked, likeCount = result.likeCount))
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { if (profileId() == uid && _state.value.selectedStory?.id == story.id) _state.value = _state.value.copy(selectedStory = story, error = "Hikaye beğenilemedi.") }
            finally { if (profileId() == uid) _state.value = _state.value.copy(storyLikeBusy = false) }
        }
    }
    fun highlightStory(story: NativeStory, title: String, done: (Boolean) -> Unit) {
        val uid = profileId(); if (uid != story.userId || _state.value.storyHighlightBusy || !story.isActive) return done(false)
        _state.value = _state.value.copy(storyHighlightBusy = true)
        storyHighlightJob = viewModelScope.launch {
            try {
                if (story.isHighlight) feed.backend.removeHighlight(uid, story) else feed.backend.highlightStory(uid, story, title.take(40))
                if (profileId() == uid) {
                    if (_state.value.selectedStory?.id == story.id) {
                        if (story.isHighlight) closeOverlay() else _state.value = _state.value.copy(selectedStory = _state.value.selectedStory!!.copy(highlighted = true))
                    }
                    socialProfile.refresh(); done(true)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { if (profileId() == uid) { setError("Öne çıkan hikaye kaydedilemedi."); done(false) } }
            finally { if (profileId() == uid) _state.value = _state.value.copy(storyHighlightBusy = false) }
        }
    }

    fun openStoryViewers(story: NativeStory) {
        if (story.userId != profileId() || !story.isActive || story.isHighlight) return
        storyViewersJob?.cancel()
        _state.value = _state.value.copy(selectedStory = story, selectedStoryViewers = null, overlay = NativeOverlay.StoryViewers, isLoading = true, error = null)
        watchOwnStoryCount(story)
        realtimeStoryViewers.listenViewers(story.id, ::applyLiveStoryViewers, {})
        storyViewersJob = viewModelScope.launch {
            runCatching { storyViewersLoader(story.id) }
                .onSuccess { viewers ->
                    if (isActive && _state.value.overlay == NativeOverlay.StoryViewers && _state.value.selectedStory?.id == story.id)
                        applyLiveStoryViewers(viewers)
                }
                .onFailure { error ->
                    if (!isActive || _state.value.overlay != NativeOverlay.StoryViewers || _state.value.selectedStory?.id != story.id || _state.value.selectedStoryViewers != null) return@onFailure
                    _state.value = _state.value.copy(isLoading = false)
                    setError("Görüntüleyenler yüklenemedi.")
                }
        }
    }

    fun closeStoryViewers() {
        storyViewersJob?.cancel()
        realtimeStoryViewers.closeViewers()
        _state.value = _state.value.copy(
            overlay = if (_state.value.selectedStory != null) NativeOverlay.StoryViewer else NativeOverlay.None,
            selectedStoryViewers = null,
            isLoading = false,
            error = null,
        )
    }

    fun saveStoryToGallery(story: NativeStory, onComplete: (Boolean) -> Unit) {
        val viewer = _state.value.profile ?: return onComplete(false)
        if (!story.isActive || story.mediaUrl.isBlank()) return onComplete(false)
        viewModelScope.launch {
            runCatching {
                tiome.denismedia.com.data.NativeDownloadedMedia.get(getApplication()).ensureFile(
                    "${viewer.id}|story", story.mediaUrl,
                    story.mediaContentType.ifBlank { if (story.isVideo) "video/mp4" else "image/jpeg" },
                    gallery = true, expiresAt = story.expiresAt,
                )
            }.onSuccess { onComplete(true) }.onFailure { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
                setError("Hikaye kaydedilemedi. Lütfen tekrar dene.")
                onComplete(false)
            }
        }
    }

    fun deleteOwnStory(story: NativeStory, onComplete: (Boolean) -> Unit) {
        val owner = _state.value.profile ?: return onComplete(false)
        if (story.userId != owner.id || story.id.isBlank()) return onComplete(false)
        viewModelScope.launch {
            runCatching { api.deleteStory(story) }.onSuccess {
                if (profileId() == owner.id) {
                    deletedStoryIds.add(story.id)
                    applyLiveStories(owner.id, emptyList())
                    runCatching { tiome.denismedia.com.data.NativeDownloadedMedia.get(getApplication()).remove("${owner.id}|story", story.mediaUrl,
                        story.mediaContentType.ifBlank { if (story.isVideo) "video/mp4" else "image/jpeg" }) }
                    runCatching { media.deleteStoryMedia(owner.id, story.mediaPath) }
                }
                onComplete(true)
            }.onFailure { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
                setError("Hikaye silinemedi. Lütfen tekrar dene.")
                onComplete(false)
            }
        }
    }

    fun reportStory(story: NativeStory, reason: String, details: String, onComplete: (Boolean, String) -> Unit) {
        val viewer = _state.value.profile ?: return onComplete(false, "")
        if (story.userId == viewer.id || !story.isActive || details.isBlank()) return onComplete(false, "")
        viewModelScope.launch {
            runCatching { api.reportStory(viewer, story, reason, details.trim().take(500)) }
                .onSuccess { onComplete(true, it) }
                .onFailure { error ->
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    setError("Şikayet gönderilemedi. Lütfen tekrar dene.")
                    onComplete(false, "")
                }
        }
    }

    private fun watchOwnStoryCount(story: NativeStory) {
        if (story.userId != profileId()) return
        val uid = profileId()
        realtimeStoryViewers.listenCount(story.id) { count ->
            val current = _state.value
            if (profileId() != uid || current.selectedStory?.id != story.id) return@listenCount
            val updated = current.selectedStory.copy(viewCount = maxOf(current.selectedStory.viewCount, count))
            _state.value = current.copy(selectedStory = updated,
                stories = current.stories.map { if (it.id == story.id) it.copy(viewCount = maxOf(it.viewCount, count)) else it },
                selectedStoryViewers = current.selectedStoryViewers?.copy(viewCount = maxOf(current.selectedStoryViewers.viewCount, count)))
        }
    }

    private fun applyLiveStoryViewers(incoming: NativeStoryViewers) {
        val current = _state.value
        val story = current.selectedStory ?: return
        if (current.overlay != NativeOverlay.StoryViewers || story.id != incoming.storyId || story.userId != profileId()) return
        val viewers = mergeNativeStoryViewers(current.selectedStoryViewers, incoming)
        val merged = viewers.copy(viewCount = maxOf(story.viewCount, viewers.viewCount))
        _state.value = current.copy(selectedStoryViewers = merged,
            selectedStory = story.copy(viewCount = maxOf(story.viewCount, merged.viewCount)), isLoading = false, error = null)
    }

    fun publishStory(uri: Uri, text: String, onComplete: (Boolean) -> Unit = {}) {
        val owner = _state.value.profile ?: return
        if (_state.value.isSending) return
        _state.value = _state.value.copy(isSending = true, error = null)
        viewModelScope.launch {
            runCatching {
                val uploaded = media.uploadStoryUri(owner.id, uri)
                val story = NativeStory(
                    id = newNativeId("story"),
                    userId = owner.id,
                    userName = owner.displayName,
                    userPhoto = owner.primaryImage,
                    mediaUrl = uploaded.url,
                    mediaPath = uploaded.path,
                    mediaContentType = uploaded.contentType,
                    type = if (uploaded.messageType == "video") "video" else "image",
                    text = text.trim().take(500),
                    createdAt = System.currentTimeMillis(),
                    expiresAt = System.currentTimeMillis() + 24L * 60L * 60L * 1000L,
                    viewCount = 0,
                )
                api.saveStory(story)
                story
            }.onSuccess { story ->
                applyLiveStories(owner.id, listOf(story))
                _state.value = _state.value.copy(
                    overlay = if (_state.value.overlay == NativeOverlay.StoryComposer) NativeOverlay.None else _state.value.overlay,
                    isSending = false,
                )
                onComplete(true)
            }.onFailure { error ->
                _state.value = _state.value.copy(isSending = false)
                setError("Hikaye yüklenemedi")
                onComplete(false)
            }
        }
    }

    fun recordPremiumPurchase(purchase: NativePremiumPurchase, onComplete: (Boolean) -> Unit = {}) {
        val current = _state.value.profile ?: return
        if (!purchase.purchased || _state.value.premiumVerifying) return
        _state.value = _state.value.copy(premiumVerifying = true)
        viewModelScope.launch {
            runCatching { api.savePremiumPurchase(current.id, purchase) }
                .onSuccess {
                    if (profileId() == current.id) {
                        val updated = _state.value.profile!!.copy(isPremium = true)
                        profileCache.write(updated)
                        _state.value = _state.value.copy(profile = updated, dailyUsage = null, premiumVerifying = false)
                        refreshDailyUsage()
                        onComplete(true)
                    }
                }.onFailure {
                    if (profileId() == current.id) { _state.value = _state.value.copy(premiumVerifying = false); setError("Google Play satın alma tamamlanmadı."); onComplete(false) }
                }
        }
    }

    fun searchUsers(query: String) {
        viewModelScope.launch {
            runCatching { usernameSearcher(query) }
                .onSuccess { matches -> _state.value = _state.value.copy(usernameSearch = matches) }
                .onFailure { setError("Kullanıcı adı kontrol edilemedi.") }
        }
    }

    fun checkUsernameAvailability(username: String) {
        val normalized = username.trim().removePrefix("@").lowercase(Locale.ROOT).take(10)
        val valid = Regex("^[a-z][a-z0-9._]{1,9}$").matches(normalized)
        if (!valid) {
            _state.value = _state.value.copy(
                usernameAvailability = if (normalized.isBlank()) NativeUsernameAvailability.Idle else NativeUsernameAvailability.Invalid,
                usernameAvailabilityFor = normalized,
            )
            return
        }
        _state.value = _state.value.copy(
            usernameAvailability = NativeUsernameAvailability.Checking,
            usernameAvailabilityFor = normalized,
        )
        viewModelScope.launch {
            runCatching { api.isUsernameAvailable(normalized) }
                .onSuccess { available ->
                    if (_state.value.usernameAvailabilityFor == normalized) {
                        _state.value = _state.value.copy(
                            usernameAvailability = if (available) NativeUsernameAvailability.Available else NativeUsernameAvailability.Taken,
                        )
                    }
                }
                .onFailure {
                    if (_state.value.usernameAvailabilityFor == normalized) {
                        _state.value = _state.value.copy(usernameAvailability = NativeUsernameAvailability.Error)
                    }
                }
        }
    }

    fun saveProfile(profile: NativeProfile, pendingPhoto: Uri? = null, faceReceipt: tiome.denismedia.com.data.NativeFaceReceipt? = null) {
        val completingOnboarding = _state.value.root == NativeRoot.Onboarding
        _state.value = _state.value.copy(isSending = true)
        viewModelScope.launch {
            runCatching {
                if (completingOnboarding) {
                    require(pendingPhoto != null && faceReceipt?.isCurrent(profile.id) == true) { "verification_required" }
                }
                var uploadedPath = ""
                val saved = pendingPhoto?.let { uri ->
                    val uploaded = media.uploadProfileImage(profile.id, uri)
                    uploadedPath = uploaded.path
                    profile.copy(images = listOf(uploaded.url) + profile.images.filterNot { it == uploaded.url })
                } ?: profile
                if (completingOnboarding) {
                    tiome.denismedia.com.data.NativeFaceVerification().complete(getApplication(), saved, pendingPhoto!!, faceReceipt!!, uploadedPath)
                } else { api.saveProfile(saved); saved }
            }.onSuccess { saved ->
                    profileCache.write(saved)
                    _state.value = _state.value.copy(
                        profile = saved,
                        root = NativeRoot.Home,
                        overlay = NativeOverlay.None,
                        isSending = false,
                        error = null,
                    )
                    refresh()
                    if (completingOnboarding) refreshDailyUsage(offer = true)
                }
                .onFailure { error ->
                    _state.value = _state.value.copy(isSending = false)
                    setError(if (completingOnboarding) tiome.denismedia.com.ui.nativeFaceErrorLabel(error.message.orEmpty()) else "Profil güncellenirken bir hata oluştu")
                }
        }
    }

    fun saveProfileWithPhotos(profile: NativeProfile, pendingPhotos: List<Uri>) {
        _state.value = _state.value.copy(isSending = true)
        viewModelScope.launch {
            runCatching {
                val uploadedUrls = pendingPhotos.take((4 - profile.images.size).coerceAtLeast(0)).map { uri ->
                    media.uploadProfileImage(profile.id, uri).url
                }
                val saved = profile.copy(images = (profile.images + uploadedUrls).distinct().take(4))
                require(saved.images.isNotEmpty()) { "Ana profil fotoğrafı gerekli." }
                api.saveProfile(saved)
                saved
            }.onSuccess { saved ->
                profileCache.write(saved)
                _state.value = _state.value.copy(
                    profile = saved,
                    root = NativeRoot.Home,
                    overlay = NativeOverlay.None,
                    isSending = false,
                    error = null,
                )
                refresh()
            }.onFailure {
                _state.value = _state.value.copy(isSending = false)
                setError("Profil güncellenirken bir hata oluştu")
            }
        }
    }

    fun createEmptyOnboardingProfile(name: String, username: String, gender: String, interestedIn: String): NativeProfile {
        val session = _state.value.session ?: error("Oturum bulunamadı")
        return NativeProfile(
            id = session.uid,
            name = name.trim().ifBlank { session.displayName.ifBlank { "Tiome" } },
            username = username.trim().removePrefix("@").lowercase().take(10),
            age = 18,
            bio = "",
            images = emptyList(),
            interests = emptyList(),
            gender = gender,
            interestedIn = interestedIn,
            distanceKm = null,
            location = null,
            email = session.email,
            isPremium = false,
            isDiscoveryHidden = false,
            globalDiscoveryEnabled = false,
            online = true,
            updatedAt = System.currentTimeMillis(),
        )
    }

    private fun bootstrap(firebaseUser: FirebaseUser) {
        bootstrapJob?.cancel(); profileContentJob?.cancel()
        val session = NativeSession(
            uid = firebaseUser.uid,
            email = firebaseUser.email.orEmpty(),
            displayName = firebaseUser.displayName.orEmpty(),
        )
        val ticket = bootstrapFence.begin(session.uid)
        fun current(): Boolean = bootstrapFence.current(ticket, session.uid, auth.currentUser?.uid)
        _state.value = _state.value.copy(root = NativeRoot.Splash, session = session, isLoading = true, error = null)
        servedDiscoveryIds.addAll(discoveryCache.read(session.uid))
        val cachedProfile = profileCache.read(session.uid)?.let(::resetDailyLimitsIfNeeded)
        if (cachedProfile != null) {
            showCachedHome(cachedProfile)
            profileContentJob = viewModelScope.launch {
                refreshSwipeHistory(cachedProfile.id, ::current)
                currentCoroutineContext().ensureActive()
                if (current()) refreshContent(cachedProfile, initial = true)
            }
        }
        bootstrapJob = viewModelScope.launch {
            var retryDelayMs = 1_500L
            while (isActive && current()) {
                val result = try { Result.success(api.currentProfileOrNull()) } catch (error: Exception) {
                    currentCoroutineContext().ensureActive()
                    Result.failure(error)
                }
                if (!current()) return@launch
                if (result.isSuccess) {
                    val profile = result.getOrNull()
                    if (profile == null) {
                        if (cachedProfile == null) {
                            _state.value = _state.value.copy(root = NativeRoot.Onboarding, profile = null, isLoading = false, error = null)
                        }
                    } else {
                        val fetched = resetDailyLimitsIfNeeded(profile)
                        val previousProfile = _state.value.profile?.takeIf { it.id == fetched.id }
                        val currentProfile = previousProfile?.let { previous ->
                            mergeNativeAccountProfile(previous, fetched).let { merged ->
                                if (pendingGps != null) merged.copy(location = previous.location) else merged
                            }
                        } ?: fetched
                        profileCache.write(currentProfile)
                        showCachedHome(currentProfile)
                        if (cachedProfile == null) {
                            profileContentJob?.cancel()
                            profileContentJob = viewModelScope.launch {
                                refreshSwipeHistory(currentProfile.id, ::current)
                                currentCoroutineContext().ensureActive()
                                if (current()) refreshContent(currentProfile, initial = true)
                            }
                        }
                        else if (previousProfile != null && nativeDiscoveryFingerprint(previousProfile) != nativeDiscoveryFingerprint(currentProfile)) {
                            discoveryRefillJob?.cancel()
                            resetDiscoveryPaging()
                            refreshDiscoveryOnly(currentProfile, 10, replace = true)
                        }
                    }
                    return@launch
                }

                if (cachedProfile != null) return@launch
                // Existing account data is still being recovered. Keep a clear
                // loading surface instead of incorrectly treating it as absent.
                _state.value = _state.value.copy(
                    root = NativeRoot.ProfileRecovery,
                    profile = null,
                    isLoading = true,
                    error = null,
                )
                delay(retryDelayMs)
                retryDelayMs = (retryDelayMs * 2L).coerceAtMost(8_000L)
            }
        }
    }

    private fun resetDailyLimitsIfNeeded(profile: NativeProfile): NativeProfile = profile

    private fun showCachedHome(profile: NativeProfile) {
        val cachedChats = chatCache.readChatList(profile.id)
        _state.value = _state.value.copy(
            root = NativeRoot.Home,
            profile = profile,
            chats = chatCache.visibleChats(profile.id, if (_state.value.chats.isEmpty()) cachedChats else _state.value.chats),
            hiddenChatUserIds = chatCache.hiddenChats(profile.id).values.mapTo(hashSetOf()) { it.otherUserId },
            discovery = if (_state.value.discovery.isEmpty()) discoveryCache.readDeck(profile, servedDiscoveryIds) else _state.value.discovery,
            isLoading = false,
        )
        _state.value = _state.value.copy(viewedStoryIds = storyViewCache.activeIds(profile.id))
        startAccountRealtime(profile.id)
        if (inboxUid != profile.id) {
            inboxUid = profile.id
            inboxMessages = cachedChats.map { it.lastMessage }
            realtimeChat.listenInbox(profile.id, { messages ->
                if (_state.value.profile?.id == profile.id) updateInbox(messages)
            }, { /* Cached rows remain usable during a transient live connection failure. */ })
        }
        NativePushRegistrar.registerCurrentUser(getApplication<Application>().applicationContext)
        calls.listenIncoming(profile.id)
        refreshDailyUsage(offer = true)
        val notificationCallId = pendingNotificationCallId
        if (notificationCallId.isNotBlank()) {
            viewModelScope.launch {
                runCatching {
                    calls.openIncoming(notificationCallId, profile.id)
                    if (pendingNotificationAnswer && _state.value.activeCall?.callId == notificationCallId) {
                        pendingNotificationAnswer = false; pendingNotificationCallId = ""
                        NativeCallSession.answerIncoming(getApplication(), notificationCallId, profile.id).await()
                    }
                }
            }
        }
    }

    private fun knownInteractionProfiles(): List<NativeProfile> = with(_state.value) { matches + likedYou + likedProfiles + passedProfiles + discovery + usernameSearch }

    private suspend fun refreshSwipeHistory(uid: String, current: () -> Boolean) {
        val revision = swipeHistoryRevision
        val result = runCatching { api.loadProcessedDiscoveryIds(uid) }
        currentCoroutineContext().ensureActive()
        if (!current() || revision != swipeHistoryRevision) return
        result.onSuccess { ids ->
            servedDiscoveryIds.clear()
            servedDiscoveryIds.addAll(ids)
            discoveryCache.write(uid, ids)
            _state.value = _state.value.copy(discovery = _state.value.discovery.filterNot { it.id in ids })
        }
    }

    private fun scheduleInteractionRefresh(uid: String) {
        if (profileId() != uid) return
        val revision = ++accountInteractionRevision
        accountInteractionJob?.cancel()
        accountInteractionJob = viewModelScope.launch {
            delay(150L)
            runCatching { api.loadInteractions(uid, knownInteractionProfiles()) }.onSuccess {
                if (isActive && revision == accountInteractionRevision) applyInteractions(uid, it)
            }
        }
    }

    private fun applyInteractions(uid: String, value: NativeInteractions) {
        if (profileId() != uid) return
        unfilteredInteractions = value
        val blocked = _state.value.blockedUsers.mapTo(hashSetOf()) { it.toId }
        val filtered = value.copy(likedYou = value.likedYou.filterNot { it.id in blocked }, matches = value.matches.filterNot { it.id in blocked }, likedProfiles = value.likedProfiles.filterNot { it.id in blocked }, passedProfiles = value.passedProfiles.filterNot { it.id in blocked })
        _state.value = _state.value.copy(likedYou = filtered.likedYou, matches = filtered.matches, likedProfiles = filtered.likedProfiles, passedProfiles = filtered.passedProfiles)
        accountCache.saveInteractions(uid, value)
    }

    private fun applyLiveBlocks(uid: String, blocks: List<NativeBlock>) {
        if (profileId() != uid) return
        val oldIds = _state.value.blockedUsers.mapTo(hashSetOf()) { it.toId }
        blocksFreshAt = System.currentTimeMillis()
        val ids = blocks.mapTo(hashSetOf()) { it.toId }
        _state.value = _state.value.copy(blockedUsers = blocks, chats = _state.value.chats.filterNot { it.otherUserId in ids }, matches = _state.value.matches.filterNot { it.id in ids }, likedYou = _state.value.likedYou.filterNot { it.id in ids }, discovery = _state.value.discovery.filterNot { it.id in ids }, isLoading = if (_state.value.overlay == NativeOverlay.BlockedAccounts) false else _state.value.isLoading)
        accountCache.saveBlocks(uid, blocks)
        unfilteredInteractions?.let { applyInteractions(uid, it) }
        if (oldIds.any { it !in ids }) updateInbox(emptyList())
    }

    private fun startAccountRealtime(uid: String) {
        if (accountRealtimeUid == uid) return
        accountRealtimeUid = uid
        unfilteredInteractions = null
        accountCache.blocks(uid)?.let { applyLiveBlocks(uid, it); blocksFreshAt = 0L }
        accountCache.interactions(uid)?.let { applyInteractions(uid, it) }
        accountRealtime.listen(uid,
            onInteractionsChanged = { scheduleInteractionRefresh(uid) },
            onBlocks = { if (profileId() == uid) { accountBlocksRevision++; applyLiveBlocks(uid, it) } },
            onProfile = { applyLiveProfile(uid, it) },
        )
        realtimeStories.listen({ applyLiveStories(uid, it) }, { ids ->
            if (profileId() == uid) {
                deletedStoryIds.addAll(ids)
                // Only identifiers, never media downloads; retain deletion fencing for this signed-in session.
                applyLiveStories(uid, emptyList())
            }
        }, {})
        storyExpiryJob?.cancel()
        storyExpiryJob = viewModelScope.launch {
            while (isActive && profileId() == uid) { delay(5_000L); applyLiveStories(uid, emptyList()) }
        }
    }

    private fun applyLiveProfile(uid: String, incoming: NativeProfile) {
        val current = _state.value.profile ?: return
        if (current.id != uid) return
        val merged = mergeNativeAccountProfile(current, incoming).let {
            val gps = if (pendingGps != null) it.copy(location = current.location) else it
            if (_state.value.discoverySettingsSaving || _state.value.discoveryFilterRefreshing)
                gps.copy(interestedIn = current.interestedIn, maxDistance = current.maxDistance,
                    globalDiscoveryEnabled = current.globalDiscoveryEnabled)
            else gps
        }
        if (merged != current) {
            _state.value = _state.value.copy(profile = merged,
                selectedProfile = if (_state.value.selectedProfile?.id == uid) merged else _state.value.selectedProfile)
            profileCache.write(merged)
            if (nativeDiscoveryFingerprint(current) != nativeDiscoveryFingerprint(merged) &&
                !_state.value.discoverySettingsSaving && !_state.value.discoveryFilterRefreshing) viewModelScope.launch {
                discoveryRefillJob?.cancel()
                resetDiscoveryPaging()
                refreshDiscoveryOnly(merged, 10, replace = true)
            }
        }
    }

    private fun applyLiveStories(uid: String, incoming: List<NativeStory>) {
        if (profileId() != uid) return
        val current = _state.value
        val stories = mergeNativeStories(current.stories, incoming, deletedStoryIds, System.currentTimeMillis())
        val selected = current.selectedStory?.takeIf { it.id !in deletedStoryIds && it.isActive }
            ?.let { story -> stories.find { it.id == story.id } ?: story }
        val storyClosed = current.selectedStory != null && selected == null
        if (storyClosed) { realtimeStoryViewers.close(); storyViewersJob?.cancel() }
        _state.value = current.copy(stories = stories, selectedStory = selected,
            overlay = if (storyClosed && current.overlay in setOf(NativeOverlay.StoryViewer, NativeOverlay.StoryViewers)) NativeOverlay.None else current.overlay,
            selectedStoryViewers = if (storyClosed) null else current.selectedStoryViewers,
            isLoading = if (storyClosed) false else current.isLoading)
    }

    private suspend fun refreshContent(profile: NativeProfile, initial: Boolean) {
        currentCoroutineContext().ensureActive()
        val seedSize = if (initial || _state.value.discovery.isEmpty()) 10 else (10 - _state.value.discovery.size).coerceIn(1, 10)
        val firstStage = coroutineScope {
            val discoveryRequest = async { runCatching { loadDiscoveryBatchSerialized(profile, seedSize, revalidate = initial) } }
            val storiesRequest = async { runCatching { api.loadStories() } }
            discoveryRequest.await() to storiesRequest.await()
        }
        currentCoroutineContext().ensureActive()
        if (_state.value.profile?.id != profile.id) return
        val discoveryResult = firstStage.first
        val storiesResult = firstStage.second
        val discoveryBatch = discoveryResult.getOrNull()?.takeIf {
            _state.value.profile?.let(::nativeDiscoveryFingerprint) == nativeDiscoveryFingerprint(profile)
        }
        val incoming = discoveryBatch?.profiles.orEmpty()
        _state.value = _state.value.copy(
            discovery = if (discoveryBatch == null) _state.value.discovery else if (initial) mergeDiscoveryDeck(emptyList(), incoming) else mergeDiscoveryDeck(_state.value.discovery, incoming),
            error = null,
        )
        if (discoveryBatch != null) publishDiscoveryExhaustion()
        storiesResult.getOrNull()?.let { applyLiveStories(profile.id, it) }
        if (discoveryBatch != null) discoveryCache.writeDeck(profile, _state.value.discovery)
        if (_state.value.discovery.size < 10 && !discoveryEndReached) _state.value.profile?.let(::scheduleDiscoveryRefill)

        delay(90L)
        val messagesResult = runCatching { api.loadMessagesForUser(profile.id) }
        currentCoroutineContext().ensureActive()
        if (_state.value.profile?.id != profile.id) return
        messagesResult.getOrNull()?.let(::updateInbox)

        delay(90L)
        val interactionRevision = accountInteractionRevision
        val interactionsResult = runCatching { api.loadInteractions(profile.id, knownInteractionProfiles()) }
        currentCoroutineContext().ensureActive()
        if (_state.value.profile?.id != profile.id) return
        if (interactionRevision == accountInteractionRevision) interactionsResult.getOrNull()?.let { applyInteractions(profile.id, it) }

        val results = listOf(discoveryResult, storiesResult, messagesResult, interactionsResult)
        val allFailed = results.all { it.isFailure }
        val firstError = results.firstNotNullOfOrNull { it.exceptionOrNull() }
        if (allFailed) _state.value = _state.value.copy(error = "Veri kaynakları yanıt vermedi.")
        if (!allFailed && firstError != null && _state.value.discovery.isEmpty() && _state.value.stories.isEmpty() && _state.value.chats.isEmpty()) {
            setError("Veri kaynakları yanıt vermedi.")
        }
    }

    private suspend fun refreshDiscoveryOnly(viewer: NativeProfile, limit: Int, replace: Boolean = false): Boolean {
        return runCatching { loadDiscoveryBatchSerialized(viewer, limit, revalidate = replace) }
            .map { batch ->
                if (_state.value.profile?.let(::nativeDiscoveryFingerprint) != nativeDiscoveryFingerprint(viewer)) return@map false
                _state.value = _state.value.copy(
                    discovery = mergeDiscoveryDeck(if (replace) emptyList() else _state.value.discovery, batch.profiles),
                    error = null,
                )
                publishDiscoveryExhaustion()
                discoveryCache.writeDeck(viewer, _state.value.discovery)
                if (_state.value.discovery.size < 10 && !discoveryEndReached) scheduleDiscoveryRefill(viewer)
                true
            }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it else setError("Veri kaynakları yanıt vermedi.") }
            .getOrDefault(false)
    }

    private fun scheduleDiscoveryRefill(viewer: NativeProfile) {
        if (viewer.id.isBlank() || discoveryEndReached || _state.value.discovery.size >= 10) return
        if (discoveryRefillJob?.isActive == true) return
        discoveryRefillJob = viewModelScope.launch { refillDiscoveryDeck(viewer) }
    }

    private suspend fun refillDiscoveryDeck(viewer: NativeProfile) {
        var pagesSinceRest = 0
        while (
            _state.value.profile?.id == viewer.id &&
            _state.value.discovery.size < 10 &&
            !discoveryEndReached
        ) {
            val result = runCatching { loadDiscoveryBatchSerialized(_state.value.profile ?: viewer, 1) }
            if (result.isFailure) {
                if (result.exceptionOrNull() is kotlinx.coroutines.CancellationException) throw result.exceptionOrNull()!!
                setError("Veri kaynakları yanıt vermedi.")
                return
            }
            val batch = result.getOrThrow()
            _state.value = _state.value.copy(
                discovery = mergeDiscoveryDeck(_state.value.discovery, batch.profiles),
            )
            publishDiscoveryExhaustion()
            discoveryCache.writeDeck(_state.value.profile ?: viewer, _state.value.discovery)
            pagesSinceRest += 1
            if (_state.value.discovery.size < 10 && !discoveryEndReached && batch.profiles.isEmpty()) {
                if (pagesSinceRest >= 6) {
                    delay(450L)
                    pagesSinceRest = 0
                } else {
                    delay(80L)
                }
            }
        }
    }

    private suspend fun loadDiscoveryBatchSerialized(viewer: NativeProfile, limit: Int, revalidate: Boolean = false): NativeDiscoveryBatch =
        discoveryLoadMutex.withLock {
            if (discoveryEndReached) {
                return@withLock NativeDiscoveryBatch(emptyList(), discoveryCursor, endReached = true)
            }
            val excludedIds = buildSet {
                addAll(servedDiscoveryIds)
                addAll(pendingSwipeIds)
                if (!revalidate) addAll(_state.value.discovery.map { it.id })
            }
            val revision = discoveryRevision
            val fingerprint = nativeDiscoveryFingerprint(viewer)
            discoveryResultFingerprint = null
            _state.value = _state.value.copy(discoveryExhaustedFor = null)
            val batch = discoveryBatchLoader(viewer, limit, discoveryGeoCursor, excludedIds)
            if (revision != discoveryRevision || _state.value.profile?.let(::nativeDiscoveryFingerprint) != fingerprint)
                throw kotlinx.coroutines.CancellationException("Obsolete discovery page.")
            discoveryCursor = batch.nextCursor
            discoveryGeoCursor = batch.geoCursor
            discoveryEndReached = batch.endReached
            discoveryResultFingerprint = fingerprint
            batch
        }

    private suspend fun resetDiscoveryPaging() {
        discoveryLoadMutex.withLock {
            discoveryCursor = 0L
            discoveryGeoCursor = ""
            discoveryRevision++
            discoveryEndReached = false
            discoveryResultFingerprint = null
            _state.value = _state.value.copy(discoveryExhaustedFor = null)
        }
    }

    private fun publishDiscoveryExhaustion() {
        val current = _state.value
        val fingerprint = current.profile?.let(::nativeDiscoveryFingerprint)
        _state.value = current.copy(discoveryExhaustedFor = fingerprint.takeIf {
            discoveryEndReached && discoveryResultFingerprint == it && pendingSwipeIds.isEmpty()
        })
    }

    private fun mergeDiscoveryDeck(current: List<NativeProfile>, incoming: List<NativeProfile>): List<NativeProfile> {
        val currentVisible = current.filter { it.id !in servedDiscoveryIds && it.id !in pendingSwipeIds }.distinctBy { it.id }
        val currentHead = currentVisible.firstOrNull()
        val tail = (currentVisible.drop(1) + incoming)
            .filter { it.id !in servedDiscoveryIds && it.id !in pendingSwipeIds && it.id != currentHead?.id }
            .distinctBy { it.id }
            .sortedWith(compareBy<NativeProfile> { it.distanceKm ?: Double.MAX_VALUE }.thenByDescending { it.updatedAt })
        return (listOfNotNull(currentHead) + tail).take(10)
    }

    private fun onMessageSent(message: NativeChatMessage) {
        if (message.senderId != profileId()) return
        updateInbox(listOf(message))
        viewModelScope.launch { runCatching { api.notifyChatMessage(message) } }
    }

    private fun updateInbox(incoming: List<NativeChatMessage>) {
        val profile = _state.value.profile ?: return
        incoming.filter { it.senderId == profile.id || it.receiverId == profile.id }.groupBy { it.chatId }.forEach { (chatId, messages) ->
            if (chatId.isNotBlank()) cacheMessageDeltas(profile.id, chatId, messages)
        }
        inboxMessages = mergeNativeMessages(inboxMessages, incoming)
            .filter { it.senderId == profile.id || it.receiverId == profile.id }.takeLast(600)
        val identities = _state.value.matches + _state.value.likedProfiles + _state.value.usernameSearch + listOfNotNull(_state.value.selectedProfile)
        val blocked = _state.value.blockedUsers.mapTo(hashSetOf()) { it.toId }
        val previous = (chatCache.readChatList(profile.id) + _state.value.chats).associateBy { it.chatId }.values.toList()
        val all = nativeChatSummaries(profile.id, previous, inboxMessages, identities).filterNot { it.otherUserId in blocked }
        val summaries = chatCache.visibleChats(profile.id, all)
        val hiddenIds = chatCache.hiddenChats(profile.id).values.mapTo(hashSetOf()) { it.otherUserId }
        if (summaries != _state.value.chats || hiddenIds != _state.value.hiddenChatUserIds) {
            _state.value = _state.value.copy(chats = summaries, hiddenChatUserIds = hiddenIds,
                selectedChat = summaries.find { it.chatId == _state.value.selectedChat?.chatId } ?: _state.value.selectedChat)
        }
        chatCache.writeChatList(profile.id, all)
        val selected = _state.value.selectedChat
        if (selected != null && _state.value.overlay == NativeOverlay.Chat) {
            val deltas = incoming.filter { it.chatId == selected.chatId }
            if (deltas.isNotEmpty()) mergeRealtimeMessages(deltas)
        }
    }

    private fun replaceMessage(updated: NativeChatMessage) {
        val messages = _state.value.messages.map { if (it.id == updated.id) updated else it }
        publishChatMessages(messages)
        cacheSelectedMessages(messages)
        updateInbox(listOf(updated))
    }

    private fun publishChatMessages(messages: List<NativeChatMessage>, clearLoading: Boolean = false) {
        val current = _state.value
        val departing = if (current.overlay == NativeOverlay.Chat)
            tiome.denismedia.com.data.nativeMessagesBeginningDissolve(current.messages, messages, current.profile?.id.orEmpty())
            else emptyMap()
        _state.value = current.copy(messages = messages, dissolvingMessages = (current.dissolvingMessages + departing).entries.toList().takeLast(24).associate { it.toPair() },
            isLoading = if (clearLoading) false else current.isLoading, error = if (clearLoading) null else current.error)
        if (departing.isNotEmpty()) {
            val chatId = current.selectedChat?.chatId.orEmpty()
            viewModelScope.launch {
                // Off-screen rows have no composable callback; don't retain their old content.
                delay(1_000L)
                departing.forEach { (id, original) ->
                    if (_state.value.selectedChat?.chatId == chatId && _state.value.dissolvingMessages[id] == original)
                        finishMessageDissolve(chatId, id)
                }
            }
        }
    }

    fun finishMessageDissolve(chatId: String, messageId: String) {
        if (_state.value.selectedChat?.chatId == chatId && messageId in _state.value.dissolvingMessages)
            _state.value = _state.value.copy(dissolvingMessages = _state.value.dissolvingMessages - messageId)
    }

    private fun mergeRealtimeMessages(incoming: List<NativeChatMessage>) {
        if (_state.value.overlay != NativeOverlay.Chat) return
        val selected = _state.value.selectedChat ?: return
        if (selected.chatId.isBlank()) return
        val merged = mergeMessages(_state.value.messages, incoming.filter { it.chatId == selected.chatId })
        if (merged == _state.value.messages) return
        publishChatMessages(merged, clearLoading = true)
        cacheSelectedMessages(merged)
        syncChatProgress(merged)
        markIncomingMessagesRead(merged)
    }

    private fun markIncomingMessagesRead(messages: List<NativeChatMessage>) {
        val viewerUid = _state.value.profile?.id ?: return
        val selectedChatId = _state.value.selectedChat?.chatId ?: return
        val unread = messages.filter {
            it.chatId == selectedChatId && it.receiverId == viewerUid && !it.read && markingReadIds.add(it.id)
        }
        if (unread.isEmpty()) return
        val now = System.currentTimeMillis()
        val unreadIds = unread.mapTo(hashSetOf()) { it.id }
        _state.value = _state.value.copy(
            messages = _state.value.messages.map { message ->
                if (message.id in unreadIds) message.copy(read = true, readAt = now, serverUpdatedAt = now) else message
            },
        )
        cacheSelectedMessages(_state.value.messages)
        updateInbox(_state.value.messages.filter { it.id in unreadIds })
        viewModelScope.launch {
            runCatching { withTimeout(10_000L) { realtimeChat.markRead(unread, viewerUid, now) } }
            unread.chunked(3).forEach { batch -> coroutineScope { batch.map { message -> async { runCatching { api.markMessageRead(message.id, now) } } }.forEach { it.await() } } }
            markingReadIds.removeAll(unreadIds)
        }
    }

    private fun cacheSelectedMessages(messages: List<NativeChatMessage>) {
        val uid = _state.value.profile?.id ?: return
        val chatId = _state.value.selectedChat?.chatId ?: return
        cacheMessageDeltas(uid, chatId, messages)
    }

    private fun cacheMessageDeltas(uid: String, chatId: String, messages: List<NativeChatMessage>) {
        val key = "$uid|$chatId"
        val previous = cachedMessageVersions[key].orEmpty()
        val changed = messages.filter { it != previous[it.id] }
        if (changed.isEmpty()) return
        val combined = previous + messages.associateBy { it.id }
        val cutoff = combined.values.filter { it.systemEvent == "chat_cleared" }.maxOfOrNull { maxOf(it.timestamp, it.clearBefore) } ?: 0L
        cachedMessageVersions[key] = combined.filterValues { it.systemEvent == "chat_cleared" || it.timestamp >= cutoff }
        while (cachedMessageVersions.size > 4) cachedMessageVersions.remove(cachedMessageVersions.keys.first())
        viewModelScope.launch { runCatching { chatCache.writeMessages(uid, chatId, changed) } }
    }

    private fun syncChatProgress(messages: List<NativeChatMessage>) {
        val profile = _state.value.profile ?: return
        val chat = _state.value.selectedChat ?: return
        val visibleCount = messages.count { message ->
            message.id.isNotBlank() && !message.id.startsWith("empty-") && message.deletedFor.none { it == profile.id }
        }.coerceAtMost(30)
        val previous = profile.chatProgress[chat.otherUserId] ?: 0
        if (visibleCount <= previous) return
        val updated = profile.copy(chatProgress = profile.chatProgress + (chat.otherUserId to visibleCount))
        _state.value = _state.value.copy(profile = updated)
        profileCache.write(updated)
        viewModelScope.launch {
            runCatching { api.updateChatProgress(updated.id, updated.chatProgress) }
        }
    }

    private fun mergeMessages(first: List<NativeChatMessage>, second: List<NativeChatMessage>): List<NativeChatMessage> =
        mergeNativeMessages(first, second)

    private fun receiverFor(chat: NativeChatSummary): NativeProfile = NativeProfile(
        id = chat.otherUserId,
        name = chat.otherName,
        username = "",
        age = 0,
        bio = "",
        images = listOf(chat.otherPhoto).filter { it.isNotBlank() },
        interests = emptyList(),
        gender = "",
        interestedIn = "",
        distanceKm = null,
        location = null,
        email = "",
        isPremium = false,
        isDiscoveryHidden = false,
        globalDiscoveryEnabled = false,
        online = false,
        updatedAt = 0,
    )

    private fun updateOverlay(overlay: NativeOverlay) {
        _state.value = _state.value.copy(overlay = overlay, error = null)
    }

    private fun setLoading(loading: Boolean) {
        _state.value = _state.value.copy(isLoading = loading)
    }

    private fun setError(message: String) {
        _state.value = _state.value.copy(error = message)
    }

    private fun profileId(): String = _state.value.profile?.id.orEmpty()

}
