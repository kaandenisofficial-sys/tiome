package tiome.denismedia.com

import android.os.SystemClock

import android.content.Context
import android.app.ActivityManager
import android.media.AudioManager
import android.media.AudioFocusRequest
import android.media.AudioAttributes
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import org.webrtc.AudioSource
import org.webrtc.VideoSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.RTCStatsReport
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoTrack
import tiome.denismedia.com.data.NativeIceServer
import tiome.denismedia.com.data.NativeProfile
import tiome.denismedia.com.data.newNativeId
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class NativeCallUiState(
    val callId: String,
    val peerId: String,
    val peerName: String,
    val peerPhoto: String,
    val type: String,
    val status: String,
    val incoming: Boolean,
    val quickMatchSessionId: String = "",
    val localVideoTrack: VideoTrack? = null,
    val remoteVideoTrack: VideoTrack? = null,
    val microphoneMuted: Boolean = false,
    val cameraOff: Boolean = false,
    val speakerOn: Boolean = true,
    val error: String = "",
    val connectedAtElapsed: Long = 0L,
)

private data class NativeCallSignal(
    val id: String,
    val by: String,
    val byName: String,
    val byPhoto: String,
    val to: String,
    val type: String,
    val status: String,
    val offerType: String,
    val offerSdp: String,
    val answerType: String,
    val answerSdp: String,
    val timestamp: Long,
    val quickMatchSessionId: String,
) {
    companion object {
        fun fromRecord(record: NativeCallRecord?): NativeCallSignal? {
            record ?: return null
            fun text(key: String) = record[key]?.toString().orEmpty()
            fun sdp(key: String, field: String) = (record[key] as? Map<*, *>)?.get(field)?.toString().orEmpty()
            val id = text("id")
            val by = text("by")
            val to = text("to")
            if (id.isBlank() || by.isBlank() || to.isBlank()) return null
            return NativeCallSignal(
                id = id,
                by = by,
                byName = text("byName").ifBlank { "Tiome" },
                byPhoto = text("byPhoto"),
                to = to,
                type = text("type").ifBlank { "voice" },
                status = text("status"),
                offerType = sdp("offer", "type"),
                offerSdp = sdp("offer", "sdp"),
                answerType = sdp("answer", "type"),
                answerSdp = sdp("answer", "sdp"),
                timestamp = (record["timestamp"] as? Number)?.toLong() ?: 0L,
                quickMatchSessionId = text("quickMatchSessionId"),
            )
        }
    }
}

