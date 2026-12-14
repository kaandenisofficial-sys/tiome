package tiome.denismedia.com.data

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import java.util.concurrent.atomic.AtomicBoolean

/** Bounded record streams. The injectable source also permits production-free runtime tests. */
fun interface NativeRealtimeRecords {
    fun subscribe(path: String, order: String, limit: Int, onRecords: (List<Map<String, Any?>>) -> Unit,
                  onError: (String) -> Unit): () -> Unit
}

class FirebaseNativeRealtimeRecords(private val database: FirebaseDatabase? = null) : NativeRealtimeRecords {
    override fun subscribe(path: String, order: String, limit: Int, onRecords: (List<Map<String, Any?>>) -> Unit,
                           onError: (String) -> Unit): () -> Unit {
        require(limit in 1..300)
        val closed = AtomicBoolean(false)
        val query = (database ?: FirebaseDatabase.getInstance()).getReference(path).orderByChild(order).limitToLast(limit)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (closed.get()) return
                val values = snapshot.children.mapNotNull { child ->
                    (child.value as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value }?.let {
                        if (it["id"] == null) it + ("id" to child.key.orEmpty()) else it
                    }
                }
                onRecords(values)
            }
            override fun onCancelled(error: DatabaseError) { if (!closed.get()) onError(error.message) }
        }
        query.addValueEventListener(listener)
        return { closed.set(true); query.removeEventListener(listener) }
    }
}
