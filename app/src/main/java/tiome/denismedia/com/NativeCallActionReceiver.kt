package tiome.denismedia.com

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import tiome.denismedia.com.data.NativeApi

class NativeCallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == NativeCallPipController.ACTION_HANGUP) {
            val id = intent.getStringExtra("callId").orEmpty()
            val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
            if (id.isBlank() || NativeCallSession.state.value?.callId != id) return
            val pending = goAsync()
            CoroutineScope(Dispatchers.Main.immediate).launch {
                try { runCatching { withTimeout(8_000L) { NativeCallSession.controller(context).hangup(uid) } } }
                finally { pending.finish() }
            }
            return
        }
        if (intent.action != NativeNotificationCenter.ACTION_DECLINE_CALL) return
        val id = intent.getStringExtra("callId").orEmpty()
        NativeNotificationCenter.dismissCall(context, id)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try { reject(context, id) } finally { pending.finish() }
        }
    }
    companion object {
        fun decline(context: Context, id: String) {
            context.sendBroadcast(Intent(context, NativeCallActionReceiver::class.java)
                .setAction(NativeNotificationCenter.ACTION_DECLINE_CALL).putExtra("callId", id))
        }
        private suspend fun reject(context: Context, id: String) {
            if (id.isBlank() || FirebaseAuth.getInstance().currentUser == null) return
            runCatching { withTimeout(8_000L) {
                val session = NativeCallSession.state.value
                if (session?.callId == id && session.incoming) {
                    val controller = NativeCallSession.controller(context)
                    val uid = FirebaseAuth.getInstance().currentUser!!.uid
                    if (session.status == "ringing") controller.rejectIncoming(uid) else controller.hangup(uid)
                }
                else NativeApi().notifyCallAction(id, "rejected", mapOf("status" to "rejected", "endedAt" to System.currentTimeMillis(), "endReason" to "rejected"))
            } }
        }
    }
}