/** Native WebRTC engine using the same RTDB signaling records as v1.8.93. */
class NativeCallController(
    private val context: Context,
    private val api: NativeCallBackend,
    private val scope: CoroutineScope,
    private val onState: (NativeCallUiState?) -> Unit,
    private val transport: NativeCallTransport = NativeFirebaseCallTransport(),
    private val userId: () -> String = { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid.orEmpty() },
    private val maintainForeground: suspend (NativeCallUiState) -> Unit = { NativeCallService.ensureStarted(context, it) },
    private val stopForeground: () -> Unit = { NativeCallService.stop(context) },
) {
    private val eglBase by lazy { EglBase.create() }
    // WebRTC returns a fresh Java wrapper on each getEglBaseContext() call.
    // Compose keys by wrapper identity: retain ONE wrapper for the engine's
    // lifetime, otherwise every timer/receipt update destroys both video views.
    val eglContext: EglBase.Context by lazy { eglBase.eglBaseContext }

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var cameraCapturer: CameraVideoCapturer? = null
    private var textureHelper: SurfaceTextureHelper? = null
    private var localAudioTrack: AudioTrack? = null
    private var audioSource: AudioSource? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null
    @Volatile private var activeSignal: NativeCallSignal? = null
    private var pendingIncoming: NativeCallSignal? = null
    @Volatile private var currentState: NativeCallUiState? = null
    private var remoteDescriptionSet = false
    private var answerApplied = false
    private var signalingReady = false
    private var ending = false
    private val bufferedLocalIce = mutableListOf<IceCandidate>()
    private val bufferedRemoteIce = mutableListOf<IceCandidate>()
    private val seenRemoteIce = mutableSetOf<String>()
    private var incomingListener: (() -> Unit)? = null
    private var incomingUid = ""
    private var callListener: (() -> Unit)? = null
    private var iceListener: (() -> Unit)? = null
    private var connectionTimeout: Job? = null
    private var relayPreparation: kotlinx.coroutines.Deferred<List<NativeIceServer>>? = null
    private var relayKeepalive: Job? = null
    private var qualityJob: Job? = null
    private var videoSender: RtpSender? = null
    private var quality = NativeCallQuality()
    @Volatile private var appliedVideoQuality: NativeVideoQuality? = null
    private var captureSizes = emptyList<Pair<Int, Int>>()
    private var captureSize = 0 to 0
    private var captureFps = 0
    private var captureMaximumHeight = 720
    private val cameraOpenCount = java.util.concurrent.atomic.AtomicInteger()
    private var videoControl: DataChannel? = null
    private val remoteVideoBudget = NativeRemoteVideoBudget()
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var previousAudioMode = AudioManager.MODE_NORMAL
    private var previousSpeakerState = false
    private var audioConfigured = false
    private var audioFocus: AudioFocusRequest? = null
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS) scope.launch { finishCall("ended", "audio_focus_lost") }
    }
    @Volatile private var preparingMedia = false

    fun listenIncoming(uid: String) {
        if (incomingUid == uid && incomingListener != null) return
        stopIncomingListener()
        if (uid.isBlank()) return
        incomingUid = uid
        incomingListener = transport.incoming(safeKey(uid), onData = { records ->
                if (activeSignal != null || incomingUid != uid) return@incoming
                val newest = records
                    .mapNotNull(NativeCallSignal::fromRecord)
                    .filter { it.to == uid && it.status == "ringing" && nativeCallIsFresh(it.timestamp) }
                    .maxByOrNull { it.timestamp }
                if (newest == null) {
                    if (pendingIncoming != null) {
                        pendingIncoming = null
                        emit(null)
                    }
                    return@incoming
                }
                if (pendingIncoming?.id == newest.id) return@incoming
                pendingIncoming = newest
                emit(
                    NativeCallUiState(
                        callId = newest.id,
                        peerId = newest.by,
                        peerName = newest.byName,
                        peerPhoto = newest.byPhoto,
                        type = newest.type,
                        status = "ringing",
                        incoming = true,
                        quickMatchSessionId = newest.quickMatchSessionId,
                        speakerOn = newest.type == "video",
                    ),
                )
            }, onError = { android.util.Log.w("TiomeCall", "Incoming signaling unavailable") })
    }

    suspend fun openIncoming(callId: String, uid: String) {
        if (callId.isBlank() || uid.isBlank() || activeSignal != null) return
        val signal = NativeCallSignal.fromRecord(withTimeout(8_000L) { transport.readCall(safeKey(callId)) }) ?: return
        if (signal.to != uid || signal.status != "ringing" || !nativeCallIsFresh(signal.timestamp)) return
        pendingIncoming = signal
        emit(
            NativeCallUiState(
                callId = signal.id,
                peerId = signal.by,
                peerName = signal.byName,
                peerPhoto = signal.byPhoto,
                type = signal.type,
                status = signal.status,
                incoming = true,
                quickMatchSessionId = signal.quickMatchSessionId,
                speakerOn = signal.type == "video",
            ),
        )
    }

    suspend fun startOutgoing(self: NativeProfile, peer: NativeProfile, type: String, quickMatchSessionId: String = "", callId: String = newNativeId("call")) {
        require(type == "voice" || type == "video")
        check(activeSignal == null && pendingIncoming == null && !preparingMedia) { "Another call is active." }
        val signal = NativeCallSignal(
            id = callId,
            by = self.id,
            byName = self.displayName,
            byPhoto = self.primaryImage,
            to = peer.id,
            type = type,
            status = "preparing",
            offerType = "",
            offerSdp = "",
            answerType = "",
            answerSdp = "",
            timestamp = System.currentTimeMillis(),
            quickMatchSessionId = quickMatchSessionId,
        )
        activeSignal = signal
        emit(
            NativeCallUiState(
                callId = callId,
                peerId = peer.id,
                peerName = peer.displayName,
                peerPhoto = peer.primaryImage,
                type = type,
                status = "preparing",
                incoming = false,
                quickMatchSessionId = quickMatchSessionId,
                speakerOn = type == "video",
            ),
        )
        try { withTimeout(tiome.denismedia.com.data.NATIVE_CALL_RELAY_WAIT_MS + 30_000L) {
        val iceLoading = async(Dispatchers.IO) { api.prepareCallRelay(callId) }
        relayPreparation = iceLoading
        maintainForeground(currentState ?: error("Call was closed."))
        val ice = iceLoading.await()
        if (relayPreparation === iceLoading) relayPreparation = null
        checkActive(callId)
        startRelayKeepalive(callId)
        emit(currentState?.copy(status = "connecting", localVideoTrack = localVideoTrack))
        withContext(Dispatchers.Default) { preparePeerConnection(type, isCaller = true, ice) }
        checkActive(callId)
        val connection = peerConnection ?: error("WebRTC could not start.")
        val offer = connection.createOfferSuspend(type == "video")
        connection.setLocalDescriptionSuspend(offer)
        checkActive(callId)
        // Cold startup must not consume the incoming call's freshness/ringing window.
        val ringingSignal = signal.copy(timestamp = System.currentTimeMillis())
        val record = callRecord(ringingSignal, "ringing", offer = offer)
        activeSignal = ringingSignal.copy(status = "ringing", offerType = offer.type.canonicalForm(), offerSdp = offer.description)
        try { withTimeout(8_000L) { transport.update(
            mapOf(
                "liveCalls/${safeKey(callId)}" to record,
                "incomingCalls/${safeKey(peer.id)}/${safeKey(callId)}" to record,
            ),
        ) } } catch (failure: Exception) {
            if (failure is CancellationException && !kotlinx.coroutines.currentCoroutineContext().isActive) throw failure
            withTimeout(10_000L) { api.saveCallRecord(record) }
        }
        checkActive(callId)
        signalingReady = true
        flushLocalIce()
        listenCall(activeSignal!!)
        listenRemoteIce(callId, "callee")
        emit(currentState?.copy(status = "ringing", localVideoTrack = localVideoTrack))
        scope.launch { runCatching { api.saveCallRecord(record) } }
        if (nativeCallShouldRing(quickMatchSessionId)) scope.launch { runCatching { api.notifyIncomingCall(record) } }
        } } catch (error: Throwable) {
            if (activeSignal?.id == callId) finishCall("ended", "setup_failed")
            throw error
        }
        scope.launch {
            delay(30_000L)
            if (activeSignal?.id == callId && currentState?.status == "ringing") {
                finishCall("no_answer", "no_answer_timeout")
            }
        }
        // Ringing has its own deadline. Media gets a full connection window AFTER answer.
    }

    suspend fun acceptIncoming(self: NativeProfile) = acceptIncoming(self.id)

    suspend fun acceptIncoming(selfUid: String) {
        check(!preparingMedia) { "Another call is active." }
        check(selfUid.isNotBlank()) { "Arama için giriş yapmalısın." }
        val pending = pendingIncoming ?: error("Arama artık mevcut değil.")
        // A notification/incoming index can arrive before the complete SDP mirror.
        // Answer the authoritative offer, not a stale/incomplete index record.
        val signal = NativeCallSignal.fromRecord(withTimeout(8_000L) { transport.readCall(safeKey(pending.id)) })
            ?: error("Arama teklif verisi alınamadı.")
        check(pendingIncoming?.id == signal.id && activeSignal == null) { "Arama artık mevcut değil." }
        check(signal.to == selfUid && signal.status == "ringing" && nativeCallIsFresh(signal.timestamp)) { "Arama artık mevcut değil." }
        check(signal.offerSdp.isNotBlank()) { "Arama teklif verisi eksik." }
        pendingIncoming = null
        activeSignal = signal
        signalingReady = true
        emit(currentState?.copy(status = "preparing"))
        try { withTimeout(25_000L) {
        val iceLoading = async(Dispatchers.IO) { api.prepareCallRelay(signal.id) }
        relayPreparation = iceLoading
        maintainForeground(currentState ?: error("Call was closed."))
        val acknowledgedAt = System.currentTimeMillis()
        val acknowledged = mapOf<String, Any?>("status" to "accepted", "answeredAt" to acknowledgedAt, "liveUpdatedAt" to acknowledgedAt)
        try {
            withTimeout(8_000L) { transport.update(acknowledged.mapKeys { "liveCalls/${safeKey(signal.id)}/${it.key}" }) }
        } catch (failure: Exception) {
            if (failure is CancellationException && !kotlinx.coroutines.currentCoroutineContext().isActive) throw failure
            withTimeout(10_000L) { api.updateCallRecord(signal.id, acknowledged) }
        }
        checkActive(signal.id)
        clearIncomingIndex(signal)
        val ice = iceLoading.await()
        if (relayPreparation === iceLoading) relayPreparation = null
        checkActive(signal.id)
        startRelayKeepalive(signal.id)
        emit(currentState?.copy(status = "connecting", localVideoTrack = localVideoTrack))
        withContext(Dispatchers.Default) { preparePeerConnection(signal.type, isCaller = false, ice) }
        checkActive(signal.id)
        val connection = peerConnection ?: error("WebRTC could not start.")
        connection.setRemoteDescriptionSuspend(SessionDescription(SessionDescription.Type.OFFER, signal.offerSdp))
        remoteDescriptionSet = true
        flushRemoteIce()
        listenRemoteIce(signal.id, "caller")
        val answer = connection.createAnswerSuspend(signal.type == "video")
        connection.setLocalDescriptionSuspend(answer)
        checkActive(signal.id)
        val now = System.currentTimeMillis()
        val patch = mapOf<String, Any?>(
            "answer" to mapOf("type" to answer.type.canonicalForm(), "sdp" to answer.description),
            "status" to "accepted",
            "answeredAt" to now,
            "liveUpdatedAt" to now,
        )
        try { withTimeout(8_000L) { transport.update(
            mapOf(
                "liveCalls/${safeKey(signal.id)}/answer" to patch["answer"],
                "liveCalls/${safeKey(signal.id)}/status" to "accepted",
                "liveCalls/${safeKey(signal.id)}/answeredAt" to now,
                "liveCalls/${safeKey(signal.id)}/liveUpdatedAt" to now,
            ),
        ) } } catch (failure: Exception) {
            if (failure is CancellationException && !kotlinx.coroutines.currentCoroutineContext().isActive) throw failure
            withTimeout(10_000L) { api.updateCallRecord(signal.id, patch) }
        }
        checkActive(signal.id)
        clearIncomingIndex(signal)
        activeSignal = signal.copy(status = "accepted", answerType = answer.type.canonicalForm(), answerSdp = answer.description)
        flushLocalIce()
        listenCall(activeSignal!!)
        emit(currentState?.let { it.copy(status = nativeCallSnapshotStatus(it.status, "accepted"), incoming = true, localVideoTrack = localVideoTrack) })
        scope.launch { runCatching { api.updateCallRecord(signal.id, patch) } }
        } } catch (error: Throwable) {
            if (activeSignal?.id == signal.id) finishCall("ended", "setup_failed")
            throw error
        }
        expireUnconnected(signal.id)
    }

    private fun checkActive(callId: String) {
        if (activeSignal?.id != callId || ending) throw CancellationException("Call ended during startup.")
    }

    suspend fun rejectIncoming(selfUid: String) {
        val signal = pendingIncoming ?: return
        pendingIncoming = null
        val now = System.currentTimeMillis()
        val patch = mapOf<String, Any?>("status" to "rejected", "endedAt" to now, "endedBy" to selfUid, "endReason" to "rejected")
        emit(null)
        scope.launch { runCatching { withTimeout(8_000L) { transport.update(
            mapOf(
                "liveCalls/${safeKey(signal.id)}/status" to "rejected",
                "liveCalls/${safeKey(signal.id)}/endedAt" to now,
                "liveCalls/${safeKey(signal.id)}/endedBy" to selfUid,
                "liveCalls/${safeKey(signal.id)}/endReason" to "rejected",
                "liveCallIce/${safeKey(signal.id)}" to null,
            ),
        ) } } }
        clearIncomingIndex(signal)
        scope.launch { runCatching { api.updateCallRecord(signal.id, patch) } }
        scope.launch { runCatching { api.notifyCallAction(signal.id, "rejected", patch) } }
    }

    suspend fun hangup(selfUid: String) {
        if (activeSignal == null) {
            rejectIncoming(selfUid)
            return
        }
        finishCall("ended", "hangup", selfUid)
    }

    fun toggleMicrophone() {
        val next = !(currentState?.microphoneMuted ?: false)
        localAudioTrack?.setEnabled(!next)
        emit(currentState?.copy(microphoneMuted = next))
    }

    fun toggleCamera() {
        val next = !(currentState?.cameraOff ?: false)
        localVideoTrack?.setEnabled(!next)
        emit(currentState?.copy(cameraOff = next))
    }

    fun switchCamera() {
        cameraCapturer?.switchCamera(null)
    }

    fun toggleSpeaker() {
        val next = !(currentState?.speakerOn ?: false)
        audioManager?.isSpeakerphoneOn = next
        emit(currentState?.copy(speakerOn = next))
    }

    fun release() {
        stopIncomingListener()
        cleanupActiveCall()
        runCatching { factory?.dispose() }
        factory = null
        runCatching { eglBase.release() }
    }

    fun reset() {
        stopIncomingListener()
        cleanupActiveCall()
        emit(null)
    }

    private fun preparePeerConnection(type: String, isCaller: Boolean, ice: List<NativeIceServer>) {
        val preparingCallId = activeSignal?.id ?: error("Call was closed.")
        preparingMedia = true
        try {
        cleanupMediaOnly()
        checkActive(preparingCallId)
        ensureFactory()
        configureAudio(type == "video")
        val factoryValue = factory ?: error("WebRTC factory is unavailable.")
        val iceServers = ice.map { server ->
            PeerConnection.IceServer.builder(server.urls)
                .setUsername(server.username)
                .setPassword(server.credential)
                .createIceServer()
        }
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            audioJitterBufferFastAccelerate = true
            enableDscp = true
            enableCpuOveruseDetection = true
        }
        peerConnection = factoryValue.createPeerConnection(config, peerObserver(preparingCallId))
            ?: error("WebRTC peer connection could not be created.")
        audioSource = factoryValue.createAudioSource(MediaConstraints().apply {
            optional += MediaConstraints.KeyValuePair("googEchoCancellation", "true")
            optional += MediaConstraints.KeyValuePair("googNoiseSuppression", "true")
            optional += MediaConstraints.KeyValuePair("googAutoGainControl", "true")
        })
        localAudioTrack = factoryValue.createAudioTrack("tiome_audio", audioSource).also {
            peerConnection?.addTrack(it, listOf("tiome_stream"))?.let { sender ->
                val parameters = sender.parameters
                parameters.encodings.forEach { encoding ->
                    encoding.maxBitrateBps = 32_000
                    encoding.bitratePriority = 4.0
                    encoding.networkPriority = org.webrtc.Priority.HIGH
                    encoding.adaptiveAudioPacketTime = false
                }
                sender.parameters = parameters
            }
        }
        if (type == "video") {
            val enumerator = Camera2Enumerator(context)
            val cameraName = enumerator.deviceNames.firstOrNull(enumerator::isFrontFacing)
                ?: enumerator.deviceNames.firstOrNull()
                ?: error("Kamera bu cihazda desteklenmiyor.")
            cameraOpenCount.set(0)
            cameraCapturer = enumerator.createCapturer(cameraName, object : CameraVideoCapturer.CameraEventsHandler {
                override fun onCameraOpening(cameraName: String?) { if (activeSignal?.id == preparingCallId) cameraOpenCount.incrementAndGet() }
                override fun onFirstFrameAvailable() = Unit
                override fun onCameraClosed() = Unit
                override fun onCameraDisconnected() = Unit
                override fun onCameraError(errorDescription: String?) { android.util.Log.w("TiomeCall", "Camera capture failed") }
                override fun onCameraFreezed(errorDescription: String?) { android.util.Log.w("TiomeCall", "Camera frame delivery stalled") }
            })
                ?: error("Kamera açılamadı.")
            captureSizes = enumerator.getSupportedFormats(cameraName).orEmpty().map { it.width to it.height }
            videoSource = factoryValue.createVideoSource(false)
            textureHelper = SurfaceTextureHelper.create("TiomeCallCapture", eglContext)
            cameraCapturer?.initialize(textureHelper, context, videoSource!!.capturerObserver)
            quality = NativeCallQuality()
            val initial = quality.current
            videoSource?.adaptOutputFormat(initial.width, initial.height, initial.fps)
            val cameraQuality = nativeCallCaptureQuality(context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true)
            val capture = nativeCaptureSize(cameraQuality, captureSizes)
            captureSize = capture
            captureFps = 30
            captureMaximumHeight = nativeVideoQualities.lastOrNull { q -> capture.first >= q.width && capture.second >= q.height }?.height ?: 144
            cameraCapturer?.startCapture(capture.first, capture.second, captureFps)
            localVideoTrack = factoryValue.createVideoTrack("tiome_video", videoSource).also {
                peerConnection?.addTrack(it, listOf("tiome_stream"))?.let { sender ->
                    videoSender = sender
                    val parameters = sender.parameters
                    parameters.encodings.forEach { encoding -> encoding.maxBitrateBps = initial.bitrate; encoding.maxFramerate = initial.fps }
                    parameters.degradationPreference = org.webrtc.RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE
                    sender.parameters = parameters
                    appliedVideoQuality = initial
                }
            }
            // Optional P2P feedback. Older clients can ignore the channel and still make a normal call.
            if (isCaller) peerConnection?.createDataChannel(NATIVE_VIDEO_CONTROL_LABEL, DataChannel.Init().apply {
                ordered = false; maxRetransmits = 0
            })?.let { bindVideoControl(preparingCallId, it) }
        }
        emit(currentState?.copy(localVideoTrack = localVideoTrack, incoming = !isCaller))
        } finally {
            if (activeSignal?.id != preparingCallId) { cleanupMediaOnly(); restoreAudio() }
            preparingMedia = false
        }
    }

    private fun expireUnconnected(callId: String) {
        if (activeSignal?.id != callId || currentState?.status == "connected" || connectionTimeout?.isActive == true) return
        connectionTimeout = scope.launch {
            delay(35_000L)
            if (activeSignal?.id == callId && currentState?.status != "connected") finishCall("ended", "connection_timeout")
        }
    }

    private fun ensureFactory() {
        if (factory != null) return
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions(),
        )
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglContext))
            .createPeerConnectionFactory()
    }

    private fun peerObserver(callId: String) = object : PeerConnection.Observer {
        override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit
        override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
            scope.launch {
                if (activeSignal?.id != callId) return@launch
                when (newState) {
                    PeerConnection.IceConnectionState.CONNECTED, PeerConnection.IceConnectionState.COMPLETED -> markConnected()
                    PeerConnection.IceConnectionState.FAILED -> finishCall("ended", "connection_failed")
                    else -> Unit
                }
            }
        }
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit
        override fun onIceCandidate(candidate: IceCandidate?) {
            candidate ?: return
            scope.launch {
                val signal = activeSignal?.takeIf { it.id == callId } ?: return@launch
                if (!signalingReady) bufferedLocalIce += candidate
                else runCatching { withTimeout(8_000L) { publishIce(signal.id, if (signal.by == currentUserId()) "caller" else "callee", candidate) } }
            }
        }
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
        override fun onAddStream(stream: MediaStream?) {
            val track = stream?.videoTracks?.firstOrNull()
            scope.launch { if (activeSignal?.id == callId) track?.let(::attachRemoteVideo) }
        }
        override fun onRemoveStream(stream: MediaStream?) = Unit
        override fun onDataChannel(channel: DataChannel?) {
            channel ?: return
            scope.launch {
                if (activeSignal?.id == callId && channel.label() == NATIVE_VIDEO_CONTROL_LABEL && activeSignal?.type == "video")
                    bindVideoControl(callId, channel)
            }
        }
        override fun onRenegotiationNeeded() = Unit
        override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
            val track = receiver?.track() as? VideoTrack
            scope.launch { if (activeSignal?.id == callId) track?.let(::attachRemoteVideo) }
        }
        override fun onTrack(transceiver: RtpTransceiver?) {
            // The callback transceiver is auto-disposed. Use the peer-owned receiver wrapper.
            scope.launch {
                if (activeSignal?.id == callId && remoteVideoTrack == null) {
                    peerConnection?.receivers?.firstNotNullOfOrNull { it.track() as? VideoTrack }?.let(::attachRemoteVideo)
                }
            }
        }
        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
            scope.launch {
                if (activeSignal?.id != callId) return@launch
                when (newState) {
                    PeerConnection.PeerConnectionState.CONNECTED -> markConnected()
                    PeerConnection.PeerConnectionState.FAILED -> finishCall("ended", "connection_failed")
                    else -> Unit
                }
            }
        }
    }

    private fun attachRemoteVideo(track: VideoTrack) {
        if (remoteVideoTrack === track) return
        remoteVideoTrack = track
        emit(currentState?.copy(remoteVideoTrack = track))
    }

    private fun markConnected() {
        val signal = activeSignal ?: return
        if (currentState?.status == "connected") return
        connectionTimeout?.cancel()
        connectionTimeout = null
        emit(currentState?.copy(status = "connected", connectedAtElapsed = android.os.SystemClock.elapsedRealtime()))
        startQualityMonitor(signal.id)
        val now = System.currentTimeMillis()
        val patch = mapOf<String, Any?>("status" to "connected", "connectedAt" to now, "liveUpdatedAt" to now)
        scope.launch {
            runCatching { withTimeout(8_000L) {
                transport.update(patch.mapKeys { "liveCalls/${safeKey(signal.id)}/${it.key}" })
            } }
            clearIncomingIndex(signal)
            runCatching { api.updateCallRecord(signal.id, patch) }
        }
    }

    private fun listenCall(signal: NativeCallSignal) {
        stopCallListener()
        callListener = transport.call(safeKey(signal.id), onData = { record ->
                if (activeSignal?.id != signal.id) return@call
                val next = NativeCallSignal.fromRecord(record)
                if (next == null) {
                    remoteEnded()
                    return@call
                }
                if (next.status in setOf("ended", "rejected", "no_answer")) {
                    emit(currentState?.copy(status = next.status))
                    scope.launch { delay(650L); if (activeSignal?.id == signal.id) remoteEnded() }
                    return@call
                }
                if (signal.by == currentUserId() && !answerApplied && next.answerSdp.isNotBlank()) {
                    answerApplied = true
                    scope.launch {
                        runCatching {
                            peerConnection?.setRemoteDescriptionSuspend(SessionDescription(SessionDescription.Type.ANSWER, next.answerSdp))
                            remoteDescriptionSet = true
                            flushRemoteIce()
                            if (activeSignal?.id == signal.id) currentState?.let { emit(it.copy(status = nativeCallSnapshotStatus(it.status, next.status.ifBlank { "accepted" }))) }
                            expireUnconnected(signal.id)
                        }.onFailure { emit(currentState?.copy(error = "Arama teklif verisi alınamadı.")) }
                    }
                } else if (next.status.isNotBlank()) {
                    currentState?.let { emit(it.copy(status = nativeCallSnapshotStatus(it.status, next.status))) }
                }
            }, onError = {
                if (activeSignal?.id == signal.id) scope.launch { finishCall("ended", "signaling_denied") }
            })
    }

    private fun listenRemoteIce(callId: String, side: String) {
        stopIceListener()
        iceListener = transport.ice(safeKey(callId), side, onData = { key, record ->
                if (activeSignal?.id != callId) return@ice
                if (key.isNotBlank() && !seenRemoteIce.add(key)) return@ice
                val candidate = record["candidate"]?.toString().orEmpty()
                if (candidate.isBlank()) return@ice
                val value = IceCandidate(
                    record["sdpMid"]?.toString(),
                    (record["sdpMLineIndex"] as? Number)?.toInt() ?: 0,
                    candidate,
                )
                if (remoteDescriptionSet) peerConnection?.addIceCandidate(value) else bufferedRemoteIce += value
            }, onError = { if (activeSignal?.id == callId) scope.launch { finishCall("ended", "ice_signaling_denied") } })
    }

    private suspend fun publishIce(callId: String, side: String, candidate: IceCandidate) {
        val record = mapOf<String, Any?>(
            "candidate" to candidate.sdp,
            "sdpMid" to candidate.sdpMid,
            "sdpMLineIndex" to candidate.sdpMLineIndex,
            "offerRevision" to 1,
            "createdAt" to System.currentTimeMillis(),
        )
        transport.publishIce(safeKey(callId), side, record)
    }

    private fun flushLocalIce() {
        val signal = activeSignal ?: return
        val side = if (signal.by == currentUserId()) "caller" else "callee"
        bufferedLocalIce.toList().also { bufferedLocalIce.clear() }.forEach { candidate ->
            scope.launch { runCatching { withTimeout(8_000L) { publishIce(signal.id, side, candidate) } } }
        }
    }

    private fun flushRemoteIce() {
        bufferedRemoteIce.toList().also { bufferedRemoteIce.clear() }.forEach { peerConnection?.addIceCandidate(it) }
    }

    private suspend fun finishCall(status: String, reason: String, actorUid: String = currentUserId()) {
        val signal = activeSignal ?: return
        if (ending) return
        ending = true
        val published = signalingReady
        val now = System.currentTimeMillis()
        val patch = mapOf<String, Any?>("status" to status, "endedAt" to now, "endedBy" to actorUid, "endReason" to reason, "liveUpdatedAt" to now)
        emit(currentState?.copy(status = status))
        cleanupActiveCall()
        emit(null)
        // Preparation is local-only. Never create a partial call/history entry on cancellation.
        if (!published) return
        scope.launch { runCatching { withTimeout(8_000L) {
            transport.update(
                mapOf(
                    "liveCalls/${safeKey(signal.id)}/status" to status,
                    "liveCalls/${safeKey(signal.id)}/endedAt" to now,
                    "liveCalls/${safeKey(signal.id)}/endedBy" to actorUid,
                    "liveCalls/${safeKey(signal.id)}/endReason" to reason,
                    "liveCalls/${safeKey(signal.id)}/liveUpdatedAt" to now,
                    "liveCallIce/${safeKey(signal.id)}" to null,
                ),
            )
        } } }
        clearIncomingIndex(signal)
        scope.launch { runCatching { api.updateCallRecord(signal.id, patch) } }
        if (status in setOf("ended", "rejected", "no_answer")) {
            scope.launch { runCatching { api.notifyCallAction(signal.id, status, patch) } }
        }
    }

    private fun remoteEnded() {
        cleanupActiveCall()
        emit(null)
    }

    // Removing an already absent incoming index is denied by the existing rules.
    // Index housekeeping must NEVER roll back the answer/status/ICE atomic write.
    private fun clearIncomingIndex(signal: NativeCallSignal) {
        scope.launch {
            runCatching { withTimeout(3_000L) {
                transport.update(mapOf("incomingCalls/${safeKey(signal.to)}/${safeKey(signal.id)}" to null))
            } }
        }
    }

    private fun startRelayKeepalive(callId: String) {
        relayKeepalive?.cancel()
        relayKeepalive = scope.launch {
            while (isActive && activeSignal?.id == callId) {
                delay(tiome.denismedia.com.data.NATIVE_CALL_RELAY_RENEW_MS)
                if (activeSignal?.id == callId) runCatching { api.renewCallRelay(callId) }
            }
        }
    }

    private fun cleanupActiveCall() {
        val relayCallId = activeSignal?.id
        relayPreparation?.cancel()
        relayPreparation = null
        relayKeepalive?.cancel()
        relayKeepalive = null
        if (relayCallId != null) scope.launch { runCatching { api.releaseCallRelay(relayCallId) } }
        activeSignal = null
        connectionTimeout?.cancel()
        connectionTimeout = null
        stopCallListener()
        stopIceListener()
        cleanupMediaOnly()
        pendingIncoming = null
        remoteDescriptionSet = false
        answerApplied = false
        signalingReady = false
        ending = false
        bufferedLocalIce.clear()
        bufferedRemoteIce.clear()
        seenRemoteIce.clear()
        restoreAudio()
        stopForeground()
    }

    private fun cleanupMediaOnly() {
        qualityJob?.cancel(); qualityJob = null
        videoControl?.let { runCatching { it.unregisterObserver(); it.close(); it.dispose() } }
        videoControl = null
        remoteVideoBudget.reset()
        videoSender = null
        appliedVideoQuality = null
        captureSizes = emptyList()
        captureSize = 0 to 0
        captureFps = 0
        captureMaximumHeight = 720
        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
        runCatching { cameraCapturer?.stopCapture() }
        runCatching { cameraCapturer?.dispose() }
        cameraCapturer = null
        runCatching { textureHelper?.dispose() }
        textureHelper = null
        runCatching { localVideoTrack?.dispose() }
        localVideoTrack = null
        remoteVideoTrack = null
        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        runCatching { videoSource?.dispose() }
        videoSource = null
    }

    private fun startQualityMonitor(callId: String) {
        if (videoSender == null || qualityJob?.isActive == true) return
        qualityJob = scope.launch {
            var previousLost = 0L
            var previousReceived = 0L
            var previousAudioLost = 0L
            var previousAudioReceived = 0L
            val encodeBudget = NativeVideoProcessingBudget()
            val decodeBudget = NativeVideoProcessingBudget()
            val receiveBudget = NativeReceiveVideoBudget()
            var previousDecodedFrames = 0L
            while (isActive && activeSignal?.id == callId) {
                delay(2_000L)
                val peer = peerConnection ?: break
                val report = runCatching { withTimeout(1_000L) { suspendCancellableCoroutine<RTCStatsReport> { continuation ->
                    peer.getStats { if (continuation.isActive) continuation.resume(it) }
                } } }.getOrNull() ?: continue
                if (activeSignal?.id != callId) break
                val stats = report.statsMap.values
                val pair = stats.firstOrNull { it.type == "candidate-pair" && it.members["state"] == "succeeded" && it.members["nominated"] == true }
                val remote = stats.firstOrNull { it.type == "remote-inbound-rtp" && it.members["kind"] == "video" }
                val sent = stats.firstOrNull { it.type == "outbound-rtp" && it.members["kind"] == "video" }
                val receivedVideo = stats.firstOrNull { it.type == "inbound-rtp" && it.members["kind"] == "video" }
                val inboundAudio = stats.firstOrNull { it.type == "inbound-rtp" && it.members["kind"] == "audio" }
                val remoteAudio = stats.firstOrNull { it.type == "remote-inbound-rtp" && it.members["kind"] == "audio" }
                val lost = (remote?.members?.get("packetsLost") as? Number)?.toLong() ?: previousLost
                val received = (sent?.members?.get("packetsSent") as? Number)?.toLong() ?: previousReceived
                val deltaLost = (lost - previousLost).coerceAtLeast(0L)
                val deltaReceived = (received - previousReceived).coerceAtLeast(0L)
                previousLost = lost; previousReceived = received
                val loss = (remote?.members?.get("fractionLost") as? Number)?.toDouble()
                    ?: if (deltaLost + deltaReceived > 0) deltaLost.toDouble() / (deltaLost + deltaReceived) else 0.0
                val audioLost = (inboundAudio?.members?.get("packetsLost") as? Number)?.toLong() ?: previousAudioLost
                val audioReceived = (inboundAudio?.members?.get("packetsReceived") as? Number)?.toLong() ?: previousAudioReceived
                val audioLossDelta = (audioLost - previousAudioLost).coerceAtLeast(0L)
                val audioReceivedDelta = (audioReceived - previousAudioReceived).coerceAtLeast(0L)
                previousAudioLost = audioLost; previousAudioReceived = audioReceived
                val localAudioLoss = if (audioLossDelta + audioReceivedDelta > 0)
                    audioLossDelta.toDouble() / (audioLossDelta + audioReceivedDelta) else 0.0
                val farAudioLoss = (remoteAudio?.members?.get("fractionLost") as? Number)?.toDouble() ?: 0.0
                val voiceDegraded = nativeVoiceHealthDegraded(
                    maxOf(localAudioLoss, farAudioLoss),
                    (inboundAudio?.members?.get("jitter") as? Number)?.toDouble(),
                )
                val encodeSlow = encodeBudget.sample((sent?.members?.get("totalEncodeTime") as? Number)?.toDouble(),
                    (sent?.members?.get("framesEncoded") as? Number)?.toLong(), quality.current.fps)
                val decodedFrames = (receivedVideo?.members?.get("framesDecoded") as? Number)?.toLong() ?: 0L
                val receiveFps = (receivedVideo?.members?.get("framesPerSecond") as? Number)?.toDouble()
                    ?.takeIf { it.isFinite() && it > 0 }?.toInt()?.coerceIn(1, 30) ?: 30
                val decodeSlow = decodeBudget.sample((receivedVideo?.members?.get("totalDecodeTime") as? Number)?.toDouble(),
                    decodedFrames, receiveFps)
                val receiveHeight = minOf((receivedVideo?.members?.get("frameWidth") as? Number)?.toInt() ?: 720,
                    (receivedVideo?.members?.get("frameHeight") as? Number)?.toInt() ?: 720)
                val receiveLimit = receiveBudget.sample(decodeSlow, decodedFrames > previousDecodedFrames, receiveHeight)
                previousDecodedFrames = decodedFrames
                sendVideoBudget(receiveLimit)
                val cpuLimited = sent?.members?.get("qualityLimitationReason") == "cpu" || encodeSlow
                val next = quality.sample((pair?.members?.get("availableOutgoingBitrate") as? Number)?.toDouble(), loss,
                    (pair?.members?.get("currentRoundTripTime") as? Number)?.toDouble(),
                    cpuLimited, voiceDegraded)
                val limited = limitedVideoQuality(next ?: quality.current)
                val desired = limited.takeIf { it != appliedVideoQuality }
                runCatching { withContext(Dispatchers.Default) {
                    if (activeSignal?.id == callId) {
                        if (desired != null) applyVideoQuality(desired)
                    }
                } }
            }
        }
    }

    private fun limitedVideoQuality(requested: NativeVideoQuality): NativeVideoQuality = nativeLimitedVideoQuality(requested,
        minOf(captureMaximumHeight, remoteVideoBudget.current(SystemClock.elapsedRealtime())))

    private fun applyVideoQuality(requested: NativeVideoQuality): Boolean {
        val sender = videoSender ?: return false
        val next = limitedVideoQuality(requested)
        if (next == appliedVideoQuality) return true
        val parameters = sender.parameters
        parameters.encodings.forEach { it.maxBitrateBps = next.bitrate; it.maxFramerate = next.fps }
        if (!sender.setParameters(parameters)) return false
        videoSource?.adaptOutputFormat(next.width, next.height, next.fps)
        appliedVideoQuality = next
        return true
    }

    private fun bindVideoControl(callId: String, channel: DataChannel) {
        if (videoControl === channel) return
        videoControl?.let { runCatching { it.unregisterObserver(); it.close(); it.dispose() } }
        videoControl = channel
        channel.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit
            override fun onStateChange() = Unit
            override fun onMessage(buffer: DataChannel.Buffer) {
                if (buffer.binary || buffer.data.remaining() > 16) return
                // WebRTC releases the message buffer after this callback, so copy the tiny control value now.
                val bytes = ByteArray(buffer.data.remaining())
                buffer.data.duplicate().get(bytes)
                val height = nativeParseVideoBudget(String(bytes, Charsets.US_ASCII)) ?: return
                scope.launch {
                    if (activeSignal?.id == callId && videoControl === channel)
                        remoteVideoBudget.receive(height, SystemClock.elapsedRealtime())
                }
            }
        })
    }

    private fun sendVideoBudget(height: Int) {
        val channel = videoControl ?: return
        runCatching {
            if (channel.state() == DataChannel.State.OPEN && channel.bufferedAmount() < 256L)
                channel.send(DataChannel.Buffer(java.nio.ByteBuffer.wrap(nativeVideoBudgetMessage(height).toByteArray(Charsets.US_ASCII)), false))
        }
    }

    private fun configureAudio(speaker: Boolean) {
        val manager = audioManager ?: return
        previousAudioMode = manager.mode
        previousSpeakerState = manager.isSpeakerphoneOn
        audioConfigured = true
        val focused = if (Build.VERSION.SDK_INT >= 26) {
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setOnAudioFocusChangeListener(focusListener).build().also { audioFocus = it }.let(manager::requestAudioFocus)
        } else manager.requestAudioFocus(focusListener, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        check(focused == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { "Arama sesi açılamadı. Tekrar dene." }
        manager.mode = AudioManager.MODE_IN_COMMUNICATION
        manager.isSpeakerphoneOn = speaker
    }

    private fun restoreAudio() {
        val manager = audioManager ?: return
        if (!audioConfigured) return
        if (Build.VERSION.SDK_INT >= 26) audioFocus?.let(manager::abandonAudioFocusRequest)
        else manager.abandonAudioFocus(focusListener)
        audioFocus = null
        manager.isSpeakerphoneOn = previousSpeakerState
        manager.mode = previousAudioMode
        audioConfigured = false
    }

    private fun stopIncomingListener() {
        incomingListener?.invoke()
        incomingListener = null
        incomingUid = ""
    }

    private fun stopCallListener() {
        callListener?.invoke()
        callListener = null
    }

    private fun stopIceListener() {
        iceListener?.invoke()
        iceListener = null
    }

    private fun emit(state: NativeCallUiState?) {
        currentState = state
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) onState(state)
        else scope.launch(Dispatchers.Main.immediate) { if (currentState === state) onState(state) }
    }

    private fun currentUserId(): String = userId()

    private fun callRecord(signal: NativeCallSignal, status: String, offer: SessionDescription): Map<String, Any?> = mapOf(
        "id" to signal.id,
        "by" to signal.by,
        "byName" to signal.byName,
        "byPhoto" to signal.byPhoto,
        "to" to signal.to,
        "type" to signal.type,
        "status" to status,
        "timestamp" to signal.timestamp,
        "offer" to mapOf("type" to offer.type.canonicalForm(), "sdp" to offer.description),
        "callerCandidates" to emptyList<Any>(),
        "calleeCandidates" to emptyList<Any>(),
        "liveUpdatedAt" to System.currentTimeMillis(),
        "quickMatchSessionId" to signal.quickMatchSessionId,
    )

    private fun safeKey(value: String): String = value
        .trim()
        .replace(Regex("[.#$\\[\\]/]"), "_")
        .replace(Regex("\\s+"), "_")
        .take(180)
}

