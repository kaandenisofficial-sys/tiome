package tiome.denismedia.com.data

import com.google.firebase.database.*
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.gson.Gson
import com.google.gson.JsonObject

/** Only account-scoped records. No collection-wide realtime downloads. */
class NativeAccountRealtime(
    private val store: FirebaseFirestore = NativeFirestore.instance(),
    private val realtime: FirebaseDatabase = FirebaseDatabase.getInstance(),
) {
    private val gson = Gson()
    private val registrations = mutableListOf<ListenerRegistration>()
    private var profileReference: DatabaseReference? = null
    private var profileListener: ValueEventListener? = null
    private var generation = 0

    fun listen(uid: String, onInteractionsChanged: () -> Unit, onBlocks: (List<NativeBlock>) -> Unit, onProfile: (NativeProfile) -> Unit) {
        close()
        if (uid.isBlank()) return
        val revision = generation
        listOf("from", "to").forEach { field ->
            registrations += store.collection("swipes").whereEqualTo(field, uid).limit(300).addSnapshotListener { snapshot, error ->
                if (generation == revision && error == null && snapshot != null && !snapshot.metadata.isFromCache) {
                    onInteractionsChanged()
                }
            }
        }
        registrations += store.collection("blocks").whereEqualTo("from", uid).limit(200).addSnapshotListener { snapshot, error ->
            if (generation != revision || error != null || snapshot == null || (snapshot.metadata.isFromCache && snapshot.isEmpty)) return@addSnapshotListener
            onBlocks(snapshot.documents.map { document ->
                NativeBlock.fromJson(gson.toJsonTree(document.data).asJsonObject.apply { if (!has("id")) addProperty("id", document.id) })
            }.sortedByDescending { it.timestamp })
        }
        registrations += store.collection("users").document(uid).addSnapshotListener { snapshot, error ->
            if (generation == revision && error == null && snapshot?.exists() == true) {
                val raw = gson.toJsonTree(snapshot.data).asJsonObject.apply { addProperty("id", uid) }
                runCatching { nativeStartupProfile(raw) }.getOrNull()?.let(onProfile)
            }
        }
        profileReference = realtime.getReference("store/users/$uid")
        profileListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (generation != revision || !snapshot.exists()) return
                val raw = gson.toJsonTree(snapshot.value).asJsonObject.apply { addProperty("id", uid) }
                runCatching { nativeStartupProfile(raw) }.getOrNull()?.let(onProfile)
            }
            override fun onCancelled(error: DatabaseError) = Unit
        }.also { profileReference?.addValueEventListener(it) }
    }

    fun close() {
        generation += 1
        registrations.forEach { it.remove() }; registrations.clear()
        profileListener?.let { profileReference?.removeEventListener(it) }
        profileReference = null; profileListener = null
    }
}
