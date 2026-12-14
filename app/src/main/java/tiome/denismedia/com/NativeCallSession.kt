package tiome.denismedia.com

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import tiome.denismedia.com.data.NativeApi

/** Activity recreation must not destroy an active call's microphone or signaling. */
object NativeCallSession {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow<NativeCallUiState?>(null)
    val state = mutableState.asStateFlow()
    private var engine: NativeCallController? = null
    private var answerJob: Deferred<Unit>? = null
    private var answeringId = ""

    /** User-operated answer survives Activity recreation; profile/bootstrap is not a prerequisite. */
    fun answerIncoming(context: Context, callId: String, uid: String): Deferred<Unit> {
        require(callId.isNotBlank() && uid.isNotBlank())
        answerJob?.takeIf { it.isActive && answeringId == callId }?.let { return it }
        check(answerJob?.isActive != true) { "Another call is active." }
        answeringId = callId
        return scope.async {
            val controller = controller(context)
            controller.openIncoming(callId, uid)
            val call = state.value
            check(call?.callId == callId && call.incoming) { "Arama artık mevcut değil." }
            if (call.status == "ringing") controller.acceptIncoming(uid)
            else check(call.status in setOf("preparing", "connecting", "accepted", "connected")) { "Arama artık mevcut değil." }
        }.also { answerJob = it }
    }

    fun controller(context: Context): NativeCallController {
        engine?.let { return it }
        val app = context.applicationContext
        return NativeCallController(app, NativeApi(), scope, { call ->
            val previous = mutableState.value
            mutableState.value = call
            if (previous?.callId != call?.callId || call?.status != "ringing") previous?.let { NativeNotificationCenter.dismissCall(app, it.callId) }
            if (call?.incoming == true && call.status == "ringing" && nativeCallShouldRing(call.quickMatchSessionId)) {
                NativeNotificationCenter.show(app, mapOf("kind" to "incoming_call", "callId" to call.callId,
                    "callerId" to call.peerId, "callerName" to call.peerName, "callerPhoto" to call.peerPhoto,
                    "callType" to call.type), null, null)
            }
            if (call != null && call.status in setOf("preparing", "connecting", "ringing", "accepted", "connected") && !call.incoming) {
                NativeCallService.update(app, call)
            } else if (call != null && call.status in setOf("connecting", "accepted", "connected")) {
                NativeCallService.update(app, call)
            }
        }).also { engine = it }
    }
}
