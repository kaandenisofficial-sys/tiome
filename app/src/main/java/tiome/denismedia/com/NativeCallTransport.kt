package tiome.denismedia.com

import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.tasks.await
import tiome.denismedia.com.data.NativeIceServer

typealias NativeCallRecord = Map<String, Any?>

interface NativeCallBackend {
    suspend fun loadCallIceServers(): List<NativeIceServer>
    suspend fun prepareCallRelay(callId: String): List<NativeIceServer> = loadCallIceServers()
    suspend fun renewCallRelay(callId: String) = Unit
    suspend fun releaseCallRelay(callId: String) = Unit
    suspend fun saveCallRecord(record: NativeCallRecord)
    suspend fun updateCallRecord(callId: String, patch: NativeCallRecord)
    suspend fun notifyIncomingCall(record: NativeCallRecord)
    suspend fun notifyCallAction(callId: String, action: String, patch: NativeCallRecord)
}

/** Production paths are retained; isolated tests can exchange real SDP without production writes. */
interface NativeCallTransport {
    suspend fun readCall(callId: String): NativeCallRecord?
    suspend fun update(updates: NativeCallRecord)
    suspend fun publishIce(callId: String, side: String, record: NativeCallRecord)
    fun incoming(uid: String, onData: (List<NativeCallRecord>) -> Unit, onError: (String) -> Unit): () -> Unit
    fun call(callId: String, onData: (NativeCallRecord?) -> Unit, onError: (String) -> Unit): () -> Unit
    fun ice(callId: String, side: String, onData: (String, NativeCallRecord) -> Unit, onError: (String) -> Unit): () -> Unit
}

class NativeFirebaseCallTransport(private val database: FirebaseDatabase = FirebaseDatabase.getInstance()) : NativeCallTransport {
    override suspend fun readCall(callId: String) = database.getReference("liveCalls/$callId").get().await().record()
    override suspend fun update(updates: NativeCallRecord) { database.reference.updateChildren(updates).await() }
    override suspend fun publishIce(callId: String, side: String, record: NativeCallRecord) {
        database.getReference("liveCallIce/$callId/$side").push().setValue(record).await()
    }
    override fun incoming(uid: String, onData: (List<NativeCallRecord>) -> Unit, onError: (String) -> Unit): () -> Unit {
        val query = database.getReference("incomingCalls/$uid").orderByChild("timestamp").limitToLast(3)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) { onData(snapshot.children.mapNotNull { it.record() }) }
            override fun onCancelled(error: DatabaseError) { onError(error.message) }
        }
        query.addValueEventListener(listener)
        return { query.removeEventListener(listener) }
    }
    override fun call(callId: String, onData: (NativeCallRecord?) -> Unit, onError: (String) -> Unit): () -> Unit {
        val query = database.getReference("liveCalls/$callId")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) { onData(snapshot.record()) }
            override fun onCancelled(error: DatabaseError) { onError(error.message) }
        }
        query.addValueEventListener(listener)
        return { query.removeEventListener(listener) }
    }
    override fun ice(callId: String, side: String, onData: (String, NativeCallRecord) -> Unit, onError: (String) -> Unit): () -> Unit {
        val query = database.getReference("liveCallIce/$callId/$side")
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) { snapshot.record()?.let { onData(snapshot.key.orEmpty(), it) } }
            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) { onError(error.message) }
        }
        query.addChildEventListener(listener)
        return { query.removeEventListener(listener) }
    }
    @Suppress("UNCHECKED_CAST")
    private fun DataSnapshot.record(): NativeCallRecord? = (value as? Map<String, Any?>)?.let { record ->
        if (record["id"] == null) record + ("id" to key.orEmpty()) else record
    }
}
