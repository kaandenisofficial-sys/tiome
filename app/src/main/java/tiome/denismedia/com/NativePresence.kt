package tiome.denismedia.com

import android.os.Handler
import android.os.Looper
import com.google.firebase.database.*

/** One foreground session; onDisconnect is armed before every reconnection publish. */
class NativePresenceSession(private val database: FirebaseDatabase? = null) {
    private val handler = Handler(Looper.getMainLooper())
    private var activeUid = ""
    private var generation = 0
    private var connected = false
    private var offset = 0L
    private var sessionRef: DatabaseReference? = null
    private var connectionRef: DatabaseReference? = null
    private var offsetRef: DatabaseReference? = null
    private var connectionListener: ValueEventListener? = null
    private var offsetListener: ValueEventListener? = null
    private var sessionListener: ValueEventListener? = null
    private val heartbeat = object : Runnable {
        override fun run() {
            if (!connected || sessionRef == null) return
            publish()
            handler.postDelayed(this, NATIVE_PRESENCE_HEARTBEAT_MS)
        }
    }

    fun start(uid: String) {
        val normalized = nativePresenceKey(uid)
        if (normalized.isBlank()) return stop()
        if (normalized == activeUid && sessionRef != null) return
        stop()
        activeUid = normalized
        val db = database ?: FirebaseDatabase.getInstance()
        val revision = generation
        val session = db.getReference("presence/$normalized").push()
        sessionRef = session
        // A real, tiny listener also works when disk persistence is disabled.
        sessionListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) = Unit
            override fun onCancelled(error: DatabaseError) = Unit
        }.also(session::addValueEventListener)
        offsetRef = db.getReference(".info/serverTimeOffset").also { ref ->
            offsetListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) { if (revision == generation) offset = (snapshot.value as? Number)?.toLong() ?: 0L }
                override fun onCancelled(error: DatabaseError) = Unit
            }.also(ref::addValueEventListener)
        }
        connectionRef = db.getReference(".info/connected").also { ref ->
            connectionListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (revision != generation) return
                    connected = snapshot.value == true
                    handler.removeCallbacks(heartbeat)
                    if (!connected) return
                    session.onDisconnect().removeValue().addOnSuccessListener {
                        if (revision == generation && connected && sessionRef === session) {
                            publish()
                            handler.removeCallbacks(heartbeat)
                            handler.postDelayed(heartbeat, NATIVE_PRESENCE_HEARTBEAT_MS)
                        }
                    }
                }
                override fun onCancelled(error: DatabaseError) { if (revision == generation) { connected = false; handler.removeCallbacks(heartbeat) } }
            }.also(ref::addValueEventListener)
        }
    }

    fun stop() {
        generation += 1
        handler.removeCallbacks(heartbeat)
        connected = false
        connectionListener?.let { connectionRef?.removeEventListener(it) }
        offsetListener?.let { offsetRef?.removeEventListener(it) }
        connectionListener = null; connectionRef = null; offsetListener = null; offsetRef = null
        val current = sessionRef
        sessionListener?.let { current?.removeEventListener(it) }; sessionListener = null
        sessionRef = null
        activeUid = ""
        offset = 0L
        current?.removeValue()?.addOnSuccessListener { current.onDisconnect().cancel() }
    }

    private fun publish() {
        if (!connected) return
        sessionRef?.setValue(
            mapOf(
                "online" to true,
                "connectedAt" to ServerValue.TIMESTAMP,
                "updatedAt" to ServerValue.TIMESTAMP,
                "expiresAt" to System.currentTimeMillis() + offset + NATIVE_PRESENCE_TTL_MS,
            ),
        )
    }

}

/** A visible-user stream. Expiry fires locally even when Firebase sends no new event. */
class NativePresenceObserver(private val database: FirebaseDatabase? = null) {
    fun subscribe(uid: String, onOnline: (Boolean) -> Unit): () -> Unit {
        val key = nativePresenceKey(uid)
        if (key.isBlank()) { onOnline(false); return {} }
        val db = database ?: FirebaseDatabase.getInstance()
        val handler = Handler(Looper.getMainLooper())
        var closed = false
        var connected = false
        var offset = 0L
        var sessions = emptyList<Map<*, *>>()
        var expiry: Runnable? = null
        var last: Boolean? = null
        fun evaluate() {
            if (closed) return
            expiry?.let(handler::removeCallbacks)
            val now = System.currentTimeMillis() + offset
            val deadline = sessions.maxOfOrNull { nativePresenceDeadline(it, now) } ?: 0L
            val online = connected && deadline > now
            if (online != last) { last = online; onOnline(online) }
            if (online) expiry = Runnable { evaluate() }.also { handler.postDelayed(it, (deadline - now + 1L).coerceAtLeast(1L)) }
        }
        val sessionRef = db.getReference("presence/$key")
        val connectionRef = db.getReference(".info/connected")
        val offsetRef = db.getReference(".info/serverTimeOffset")
        val sessionListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (closed) return
                sessions = snapshot.children.mapNotNull { it.value as? Map<*, *> }; evaluate()
            }
            override fun onCancelled(error: DatabaseError) { sessions = emptyList(); evaluate() }
        }
        val connectionListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) { connected = snapshot.value == true; evaluate() }
            override fun onCancelled(error: DatabaseError) { connected = false; evaluate() }
        }
        val offsetListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) { offset = (snapshot.value as? Number)?.toLong() ?: 0L; evaluate() }
            override fun onCancelled(error: DatabaseError) = Unit
        }
        sessionRef.addValueEventListener(sessionListener); connectionRef.addValueEventListener(connectionListener); offsetRef.addValueEventListener(offsetListener)
        return {
            closed = true; expiry?.let(handler::removeCallbacks)
            sessionRef.removeEventListener(sessionListener); connectionRef.removeEventListener(connectionListener); offsetRef.removeEventListener(offsetListener)
        }
    }
}
