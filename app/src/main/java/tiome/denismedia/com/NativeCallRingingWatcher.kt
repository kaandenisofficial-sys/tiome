package tiome.denismedia.com

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import kotlinx.coroutines.*

/** One bounded listener per ringing call; remote acceptance/hangup stops the system ringtone. */
internal object NativeCallRingingWatcher {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val watches = mutableMapOf<String, () -> Unit>()
    fun watch(context: Context, callId: String, expiresAt: Long) {
        scope.launch {
            if (watches.containsKey(callId) || FirebaseAuth.getInstance().currentUser == null) return@launch
            val ref = FirebaseDatabase.getInstance().getReference("liveCalls/$callId")
            val timeout = scope.launch {
                delay((expiresAt - System.currentTimeMillis()).coerceIn(1L, 30_000L))
                NativeNotificationCenter.dismissCall(context, callId)
            }
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (snapshot.exists() && snapshot.child("status").value?.toString() != "ringing")
                        NativeNotificationCenter.dismissCall(context, callId)
                }
                override fun onCancelled(error: DatabaseError) { stop(callId) }
            }
            watches[callId] = { ref.removeEventListener(listener); timeout.cancel() }
            ref.addValueEventListener(listener)
        }
    }
    fun stop(callId: String) { scope.launch { watches.remove(callId)?.invoke() } }
}