internal suspend fun PeerConnection.createOfferSuspend(video: Boolean): SessionDescription = suspendCancellableCoroutine { continuation ->
    val constraints = MediaConstraints().apply {
        mandatory += MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true")
        mandatory += MediaConstraints.KeyValuePair("OfferToReceiveVideo", video.toString())
    }
    createOffer(SuspendSdpObserver(onCreated = { if (continuation.isActive) continuation.resume(it) }, onFailure = { if (continuation.isActive) continuation.resumeWithException(IllegalStateException(it)) }), constraints)
}

internal suspend fun PeerConnection.createAnswerSuspend(video: Boolean): SessionDescription = suspendCancellableCoroutine { continuation ->
    val constraints = MediaConstraints().apply {
        mandatory += MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true")
        mandatory += MediaConstraints.KeyValuePair("OfferToReceiveVideo", video.toString())
    }
    createAnswer(SuspendSdpObserver(onCreated = { if (continuation.isActive) continuation.resume(it) }, onFailure = { if (continuation.isActive) continuation.resumeWithException(IllegalStateException(it)) }), constraints)
}

internal suspend fun PeerConnection.setLocalDescriptionSuspend(description: SessionDescription) = suspendCancellableCoroutine<Unit> { continuation ->
    setLocalDescription(SuspendSdpObserver(onSet = { if (continuation.isActive) continuation.resume(Unit) }, onFailure = { if (continuation.isActive) continuation.resumeWithException(IllegalStateException(it)) }), description)
}

internal suspend fun PeerConnection.setRemoteDescriptionSuspend(description: SessionDescription) = suspendCancellableCoroutine<Unit> { continuation ->
    setRemoteDescription(SuspendSdpObserver(onSet = { if (continuation.isActive) continuation.resume(Unit) }, onFailure = { if (continuation.isActive) continuation.resumeWithException(IllegalStateException(it)) }), description)
}

private class SuspendSdpObserver(
    private val onCreated: (SessionDescription) -> Unit = {},
    private val onSet: () -> Unit = {},
    private val onFailure: (String) -> Unit,
) : SdpObserver {
    override fun onCreateSuccess(description: SessionDescription?) {
        if (description == null) onFailure("SDP is empty.") else onCreated(description)
    }
    override fun onSetSuccess() = onSet()
    override fun onCreateFailure(error: String?) = onFailure(error.orEmpty().ifBlank { "SDP could not be created." })
    override fun onSetFailure(error: String?) = onFailure(error.orEmpty().ifBlank { "SDP could not be applied." })
}
