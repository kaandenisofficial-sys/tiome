package tiome.denismedia.com.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.database.FirebaseDatabase
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.CancellationException
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.math.*

class NativeApiException(
    val statusCode: Int,
    override val message: String,
) : IllegalStateException(message)

/**
 * The store endpoint is ordered by serverUpdatedAt descending.  Keep the
 * oldest timestamp returned by a page so the next request advances to older
 * data instead of repeatedly requesting the first page.
 */
data class NativeDiscoveryBatch(
    val profiles: List<NativeProfile>,
    val nextCursor: Long,
    val endReached: Boolean = false,
    val geoCursor: String = "",
)

data class NativeInteractions(
    val likedYou: List<NativeProfile>,
    val matches: List<NativeProfile>,
    val likedProfiles: List<NativeProfile> = emptyList(),
    val passedProfiles: List<NativeProfile> = emptyList(),
) {
    internal fun afterSwipe(profile: NativeProfile, liked: Boolean, matched: Boolean = false): NativeInteractions {
        val id = profile.id
        return copy(
            likedYou = likedYou.filterNot { it.id == id },
            matches = when {
                matched && matches.none { it.id == id } -> listOf(profile) + matches
                !liked -> matches.filterNot { it.id == id }
                else -> matches
            },
            likedProfiles = if (liked) listOf(profile) + likedProfiles.filterNot { it.id == id } else likedProfiles.filterNot { it.id == id },
            passedProfiles = if (liked) passedProfiles.filterNot { it.id == id } else listOf(profile) + passedProfiles.filterNot { it.id == id },
        )
    }
}

class NativeApi(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val realtime: FirebaseDatabase = FirebaseDatabase.getInstance(),
    private val apiBase: String = API_BASE,
    private val geoApiBase: String = if (apiBase == API_BASE) GEO_API_BASE else apiBase,
    private val firestore: FirebaseFirestore = NativeFirestore.instance(),
) : tiome.denismedia.com.NativeCallBackend, NativeQuickVideoBackend {
    var onDailyUsage: (String, NativeDailyUsage) -> Unit = { _, _ -> }
    var onDailyLimit: (String, NativeDailyFeature) -> Unit = { _, _ -> }

    suspend fun loadDailyUsage(): NativeDailyUsage {
        val uid = auth.currentUser?.uid ?: throw NativeApiException(401, "Google session required.")
        val usage = NativeDailyUsage.fromJson(parseJsonObject(request("GET", "/api/premium/usage")))
        if (auth.currentUser?.uid != uid) throw CancellationException("Account changed.")
        onDailyUsage(uid, usage)
        return usage
    }

    suspend fun <T> withDailyUsage(feature: NativeDailyFeature, operationId: String, resources: List<String> = listOf(operationId), owner: String = "", action: suspend () -> T): T {
        val uid = auth.currentUser?.uid ?: throw NativeApiException(401, "Google session required.")
        val body = JsonObject().apply {
            addProperty("feature", feature.key); addProperty("operationId", operationId)
            add("resources", gson.toJsonTree(resources)); if (owner.isNotBlank()) addProperty("owner", owner)
        }
        val usage = NativeDailyUsage.fromJson(parseJsonObject(request("POST", "/api/premium/claim", body)))
        if (auth.currentUser?.uid != uid) throw CancellationException("Account changed.")
        onDailyUsage(uid, usage)
        try { return action() } catch (error: Throwable) {
            // A lost acknowledgement must not refund a message/post that reached the server.
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                if (auth.currentUser?.uid == uid) runCatching {
                    withTimeout(6_000L) {
                        val released = NativeDailyUsage.fromJson(parseJsonObject(request("POST", "/api/premium/release", body)))
                        onDailyUsage(uid, released)
                    }
                }
            }
            throw error
        }
    }
    private val gson = Gson()
    private val callRelayLeases = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    private val interactionProfiles = mutableMapOf<String, NativeProfile>()
    private var interactionOwner = ""
    private var quickVideoServerOffset = 0L
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private suspend fun authHeader(required: Boolean = true): String? {
        val user = auth.currentUser
        if (user == null) {
            if (required) throw NativeApiException(401, "Google session required.")
            return null
        }
        val token = withTimeout(10_000L) { user.getIdToken(false).await() }.token.orEmpty()
        if (token.isBlank() && required) throw NativeApiException(401, "Google session expired.")
        return token.takeIf { it.isNotBlank() }
    }

    suspend fun translateMessage(messageId: String, targetLanguage: String): tiome.denismedia.com.NativeMessageTranslation {
        val result = parseJsonObject(withTimeout(18_000L) {
            request("POST", "/api/translation", JsonObject().apply {
                addProperty("messageId", messageId); addProperty("targetLanguage", targetLanguage)
            }, base = tiome.denismedia.com.BuildConfig.TIOME_TRANSLATION_API_URL)
        })
        return tiome.denismedia.com.NativeMessageTranslation(result.string("messageId"), result.string("sourceHash"),
            result.string("sourceLanguage"), result.string("targetLanguage"), result.string("translatedText"), result.boolean("sameLanguage"))
    }

    private suspend fun request(
        method: String,
        path: String,
        body: JsonObject? = null,
        authenticated: Boolean = true,
        base: String = apiBase,
    ): String = withContext(Dispatchers.IO) {
        val requestUid = auth.currentUser?.uid.orEmpty()
        val requestBuilder = Request.Builder()
            .url("$base$path")
            .header("Accept", "application/json")

        authHeader(authenticated)?.let { requestBuilder.header("Authorization", "Bearer $it") }
        if (body != null) {
            requestBuilder.header("Content-Type", "application/json")
        }
        val requestBody = body?.toString()?.toRequestBody(JSON_MEDIA_TYPE)
        when (method) {
            "GET" -> requestBuilder.get()
            "POST" -> requestBuilder.post(requestBody ?: EMPTY_JSON_BODY)
            "PUT" -> requestBuilder.put(requestBody ?: EMPTY_JSON_BODY)
            "DELETE" -> if (requestBody != null) requestBuilder.delete(requestBody) else requestBuilder.delete()
            else -> error("Unsupported HTTP method: $method")
        }

        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(requestBuilder.build())
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, error: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use {
                            val text = it.body?.string().orEmpty()
                            if (!it.isSuccessful) {
                                val json = runCatching { parseJsonObject(text) }.getOrNull()
                                if (it.code == 429 && path.startsWith("/api/quick-video/") && json?.boolean("limitReached") == true) {
                                    if (auth.currentUser?.uid == requestUid) onDailyLimit(requestUid, NativeDailyFeature.QuickVideo)
                                    throw NativeDailyLimitException(NativeDailyFeature.QuickVideo)
                                }
                                if (it.code == 402 && json?.string("code") == "daily_limit") {
                                    NativeDailyFeature.fromKey(json.string("feature"))?.let { feature ->
                                        if (auth.currentUser?.uid == requestUid) onDailyLimit(requestUid, feature)
                                        throw NativeDailyLimitException(feature)
                                    }
                                }
                                val error = json?.string("error").orEmpty()
                                throw NativeApiException(it.code, error.ifBlank { "Server request failed (${it.code})." })
                            }
                            text
                        }
                    }
                    if (continuation.isActive) result.fold(continuation::resume, continuation::resumeWithException)
                }
            })
        }
    }

    suspend fun currentProfileOrNull(): NativeProfile? {
        val user = auth.currentUser ?: return null
        val uid = user.uid
        val email = user.email?.trim()?.lowercase().orEmpty()
        val provisioned = firstReliableNativeLookup(sources = listOf(
            {
                startupServerProfile("/api/store/users/${encodePath(uid)}")
                    ?: if (email.isBlank()) null else startupServerProfile("/api/store/users-by-email/${encodePath(email)}")
            },
            {
                firestoreStartupProfile(uid)
                    ?: if (email.isBlank()) null else firestoreStartupProfileByEmail(email)
            },
        ))
        if (auth.currentUser?.uid != uid) throw CancellationException("Account changed during profile lookup.")
        if (provisioned == null) return null
        if (provisioned.id == uid) return provisioned
        val body = JsonObject().apply { addProperty("recordId", provisioned.id) }
        val claimed = withTimeout(12_000L) {
            parseJsonObject(request("POST", "/api/users/claim-provisioned-profile", body))
                .get("profile")?.asObjectOrNull()?.let(::nativeStartupProfile)
                ?: throw NativeIncompleteProfileException()
        }
        if (auth.currentUser?.uid != uid) throw CancellationException("Account changed during profile claim.")
        require(claimed.id == uid) { "Claimed profile owner differs from the signed-in account." }
        // Only the server can transfer admin-prepared verified profiles. Never copy approval flags from the client.
        return claimed
    }

    private suspend fun startupServerProfile(path: String): NativeProfile? = try {
        nativeStartupProfile(parseJsonObject(request("GET", path)))
    } catch (error: NativeApiException) {
        if (error.statusCode == 404) null else throw error
    }

    private suspend fun firestoreStartupProfile(uid: String): NativeProfile? {
        val document = firestore.collection("users").document(uid).get(Source.SERVER).await()
        if (!document.exists()) return null
        return nativeStartupProfile(gson.toJsonTree(document.data).asJsonObject.apply { addProperty("id", uid) })
    }

    private suspend fun firestoreStartupProfileByEmail(email: String): NativeProfile? {
        val documents = firestore.collection("users").whereEqualTo("email", email).limit(3).get(Source.SERVER).await().documents
        var incomplete: NativeIncompleteProfileException? = null
        documents.forEach { document ->
            try {
                nativeStartupProfile(gson.toJsonTree(document.data).asJsonObject.apply { addProperty("id", document.id) })
                    ?.let { return it }
            } catch (error: NativeIncompleteProfileException) { incomplete = error }
        }
        incomplete?.let { throw it }
        return null
    }

    private suspend fun loadUserIfExists(uid: String): NativeProfile? = try {
        loadUser(uid)
    } catch (error: NativeApiException) {
        if (error.statusCode == 404) null else throw error
    }

    private suspend fun loadUserByEmailIfExists(email: String): NativeProfile? = try {
        loadUserByEmail(email)
    } catch (error: NativeApiException) {
        if (error.statusCode == 404) null else throw error
    }

    private suspend fun firestoreProfileOrNull(uid: String): NativeProfile? {
        val document = firestore.collection("users").document(uid).get().await()
        if (!document.exists()) return null
        val raw = gson.toJsonTree(document.data ?: emptyMap<String, Any>()).asJsonObject.apply {
            if (!has("id")) addProperty("id", uid)
        }
        return NativeProfile.fromJson(raw)
    }

    private suspend fun firestoreProfileByEmailOrNull(email: String): NativeProfile? {
        val normalized = email.trim().lowercase()
        if (normalized.isBlank()) return null
        val document = firestore.collection("users")
            .whereEqualTo("email", normalized)
            .limit(1)
            .get()
            .await()
            .documents
            .firstOrNull()
            ?: return null
        val raw = gson.toJsonTree(document.data ?: emptyMap<String, Any>()).asJsonObject.apply {
            if (!has("id")) addProperty("id", document.id)
        }
        return NativeProfile.fromJson(raw)
    }

    suspend fun loadUser(uid: String): NativeProfile {
        val server = runCatching {
            NativeProfile.fromJson(parseJsonObject(request("GET", "/api/store/users/${encodePath(uid)}")))
        }
        server.getOrNull()?.let { return it }
        firestoreProfileOrNull(uid)?.let { return it }
        throw server.exceptionOrNull() ?: NativeApiException(404, "Firebase user was not found.")
    }

    suspend fun loadUserByEmail(email: String): NativeProfile {
        val server = runCatching {
            NativeProfile.fromJson(parseJsonObject(request("GET", "/api/store/users-by-email/${encodePath(email)}")))
        }
        server.getOrNull()?.let { return it }
        firestoreProfileByEmailOrNull(email)?.let { return it }
        throw server.exceptionOrNull() ?: NativeApiException(404, "Firebase user was not found.")
    }

    suspend fun searchUsers(username: String): List<NativeProfile> {
        val normalized = username.trim().removePrefix("@").lowercase()
        if (normalized.length < 2) return emptyList()
        val server = runCatching {
            val response = request(
                "GET",
                "/api/users/search?username=${encodeQuery(normalized)}&limit=3",
                authenticated = true,
            )
            parseJsonArray(response).mapNotNull { it.asObjectOrNull()?.let(NativeProfile::fromJson) }
        }
        server.getOrNull()?.let { return it }
        return firestore.collection("users")
            .whereGreaterThanOrEqualTo("usernameLower", normalized)
            .whereLessThanOrEqualTo("usernameLower", "$normalized\uf8ff")
            .limit(3)
            .get()
            .await()
            .documents
            .mapNotNull { document ->
                val raw = gson.toJsonTree(document.data ?: emptyMap<String, Any>()).asJsonObject.apply {
                    if (!has("id")) addProperty("id", document.id)
                }
                runCatching { NativeProfile.fromJson(raw) }.getOrNull()
            }
    }

    suspend fun isUsernameAvailable(username: String): Boolean {
        val normalized = username.trim().removePrefix("@").lowercase().take(10)
        if (!Regex("^[a-z][a-z0-9._]{1,9}$").matches(normalized)) return false
        val server = runCatching {
            val root = parseJsonObject(
                request("GET", "/api/users/username-available?username=${encodeQuery(normalized)}", authenticated = true),
            )
            root.boolean("valid") && root.boolean("available")
        }
        server.getOrNull()?.let { return it }
        val currentUid = auth.currentUser?.uid.orEmpty()
        val matches = firestore.collection("users")
            .whereEqualTo("usernameLower", normalized)
            .limit(2)
            .get()
            .await()
            .documents
        return matches.none { it.id != currentUid }
    }

    suspend fun loadDiscoveryBatch(
        viewer: NativeProfile,
        limit: Int,
        cursor: Long = 0L,
        excludedIds: Set<String> = emptySet(),
        geoCursor: String = "",
    ): NativeDiscoveryBatch {
        val requestedSize = limit.coerceIn(1, 10)
        if (viewer.location == null) {
            return NativeDiscoveryBatch(emptyList(), cursor, endReached = true)
        }
        val indexed = runCatching {
            val body = JsonObject().apply {
                addProperty("limit", requestedSize)
                addProperty("cursor", geoCursor)
                add("excludedIds", gson.toJsonTree(excludedIds.take(2_000)))
            }
            val root = parseJsonObject(request("POST", "/api/discovery/page", body, base = geoApiBase))
            val items = root.getAsJsonArray("profiles") ?: JsonArray()
            NativeDiscoveryBatch(items.mapNotNull { it.asObjectOrNull()?.let(NativeProfile::fromJson) }
                .filter { it.id != viewer.id && it.id !in excludedIds }.take(requestedSize), 0L,
                root.boolean("endReached"), root.string("cursor"))
        }
        indexed.getOrNull()?.let { return it }
        val indexedError = indexed.exceptionOrNull()
        if (indexedError is kotlinx.coroutines.CancellationException) throw indexedError
        // Compatibility for an older backend only. Never scan all users when the geo service is merely slow.
        if (indexedError !is NativeApiException || indexedError.statusCode != 404) throw indexedError!!
        val query = buildString {
            append("/api/store/users?limit=$requestedSize")
            if (cursor > 0L) append("&cursor=$cursor")
        }
        val records = parseJsonArray(request("GET", query)).mapNotNull { item ->
            item.asObjectOrNull()?.let(NativeProfile::fromJson)
        }
        val nextCursor = nextDiscoveryCursor(records, cursor)
        val endReached = isDiscoveryPageEndReached(records.size, requestedSize, cursor, nextCursor)
        val profiles = records.asSequence()
            .filter { candidate ->
                candidate.id.isNotBlank() &&
                    candidate.id != viewer.id &&
                    candidate.id !in excludedIds &&
                    !candidate.isDiscoveryHidden &&
                    candidate.location != null
            }
            .filter { candidate -> genderMatches(viewer.interestedIn, candidate.gender) }
            .filter { candidate -> genderMatches(candidate.interestedIn, viewer.gender) }
            .mapNotNull { candidate ->
                calculateDistanceKm(viewer.location, candidate.location)?.let { distance ->
                    candidate.copy(distanceKm = distance)
                }
            }
            .filter { candidate ->
                viewer.globalDiscoveryEnabled || candidate.distanceKm?.let { it <= viewer.maxDistance.toDouble() } == true
            }
            .sortedWith(compareBy<NativeProfile> { it.distanceKm ?: Double.MAX_VALUE }.thenByDescending { it.updatedAt })
            .toList()
        return NativeDiscoveryBatch(profiles = profiles, nextCursor = nextCursor, endReached = endReached)
    }

    suspend fun loadProcessedDiscoveryIds(viewerId: String): Set<String> {
        if (viewerId.isBlank()) return emptySet()
        return loadSwipeRecords("from", viewerId)
            .filter {
                it.string("from") == viewerId && it.swipeAction().isNotBlank()
            }
            .map { it.string("to") }
            .filter { it.isNotBlank() }
            .toSet()
    }

    /** Reads swipe history from the HTTP store, then Firebase when the API is unavailable. */
    private suspend fun loadSwipeRecords(field: String, value: String): List<JsonObject> {
        if (field.isBlank() || value.isBlank()) return emptyList()
        val server = runCatching {
            parseJsonArray(request("GET", "/api/store/swipes?field=${encodeQuery(field)}&eq=${encodeQuery(value)}&limit=300"))
                .mapNotNull { it.asObjectOrNull() }
        }
        server.getOrNull()?.let { return it }
        val failure = server.exceptionOrNull()
        if (failure is CancellationException) throw failure
        val docs = firestore.collection("swipes")
            .whereEqualTo(field, value)
            .limit(300)
            .get()
            .await()
            .documents
        return docs.map { document ->
            gson.toJsonTree(document.data ?: emptyMap<String, Any>()).asJsonObject.apply {
                if (!has("id")) addProperty("id", document.id)
            }
        }
    }

    suspend fun hasIncomingLike(viewerId: String, candidateId: String): Boolean {
        if (viewerId.isBlank() || candidateId.isBlank()) return false
        val swipeId = "${candidateId}_${viewerId}"
        val raw = try {
            parseJsonObject(request("GET", "/api/store/swipes/${encodePath(swipeId)}"))
        } catch (error: NativeApiException) {
            if (error.statusCode == 404) return false
            throw error
        }
        return raw.string("from") == candidateId && raw.string("to") == viewerId && raw.swipeAction() == "like"
    }

    suspend fun loadInteractions(viewerId: String, knownProfiles: List<NativeProfile> = emptyList()): NativeInteractions {
        if (viewerId.isBlank()) return NativeInteractions(emptyList(), emptyList())
        val (sentRecords, receivedRecords) = coroutineScope {
            val sent = async { loadSwipeRecords("from", viewerId) }
            val received = async { loadSwipeRecords("to", viewerId) }
            sent.await() to received.await()
        }
        return buildInteractions(viewerId, sentRecords, receivedRecords, knownProfiles)
    }

    private fun JsonObject.swipeAction(): String = when (string("action").ifBlank { string("status") }) {
        "like", "liked", "matched" -> "like"
        "pass", "passed" -> "pass"
        else -> ""
    }

    private suspend fun buildInteractions(viewerId: String, sentRecords: List<JsonObject>, receivedRecords: List<JsonObject>, knownProfiles: List<NativeProfile>): NativeInteractions {
        if (interactionOwner != viewerId) { interactionProfiles.clear(); interactionOwner = viewerId }
        knownProfiles.filter { it.id.isNotBlank() }.forEach { interactionProfiles[it.id] = it }

        fun latest(records: List<JsonObject>, ownerKey: String, peerKey: String): Map<String, JsonObject> = records
            .asSequence()
            .filter { it.string(ownerKey) == viewerId && it.string(peerKey).isNotBlank() && it.swipeAction().isNotBlank() }
            .sortedBy { it.long("timestamp").takeIf { time -> time > 0L } ?: it.long("serverUpdatedAt") }
            .associateBy { it.string(peerKey) }

        val sent = latest(sentRecords, "from", "to").mapValues { it.value.swipeAction() }
        val latestReceived = latest(receivedRecords, "to", "from")
        val received = latestReceived.mapValues { it.value.swipeAction() }
        val newestPasses = sent.entries.toList().asReversed().filter { it.value == "pass" }.map { it.key }
        val candidateIds = (sent.keys.reversed() + received.keys.reversed())
            .asSequence()
            .filter { it != viewerId }
            .distinct()
            .take(80)
            .toList()
        val profiles = linkedMapOf<String, NativeProfile>()
        candidateIds.chunked(4).forEach { chunk ->
            coroutineScope {
                chunk.map { id -> id to async { interactionProfiles[id] ?: runCatching { loadUser(id) }.getOrNull() } }
                    .forEach { (id, deferred) -> deferred.await()?.let { profiles[id] = it; interactionProfiles[id] = it } }
            }
        }
        val matches = candidateIds.mapNotNull { id ->
            profiles[id]?.takeIf { sent[id] == "like" && received[id] == "like" }
        }
        val likedYou = candidateIds.mapNotNull { id ->
            profiles[id]?.takeIf { received[id] == "like" && sent[id].isNullOrBlank() }
                ?.copy(likeNote = latestReceived[id]?.string("note")?.take(20))
        }
        val likedProfiles = sent.filterValues { it == "like" }.keys.mapNotNull { profiles[it] }
        val passedProfiles = newestPasses.mapNotNull { profiles[it] }
        return NativeInteractions(
            likedYou = likedYou,
            matches = matches,
            likedProfiles = likedProfiles,
            passedProfiles = passedProfiles,
        )
    }

    suspend fun deleteSwipe(viewerId: String, targetId: String) {
        if (viewerId.isBlank() || targetId.isBlank()) return
        val swipeId = "${viewerId}_${targetId}"
        val server = runCatching {
            request("DELETE", "/api/store/swipes/${encodePath(swipeId)}")
        }
        if (server.isSuccess) return
        val firebase = runCatching {
            firestore.collection("swipes").document(swipeId).delete().await()
        }
        if (firebase.isFailure) {
            throw server.exceptionOrNull() ?: firebase.exceptionOrNull() ?: NativeApiException(503, "Swipe could not be removed.")
        }
    }

    suspend fun loadBlocks(viewerId: String): List<NativeBlock> {
        if (viewerId.isBlank()) return emptyList()
        return parseJsonArray(
            request("GET", "/api/store/blocks?field=from&eq=${encodeQuery(viewerId)}&limit=200"),
        ).mapNotNull { it.asObjectOrNull()?.let(NativeBlock::fromJson) }
            .sortedByDescending { it.timestamp }
    }

    suspend fun deleteBlock(blockId: String) {
        if (blockId.isBlank()) return
        request("DELETE", "/api/store/blocks/${encodePath(blockId)}")
    }

    suspend fun deleteAccount(uid: String) {
        if (uid.isBlank()) return
        request("DELETE", "/api/account-delete/${encodePath(uid)}")
    }

    suspend fun loadStories(limit: Int = 100): List<NativeStory> = parseJsonArray(
        request("GET", "/api/store/stories?limit=${limit.coerceIn(1, 300)}"),
    ).mapNotNull { it.asObjectOrNull()?.let(NativeStory::fromJson) }
        .filter { it.isActive }
        .sortedByDescending { it.createdAt }

    suspend fun markStoryViewed(storyId: String, viewer: NativeProfile? = null) {
        if (storyId.isBlank()) return
        val serverResult = runCatching {
            request("POST", "/api/stories/${encodePath(storyId)}/views", JsonObject())
        }
        if (serverResult.isSuccess) return

        val resolvedViewer = viewer ?: currentProfileOrNull()
        val viewerId = resolvedViewer?.id.orEmpty().ifBlank { auth.currentUser?.uid.orEmpty() }
        if (viewerId.isBlank()) throw serverResult.exceptionOrNull() ?: IllegalStateException("Story view could not be recorded.")
        val viewedAt = System.currentTimeMillis()
        val storyKey = realtimeSafeKey(storyId)
        val viewerKey = realtimeSafeKey(viewerId)
        val viewersRef = realtime.reference.child("storyViews").child(storyKey)
        val viewerRef = viewersRef.child(viewerKey)
        val wasRecorded = viewerRef.get().await().exists()
        viewerRef.setValue(
            mapOf(
                "viewerId" to viewerId,
                "viewerName" to (resolvedViewer?.displayName ?: auth.currentUser?.displayName.orEmpty()).ifBlank { "Tiome kullanıcısı" },
                "viewerPhoto" to (resolvedViewer?.primaryImage ?: auth.currentUser?.photoUrl?.toString().orEmpty()),
                "viewedAt" to viewedAt,
            ),
        ).await()
        if (!wasRecorded) {
            val count = viewersRef.get().await().childrenCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            realtime.reference.child("storyViewMeta").child(storyKey).updateChildren(
                mapOf("viewCount" to count, "updatedAt" to viewedAt),
            ).await()
        }
    }

    override suspend fun loadCallIceServers(): List<NativeIceServer> = prepareCallRelay("")

    override suspend fun prepareCallRelay(callId: String): List<NativeIceServer> {
        val defaults = listOf(
            NativeIceServer(listOf("stun:stun.l.google.com:19302")),
            NativeIceServer(listOf("stun:stun1.l.google.com:19302")),
            NativeIceServer(listOf("stun:stun2.l.google.com:19302")),
            NativeIceServer(listOf("stun:stun3.l.google.com:19302")),
        )
        val query = "?relayProtocol=2&callId=${encodePath(callId)}"
        val configuration = withTimeout(NATIVE_CALL_RELAY_WAIT_MS) {
            awaitNativeCallRelay(
                read = { nativeCallRelayConfiguration(parseJsonObject(withTimeout(15_000L) {
                    request("GET", "/api/call/ice-config$query")
                })) },
                onSnapshot = { if (callId.isNotBlank() && it.onDemand) callRelayLeases[callId] = true },
                retryable = { it is IOException || it is kotlinx.coroutines.TimeoutCancellationException ||
                    (it is NativeApiException && (it.statusCode == 408 || it.statusCode == 429 || it.statusCode >= 500)) },
            )
        }
        // Fetch readiness on EVERY call. Cached TURN credentials cannot wake a stopped VM.
        return (defaults + configuration.servers).distinctBy { it.urls.joinToString("|") + it.username }
    }

    override suspend fun renewCallRelay(callId: String) {
        if (callRelayLeases[callId] != true) return
        withTimeout(8_000L) { request("POST", "/api/call/relay-lease", JsonObject().apply {
            addProperty("callId", callId); addProperty("action", "renew")
        }) }
    }

    override suspend fun releaseCallRelay(callId: String) {
        if (callRelayLeases.remove(callId) != true) return
        withTimeout(8_000L) { request("POST", "/api/call/relay-lease", JsonObject().apply {
            addProperty("callId", callId); addProperty("action", "release")
        }) }
    }

    override suspend fun saveCallRecord(record: Map<String, Any?>) {
        val data = gson.toJsonTree(record).asJsonObject
        val id = data.string("id")
        if (id.isBlank()) return
        request("POST", "/api/store/calls", JsonObject().apply {
            addProperty("id", id)
            add("data", data)
        })
    }

    override suspend fun updateCallRecord(callId: String, patch: Map<String, Any?>) {
        if (callId.isBlank()) return
        request(
            "PUT",
            "/api/store/calls/${encodePath(callId)}",
            JsonObject().apply { add("data", gson.toJsonTree(patch).asJsonObject) },
        )
    }

    override suspend fun notifyIncomingCall(record: Map<String, Any?>) {
        request("POST", "/api/calls/notify", JsonObject().apply { add("call", gson.toJsonTree(record).asJsonObject) })
    }

    /** Push delivery reads the RTDB-backed user first; token registration alone only updates Firestore. */
    suspend fun synchronizeRegisteredPushToken(uid: String, token: String) {
        require(auth.currentUser?.uid == uid && token.isNotBlank())
        request("PUT", "/api/store/users/${encodePath(uid)}", JsonObject().apply {
            add("data", JsonObject().apply {
                addProperty("pushToken", token)
                addProperty("pushEnabled", true)
                addProperty("pushTokenUpdatedAt", System.currentTimeMillis())
            })
        })
    }

    override suspend fun notifyCallAction(callId: String, action: String, patch: Map<String, Any?>) {
        val body = gson.toJsonTree(patch).asJsonObject.apply {
            addProperty("callId", callId)
            addProperty("action", action)
        }
        request("POST", "/api/calls/action", body)
    }

    suspend fun loadStoryViewers(storyId: String): NativeStoryViewers = coroutineScope {
        require(storyId.isNotBlank()) { "Story is required." }
        val serverDeferred = async {
            runCatching {
                val root = parseJsonObject(request("GET", "/api/stories/${encodePath(storyId)}/viewers?limit=80"))
                val viewers = (root.get("viewers")?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray())
                    .mapNotNull { item ->
                        val raw = item.asObjectOrNull() ?: return@mapNotNull null
                        NativeStoryViewer(
                            id = raw.string("viewerId"),
                            name = raw.string("viewerName").ifBlank { "Tiome" },
                            photo = raw.string("viewerPhoto"),
                            viewedAt = raw.long("viewedAt"),
                        )
                    }
                NativeStoryViewers(storyId, root.int("viewCount"), viewers)
            }
        }
        val realtimeDeferred = async {
            runCatching {
                val safeId = realtimeSafeKey(storyId)
                val viewersSnapshot = realtime.reference.child("storyViews").child(safeId).orderByChild("viewedAt").limitToLast(80).get().await()
                val metaSnapshot = realtime.reference.child("storyViewMeta").child(safeId).get().await()
                val viewers = viewersSnapshot.children.mapNotNull { child ->
                    val viewerId = child.child("viewerId").getValue(String::class.java).orEmpty()
                        .ifBlank { child.key.orEmpty() }
                    if (viewerId.isBlank()) return@mapNotNull null
                    NativeStoryViewer(
                        id = viewerId,
                        name = child.child("viewerName").getValue(String::class.java).orEmpty().ifBlank { "Tiome" },
                        photo = child.child("viewerPhoto").getValue(String::class.java).orEmpty(),
                        viewedAt = child.child("viewedAt").getValue(Long::class.java) ?: 0L,
                    )
                }.sortedByDescending { it.viewedAt }.take(80)
                val count = (metaSnapshot.child("viewCount").getValue(Long::class.java) ?: viewersSnapshot.childrenCount)
                    .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                NativeStoryViewers(storyId, count, viewers)
            }
        }
        val server = serverDeferred.await()
        val live = realtimeDeferred.await()
        if (server.isFailure && live.isFailure) throw server.exceptionOrNull() ?: live.exceptionOrNull() ?: IllegalStateException("Story viewers could not load.")
        val serverValue = server.getOrNull()
        val liveValue = live.getOrNull()
        val merged = (serverValue?.viewers.orEmpty() + liveValue?.viewers.orEmpty())
            .groupBy { it.id }
            .mapNotNull { (_, records) -> records.maxByOrNull { it.viewedAt } }
            .sortedByDescending { it.viewedAt }
            .take(80)
        NativeStoryViewers(
            storyId = storyId,
            viewCount = maxOf(serverValue?.viewCount ?: 0, liveValue?.viewCount ?: 0, merged.size),
            viewers = merged,
        )
    }

    suspend fun loadMessagesForUser(userId: String, maxPerDirection: Int = 200): List<NativeChatMessage> {
        if (userId.isBlank()) return emptyList()
        val limit = maxPerDirection.coerceIn(1, 300)
        return coroutineScope {
            val sentRequest = async {
                parseJsonArray(request("GET", "/api/store/messages?field=senderId&eq=${encodeQuery(userId)}&limit=$limit"))
                    .mapNotNull { it.asObjectOrNull()?.let(NativeChatMessage::fromJson) }
            }
            val receivedRequest = async {
                parseJsonArray(request("GET", "/api/store/messages?field=receiverId&eq=${encodeQuery(userId)}&limit=$limit"))
                    .mapNotNull { it.asObjectOrNull()?.let(NativeChatMessage::fromJson) }
            }
            (sentRequest.await() + receivedRequest.await())
                .associateBy { it.id }
                .values
                .sortedByDescending { it.timestamp }
        }
    }

    suspend fun loadChatMessages(chatId: String, before: NativeChatMessage? = null): Pair<List<NativeChatMessage>, Boolean> {
        val livePage = withTimeoutOrNull(6_000L) {
            runCatching {
                var query = realtime.getReference("liveChatMessages/${realtimeSafeKey(chatId)}").orderByChild("timestamp")
                if (before != null) query = query.endAt(before.timestamp.toDouble(), realtimeSafeKey(before.id))
                val snapshot = query.limitToLast(NATIVE_CHAT_PAGE_SIZE + if (before == null) 1 else 2).get().await()
                val records = snapshot.children.mapNotNull { child ->
                    runCatching {
                        val raw = gson.toJsonTree(child.value).asJsonObject
                        if (!raw.has("id")) raw.addProperty("id", child.key)
                        NativeChatMessage.fromJson(raw)
                    }.getOrNull()
                }.filter { before == null || it.timestamp < before.timestamp || it.timestamp == before.timestamp && it.id < before.id }
                    .sortedWith(nativeChatOrder)
                records.takeLast(NATIVE_CHAT_PAGE_SIZE) to (records.size > NATIVE_CHAT_PAGE_SIZE)
            }.getOrNull()
        }
        if (livePage != null && livePage.first.isNotEmpty()) return livePage
        val suffix = if (before == null) "" else "&beforeTimestamp=${before.timestamp}&beforeId=${encodeQuery(before.id)}"
        val root = parseJsonObject(request("GET", "/api/chats/${encodePath(chatId)}/messages?limit=$NATIVE_CHAT_PAGE_SIZE$suffix"))
        val messages = (root.get("messages")?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray())
            .mapNotNull { it.asObjectOrNull()?.let(NativeChatMessage::fromJson) }
            .sortedWith(nativeChatOrder)
        return messages to root.boolean("hasMore")
    }

    suspend fun sendTextMessage(
        sender: NativeProfile,
        receiver: NativeProfile,
        text: String,
        replyTo: NativeChatMessage? = null,
    ): NativeChatMessage {
        val trimmed = text.trim().take(1000)
        require(trimmed.isNotBlank()) { "Message cannot be empty." }
        val chatId = listOf(sender.id, receiver.id).sorted().joinToString("_")
        val record = JsonObject().apply {
            addProperty("id", newNativeId("message"))
            addProperty("chatId", chatId)
            addProperty("senderId", sender.id)
            addProperty("receiverId", receiver.id)
            addProperty("senderName", sender.displayName)
            addProperty("senderPhoto", sender.primaryImage)
            addProperty("text", trimmed)
            addProperty("type", "text")
            addProperty("timestamp", System.currentTimeMillis())
            addProperty("read", false)
            if (replyTo != null) {
                add("replyTo", JsonObject().apply {
                    addProperty("id", replyTo.id)
                    addProperty("senderId", replyTo.senderId)
                    addProperty("senderName", replyTo.senderName)
                    addProperty("text", replyTo.displayText.take(180))
                    addProperty("type", replyTo.type)
                })
            }
        }
        return saveChatRecord(record)
    }

    suspend fun sendMediaMessage(
        sender: NativeProfile,
        receiver: NativeProfile,
        media: NativeUploadedMedia,
        caption: String = "",
        viewLimit: Int = 0,
    ): NativeChatMessage {
        val normalizedViewLimit = viewLimit.coerceIn(0, 2)
        val chatId = listOf(sender.id, receiver.id).sorted().joinToString("_")
        val record = JsonObject().apply {
            addProperty("id", newNativeId("message"))
            addProperty("chatId", chatId)
            addProperty("senderId", sender.id)
            addProperty("receiverId", receiver.id)
            addProperty("senderName", sender.displayName)
            addProperty("senderPhoto", sender.primaryImage)
            addProperty("text", caption.trim().take(1000))
            addProperty("type", media.messageType)
            addProperty("mediaUrl", media.url)
            addProperty("mediaPath", media.path)
            addProperty("mediaContentType", media.contentType)
            addProperty("mediaViewLimit", normalizedViewLimit)
            add("mediaViewCounts", JsonObject())
            addProperty("mediaExpired", false)
            addProperty("timestamp", System.currentTimeMillis())
            addProperty("read", false)
        }
        return saveChatRecord(record)
    }

    private suspend fun saveChatRecord(record: JsonObject): NativeChatMessage = withDailyUsage(NativeDailyFeature.Messages, record.string("id")) {
        val saved = try {
            withTimeout(20_000L) {
                parseJsonObject(request("POST", "/api/store/messages", JsonObject().apply { add("data", record) }))
            }
        } catch (error: Exception) {
            if (error is NativeDailyLimitException) throw error
            if (error is CancellationException && error !is kotlinx.coroutines.TimeoutCancellationException) throw error
            // Same ID in both paths prevents duplicate messages after a delayed server acknowledgement.
            val now = System.currentTimeMillis()
            val raw = gson.fromJson<Map<String, Any?>>(record, Map::class.java).toMutableMap().apply {
                put("from", record.string("senderId")); put("to", record.string("receiverId"))
                put("serverUpdatedAt", now); put("fallbackStore", "firebase-rtdb-live")
            }
            val signal = raw.toMutableMap().apply { put("liveSignalAt", now); put("liveSignalNonce", "${record.string("id")}_$now") }
            val id = record.string("id"); val chatId = record.string("chatId")
            val updates = mutableMapOf<String, Any?>("store/messages/$id" to raw, "liveChatMessages/$chatId/$id" to raw, "liveChatMessageSignals/$chatId/$id" to signal)
            listOf(record.string("senderId"), record.string("receiverId")).distinct().forEach { uid ->
                updates["liveUserMessages/$uid/$id"] = raw; updates["liveUserMessageSignals/$uid/$id"] = signal
            }
            withTimeout(10_000L) { realtime.reference.updateChildren(updates).await() }
            gson.toJsonTree(raw).asJsonObject
        }
        require(saved.string("id") == record.string("id") && saved.string("chatId") == record.string("chatId")) { "Message acknowledgement invalid." }
        NativeChatMessage.fromJson(saved)
    }

    suspend fun notifyChatMessage(message: NativeChatMessage) {
        withTimeout(15_000L) { request("POST", "/api/messages/notify", JsonObject().apply { add("message", gson.toJsonTree(message)) }) }
    }

    suspend fun clearConversation(self: NativeProfile, chat: NativeChatSummary): NativeChatMessage {
        val body = JsonObject().apply { addProperty("chatId", chat.chatId); addProperty("partnerUid", chat.otherUserId); addProperty("clearerName", self.displayName); addProperty("clearerPhoto", self.primaryImage) }
        val result = parseJsonObject(request("POST", "/api/chats/clear", body))
        return NativeChatMessage.fromJson(result.getAsJsonObject("marker") ?: error("Clear acknowledgement missing."))
    }

    suspend fun blockUser(self: NativeProfile, chat: NativeChatSummary): NativeBlock {
        val data = JsonObject().apply { addProperty("id", newNativeId("block")); addProperty("from", self.id); addProperty("to", chat.otherUserId); addProperty("toName", chat.otherName); addProperty("toPhoto", chat.otherPhoto); addProperty("timestamp", System.currentTimeMillis()) }
        val result = parseJsonObject(request("POST", "/api/store/blocks", JsonObject().apply { add("data", data) }))
        return NativeBlock(result.string("id"), chat.otherUserId, chat.otherName, chat.otherPhoto, data.long("timestamp"))
    }

    suspend fun reportUser(self: NativeProfile, chat: NativeChatSummary, reason: String, details: String, messages: List<NativeChatMessage>): String {
        val body = JsonObject().apply {
            addProperty("reporterId", self.id); addProperty("reportedId", chat.otherUserId); addProperty("reportReason", "$reason - $details")
            add("messages", gson.toJsonTree(messages.filter { it.timestamp > System.currentTimeMillis() - 43_200_000L }.takeLast(120)))
        }
        val verdict = parseJsonObject(request("POST", "/api/reports/analyze", body))
        val record = JsonObject().apply { addProperty("reporterId", self.id); addProperty("reportedId", chat.otherUserId); addProperty("reason", reason); addProperty("details", details); addProperty("timestamp", System.currentTimeMillis()); add("aiDecision", verdict) }
        request("POST", "/api/store/reports", JsonObject().apply { add("data", record) })
        return listOf(verdict.string("reason"), verdict.string("aiAnalysis")).filter { it.isNotBlank() }.joinToString("\n\n").ifBlank { "Rapor gönderildi." }
    }

    suspend fun persistTimedMediaState(message: NativeChatMessage): NativeChatMessage {
        val counts = JsonObject().apply {
            message.mediaViewCounts.forEach { (uid, count) -> addProperty(uid, count) }
        }
        val patch = JsonObject().apply {
            add("mediaViewCounts", counts)
            addProperty("mediaExpired", message.mediaExpired)
            addProperty("mediaExpiredAt", message.mediaExpiredAt)
            addProperty("mediaUrl", message.mediaUrl)
            addProperty("mediaPath", message.mediaPath)
            addProperty("serverUpdatedAt", message.serverUpdatedAt.takeIf { it > 0L } ?: System.currentTimeMillis())
        }
        return NativeChatMessage.fromJson(
            parseJsonObject(
                request(
                    "PUT",
                    "/api/store/messages/${encodePath(message.id)}",
                    JsonObject().apply { add("data", patch) },
                ),
            ),
        )
    }

    suspend fun markMessageRead(messageId: String, readAt: Long) {
        if (messageId.isBlank()) return
        request(
            "PUT",
            "/api/store/messages/${encodePath(messageId)}",
            JsonObject().apply {
                add("data", JsonObject().apply {
                    addProperty("read", true)
                    addProperty("readAt", readAt)
                    addProperty("serverUpdatedAt", readAt)
                })
            },
        )
    }

    suspend fun toggleHeart(message: NativeChatMessage, actorUid: String): NativeChatMessage {
        return toggleReaction(message, actorUid, "❤️")
    }

    suspend fun toggleReaction(message: NativeChatMessage, actorUid: String, emoji: String): NativeChatMessage {
        val patch = nativeReactionPatch(message.reactions, actorUid, emoji)
        return NativeChatMessage.fromJson(
            parseJsonObject(request("PUT", "/api/store/messages/${encodePath(message.id)}", JsonObject().apply { add("data", patch) })),
        )
    }

    suspend fun recallMessage(message: NativeChatMessage): NativeChatMessage = NativeChatMessage.fromJson(
        parseJsonObject(request("PUT", "/api/store/messages/${encodePath(message.id)}", JsonObject().apply {
            add("data", JsonObject().apply {
                addProperty("recalled", true)
                addProperty("text", "")
                addProperty("mediaUrl", "")
                addProperty("mediaPath", "")
                addProperty("updatedAt", System.currentTimeMillis())
                addProperty("serverUpdatedAt", System.currentTimeMillis())
            })
        })),
    )

    suspend fun editMessage(message: NativeChatMessage, text: String): NativeChatMessage {
        val value = text.trim().take(1_000)
        require(value.isNotBlank()) { "Message cannot be empty." }
        require(message.type == "text" && !message.recalled && !message.deleted) { "Message cannot be edited." }
        val now = System.currentTimeMillis()
        return NativeChatMessage.fromJson(
            parseJsonObject(request("PUT", "/api/store/messages/${encodePath(message.id)}", JsonObject().apply {
                add("data", JsonObject().apply {
                    addProperty("text", value)
                    addProperty("edited", true)
                    addProperty("updatedAt", now)
                    addProperty("serverUpdatedAt", now)
                })
            })),
        )
    }

    suspend fun deleteMessageForUser(message: NativeChatMessage, uid: String): NativeChatMessage {
        require(uid.isNotBlank()) { "User is required." }
        val now = System.currentTimeMillis()
        val deletedFor = (message.deletedFor + uid).distinct()
        return NativeChatMessage.fromJson(
            parseJsonObject(request("PUT", "/api/store/messages/${encodePath(message.id)}", JsonObject().apply {
                add("data", JsonObject().apply {
                    add("deletedFor", gson.toJsonTree(deletedFor))
                    addProperty("updatedAt", now)
                    addProperty("serverUpdatedAt", now)
                })
            })),
        )
    }

    suspend fun saveSwipe(viewer: NativeProfile, target: NativeProfile, status: String, note: String = "") {
        val id = "${viewer.id}_${target.id}"
        val action = when (status) {
            "liked", "like" -> "like"
            else -> "pass"
        }
        val data = JsonObject().apply {
            addProperty("id", id)
            addProperty("from", viewer.id)
            addProperty("to", target.id)
            addProperty("action", action)
            addProperty("status", if (action == "like") "liked" else "passed")
            if (action == "like" && viewer.isPremium && note.isNotBlank()) addProperty("note", note.trim().take(20))
            addProperty("timestamp", System.currentTimeMillis())
        }
        withDailyUsage(NativeDailyFeature.Discovery, id) {
            request("POST", "/api/store/swipes", JsonObject().apply { add("id", gson.toJsonTree(id)); add("data", data) })
        }
    }

    suspend fun saveProfile(profile: NativeProfile) {
        require(auth.currentUser?.uid == profile.id) { "Google session required." }
        val data = JsonObject().apply {
            addProperty("id", profile.id)
            addProperty("uid", profile.id)
            addProperty("displayName", profile.name)
            addProperty("name", profile.name)
            addProperty("username", profile.username)
            addProperty("usernameLower", profile.username.lowercase())
            addProperty("age", profile.age)
            addProperty("birthDate", profile.birthDate)
            addProperty("bio", profile.bio)
            addProperty("occupation", profile.occupation)
            addProperty("education", profile.education)
            addProperty("relationshipGoal", profile.relationshipGoal)
            addProperty("gender", profile.gender)
            addProperty("interestedIn", profile.interestedIn)
            addProperty("maxDistance", profile.maxDistance)
            addProperty("email", profile.email)
            addProperty("isPremium", profile.isPremium)
            addProperty("isAdmin", profile.isAdmin)
            addProperty("isDiscoveryHidden", profile.isDiscoveryHidden)
            addProperty("globalDiscoveryEnabled", profile.globalDiscoveryEnabled)
            addProperty("passportEnabled", profile.passportEnabled)
            addProperty("passportCountryCode", profile.passportCountryCode)
            addProperty("passportCountryName", profile.passportCountryName)
            addProperty("onboardingCompleted", profile.onboardingCompleted)
            addProperty("isFaceVerified", profile.isFaceVerified)
            addProperty("mainPhotoLocked", profile.mainPhotoLocked)
            addProperty("communityGuidelinesAccepted", profile.communityGuidelinesAccepted)
            addProperty("messagesRemainingToday", profile.messagesRemainingToday)
            addProperty("likesRemainingToday", profile.likesRemainingToday)
            addProperty("specialRemainingToday", profile.specialRemainingToday)
            addProperty("lastUsageResetDate", profile.lastUsageResetDate)
            if (profile.createdAt > 0L) addProperty("createdAt", profile.createdAt)
            addProperty("lastActive", profile.lastActive.takeIf { it > 0L } ?: System.currentTimeMillis())
            addProperty("updatedAt", profile.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis())
            addProperty("photoURL", profile.primaryImage)
            add("images", gson.toJsonTree(profile.images))
            add("photos", gson.toJsonTree(profile.images))
            add("interests", gson.toJsonTree(profile.interests))
            add("interestCategories", gson.toJsonTree(profile.interestCategories))
            add("chatProgress", gson.toJsonTree(profile.chatProgress))
            profile.location?.let { point ->
                addProperty("lat", point.lat); addProperty("lng", point.lng)
                add("location", JsonObject().apply {
                    addProperty("lat", point.lat)
                    addProperty("lng", point.lng)
                    point.accuracyMeters?.let { addProperty("accuracyMeters", it) }
                    if (point.measuredAt > 0L) addProperty("measuredAt", point.measuredAt)
                })
                addProperty("locationUpdatedAt", System.currentTimeMillis())
            }
        }
        firstReliableNativeLookup<Unit>(sources = listOf(
            {
                    request("POST", "/api/store/users", JsonObject().apply {
                        add("id", gson.toJsonTree(profile.id))
                        add("data", data)
                    })
                    Unit
            },
            { saveProfileToFirestore(profile) },
        )) ?: throw NativeApiException(503, "Profile data sources did not respond.")
        if (auth.currentUser?.uid != profile.id) throw CancellationException("Account changed during profile save.")
    }

    /** A small acknowledged canonical write, not a full-profile replay. */
    suspend fun saveDiscoveryPreferences(profile: NativeProfile) {
        require(auth.currentUser?.uid == profile.id) { "Google session required." }
        val data = JsonObject().apply {
            addProperty("interestedIn", profile.interestedIn)
            addProperty("maxDistance", profile.maxDistance.coerceIn(1, 100))
            addProperty("globalDiscoveryEnabled", profile.globalDiscoveryEnabled)
            addProperty("updatedAt", profile.updatedAt)
        }
        request("PUT", "/api/store/users/${encodePath(profile.id)}", JsonObject().apply { add("data", data) })
    }

    private suspend fun saveProfileToFirestore(profile: NativeProfile) {
        require(auth.currentUser?.uid == profile.id) { "Google session required." }
        val now = System.currentTimeMillis()
        val data = mutableMapOf<String, Any>(
            "id" to profile.id,
            "uid" to profile.id,
            "displayName" to profile.name,
            "name" to profile.name,
            "username" to profile.username,
            "usernameLower" to profile.username.lowercase(),
            "age" to profile.age,
            "birthDate" to profile.birthDate,
            "bio" to profile.bio,
            "occupation" to profile.occupation,
            "education" to profile.education,
            "relationshipGoal" to profile.relationshipGoal,
            "gender" to profile.gender,
            "interestedIn" to profile.interestedIn,
            "maxDistance" to profile.maxDistance,
            "email" to profile.email.trim().lowercase(),
            "isPremium" to profile.isPremium,
            "isAdmin" to profile.isAdmin,
            "isDiscoveryHidden" to profile.isDiscoveryHidden,
            "globalDiscoveryEnabled" to profile.globalDiscoveryEnabled,
            "passportEnabled" to profile.passportEnabled,
            "passportCountryCode" to profile.passportCountryCode,
            "passportCountryName" to profile.passportCountryName,
            "onboardingCompleted" to profile.onboardingCompleted,
            "isFaceVerified" to profile.isFaceVerified,
            "mainPhotoLocked" to profile.mainPhotoLocked,
            "communityGuidelinesAccepted" to profile.communityGuidelinesAccepted,
            "messagesRemainingToday" to profile.messagesRemainingToday,
            "likesRemainingToday" to profile.likesRemainingToday,
            "specialRemainingToday" to profile.specialRemainingToday,
            "lastUsageResetDate" to profile.lastUsageResetDate,
            "lastActive" to (profile.lastActive.takeIf { it > 0L } ?: now),
            "updatedAt" to (profile.updatedAt.takeIf { it > 0L } ?: now),
            "photoURL" to profile.primaryImage,
            "images" to profile.images,
            "photos" to profile.images,
            "interests" to profile.interests,
            "interestCategories" to profile.interestCategories,
            "chatProgress" to profile.chatProgress,
        )
        if (profile.createdAt > 0L) data["createdAt"] = profile.createdAt
        profile.location?.let { point ->
            data["lat"] = point.lat; data["lng"] = point.lng
            data["location"] = buildMap<String, Any> {
                put("lat", point.lat); put("lng", point.lng); put("updatedAt", now)
                point.accuracyMeters?.let { put("accuracyMeters", it) }
                if (point.measuredAt > 0L) put("measuredAt", point.measuredAt)
            }
            data["locationUpdatedAt"] = now
        }
        firestore.collection("users")
            .document(profile.id)
            .set(data, SetOptions.merge())
            .await()
    }

    suspend fun updateForegroundGps(uid: String, point: NativeLocation) {
        require(nativeValidGps(point)) { "Invalid GPS." }
        require(auth.currentUser?.uid == uid) { "Google session required." }
        val body = JsonObject().apply {
            addProperty("lat", point.lat); addProperty("lng", point.lng)
            point.accuracyMeters?.let { addProperty("accuracyMeters", it) }
            addProperty("measuredAt", point.measuredAt.takeIf { it > 0L } ?: System.currentTimeMillis())
        }
        val result = parseJsonObject(request("POST", "/api/location/foreground", body, base = geoApiBase))
        if (result.has("accepted") && !result.boolean("accepted")) throw NativeApiException(409, "Obsolete GPS reading.")
    }

    suspend fun updateLikesRemaining(uid: String, remaining: Int) {
        if (uid.isBlank()) return
        request("PUT", "/api/store/users/${encodePath(uid)}", JsonObject().apply {
            add("data", JsonObject().apply {
                addProperty("likesRemainingToday", remaining.coerceAtLeast(0))
            })
        })
    }

    suspend fun updateMessagesRemaining(uid: String, remaining: Int) {
        if (uid.isBlank()) return
        request("PUT", "/api/store/users/${encodePath(uid)}", JsonObject().apply {
            add("data", JsonObject().apply {
                addProperty("messagesRemainingToday", remaining.coerceAtLeast(0))
            })
        })
    }

    suspend fun updateChatProgress(uid: String, progress: Map<String, Int>) {
        if (uid.isBlank()) return
        val bounded = progress.entries
            .filter { it.key.isNotBlank() }
            .associate { it.key to it.value.coerceIn(0, 30) }
        val server = runCatching {
            request("PUT", "/api/store/users/${encodePath(uid)}", JsonObject().apply {
                add("data", JsonObject().apply { add("chatProgress", gson.toJsonTree(bounded)) })
            })
        }
        val firebase = runCatching {
            firestore.collection("users").document(uid)
                .set(mapOf("chatProgress" to bounded), SetOptions.merge()).await()
        }
        if (server.isFailure && firebase.isFailure) {
            throw server.exceptionOrNull() ?: firebase.exceptionOrNull() ?: NativeApiException(503, "Chat progress could not update.")
        }
    }

    suspend fun updateDailyLimits(uid: String, date: String, likes: Int, messages: Int, special: Int) {
        if (uid.isBlank() || date.isBlank()) return
        request("PUT", "/api/store/users/${encodePath(uid)}", JsonObject().apply {
            add("data", JsonObject().apply {
                addProperty("lastUsageResetDate", date)
                addProperty("likesRemainingToday", likes.coerceAtLeast(0))
                addProperty("messagesRemainingToday", messages.coerceAtLeast(0))
                addProperty("specialRemainingToday", special.coerceAtLeast(0))
            })
        })
    }

    suspend fun updateSpecialLimit(uid: String, remaining: Int) {
        require(uid.isNotBlank())
        val updatedAt = System.currentTimeMillis()
        val server = runCatching {
            request("PUT", "/api/store/users/${encodePath(uid)}", JsonObject().apply {
                add("data", JsonObject().apply {
                    addProperty("specialRemainingToday", remaining.coerceAtLeast(0))
                    addProperty("updatedAt", updatedAt)
                })
            })
        }
        if (server.isFailure) withTimeout(10_000L) {
            firestore.collection("users").document(uid).set(
                mapOf("specialRemainingToday" to remaining.coerceAtLeast(0), "updatedAt" to updatedAt), SetOptions.merge()
            ).await()
        }
    }

    suspend fun savePremiumPurchase(uid: String, purchase: tiome.denismedia.com.NativePremiumPurchase) {
        require(purchase.purchased) { "Premium purchase is not complete." }
        val data = JsonObject().apply {
            addProperty("isPremium", true)
            addProperty("premiumProvider", "google_play")
            addProperty("premiumProductId", purchase.productId)
            addProperty("premiumBasePlanId", purchase.basePlanId)
            addProperty("googlePlayPurchaseToken", purchase.token)
            addProperty("googlePlayOrderId", purchase.orderId)
            addProperty("googlePlayPackageName", "tiome.denismedia.com")
            addProperty("googlePlayPurchaseState", "PURCHASED")
            addProperty("googlePlayAcknowledged", true)
            addProperty("premiumUpdatedAt", System.currentTimeMillis())
        }
        request("PUT", "/api/store/users/${encodePath(uid)}", JsonObject().apply { add("data", data) })
    }

    @Volatile private var quickVideoSearch = "" to emptySet<String>()
    override fun beginQuickVideoSearch(excludedUserIds: Set<String>) {
        quickVideoSearch = java.util.UUID.randomUUID().toString() to excludedUserIds.toSet()
    }

    override suspend fun joinQuickVideo(profile: NativeProfile, heartbeat: Boolean): NativeQuickVideoAssignment? {
        val location = profile.location ?: throw NativeApiException(400, "Hızlı görüntülü eşleşme için geçerli canlı konum gerekli.")
        val search = quickVideoSearch.takeIf { it.first.isNotBlank() }
            ?: (java.util.UUID.randomUUID().toString() to emptySet<String>()).also { quickVideoSearch = it }
        val searchId = search.first
        // The matcher reads the authenticated server record, never a client-
        // supplied substitute. A first join first commits foreground GPS;
        // unchanged coordinates are acknowledged without rewriting the user.
        if (!heartbeat) updateForegroundGps(profile.id, location)
        val body = JsonObject().apply {
            addProperty("uid", profile.id)
            addProperty("searchId", searchId)
            add("sessionExcludedUserIds", com.google.gson.JsonArray().apply { search.second.forEach { add(it) } })
        }
        val endpoint = if (heartbeat) "/api/quick-video/heartbeat" else "/api/quick-video/join"
        val root = parseJsonObject(request("POST", endpoint, body, base = geoApiBase))
        if (root.boolean("stopped")) throw NativeApiException(409, "Görüntülü eşleşme başlatılamadı.")
        val assignment = root.get("assignment")?.takeUnless { it.isJsonNull }?.asObjectOrNull() ?: return null
        return NativeQuickVideoAssignment.fromJson(assignment)
    }

    override suspend fun leaveQuickVideo(sessionId: String) {
        val search = quickVideoSearch
        val searchId = search.first
        request("POST", "/api/quick-video/leave", JsonObject().apply {
            addProperty("sessionId", sessionId); addProperty("searchId", searchId)
        }, base = geoApiBase)
        if (quickVideoSearch === search) quickVideoSearch = "" to emptySet()
    }

    override suspend fun likeQuickVideo(sessionId: String): NativeQuickVideoAssignment {
        val root = parseJsonObject(
            request("POST", "/api/quick-video/like", JsonObject().apply { addProperty("sessionId", sessionId) }),
        )
        val assignment = root.get("assignment")?.asObjectOrNull()
            ?: throw NativeApiException(404, "Görüntülü eşleşme beğenisi kaydedilemedi.")
        return NativeQuickVideoAssignment.fromJson(assignment)
    }

    override fun observeQuickVideo(uid: String, onAssignment: (NativeQuickVideoAssignment?) -> Unit, onError: (String) -> Unit): () -> Unit {
        val ref = realtime.getReference("quickVideoMatch/assignments/$uid")
        val clockRef = realtime.getReference(".info/serverTimeOffset")
        var closed = false
        val clockListener = object : com.google.firebase.database.ValueEventListener {
            override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                if (!closed) quickVideoServerOffset = (snapshot.value as? Number)?.toLong() ?: 0L
            }
            override fun onCancelled(error: com.google.firebase.database.DatabaseError) = Unit
        }
        clockRef.addValueEventListener(clockListener)
        val listener = object : com.google.firebase.database.ValueEventListener {
            override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                if (closed) return
                val value = snapshot.value
                val assignment = if (value == null) null else runCatching {
                    NativeQuickVideoAssignment.fromJson(gson.toJsonTree(value).asJsonObject)
                }.getOrNull()?.takeIf { it.sessionId.isNotBlank() }
                onAssignment(assignment)
            }
            override fun onCancelled(error: com.google.firebase.database.DatabaseError) { if (!closed) onError(error.message) }
        }
        ref.addValueEventListener(listener)
        return { closed = true; ref.removeEventListener(listener); clockRef.removeEventListener(clockListener) }
    }

    override fun serverNow(): Long = System.currentTimeMillis() + quickVideoServerOffset

    suspend fun saveStory(story: NativeStory) {
        val data = JsonObject().apply {
            addProperty("id", story.id)
            addProperty("userId", story.userId)
            addProperty("userName", story.userName)
            addProperty("userPhoto", story.userPhoto)
            addProperty("mediaUrl", story.mediaUrl)
            addProperty("mediaPath", story.mediaPath)
            addProperty("mediaContentType", story.mediaContentType)
            addProperty("type", story.type)
            addProperty("text", story.text)
            addProperty("createdAt", story.createdAt)
            addProperty("expiresAt", story.expiresAt)
        }
        request("POST", "/api/store/stories", JsonObject().apply { add("id", gson.toJsonTree(story.id)); add("data", data) })
    }

    /** The existing store route verifies ownership before deleting either story copy. */
    suspend fun deleteStory(story: NativeStory) {
        require(story.id.isNotBlank() && auth.currentUser?.uid == story.userId)
        request("DELETE", "/api/store/stories/${encodePath(story.id)}")
        val now = System.currentTimeMillis()
        // The old store delete does not publish this signal; other viewers use it to discard a stale card.
        runCatching {
            realtime.reference.child("liveStorySignals").child(realtimeSafeKey(story.id)).setValue(mapOf(
                "id" to story.id, "storyId" to story.id, "userId" to story.userId,
                "deleted" to true, "deletedAt" to now, "serverUpdatedAt" to now,
                "liveSignalAt" to now,
            )).await()
        }
    }

    suspend fun reportStory(self: NativeProfile, story: NativeStory, reason: String, details: String): String {
        require(self.id == auth.currentUser?.uid && story.userId != self.id && story.id.isNotBlank())
        require(reason.isNotBlank() && details.isNotBlank())
        val context = JsonObject().apply {
            addProperty("id", story.id); addProperty("type", story.type)
            addProperty("text", story.text); addProperty("createdAt", story.createdAt)
            addProperty("mediaContentType", story.mediaContentType); addProperty("hasMedia", story.mediaUrl.isNotBlank())
        }
        val analysis = JsonObject().apply {
            addProperty("reportContext", "story"); addProperty("reporterId", self.id)
            addProperty("reportedId", story.userId); addProperty("reportReason", "$reason - $details")
            add("storyContext", context)
            add("messages", JsonArray().apply { add(JsonObject().apply {
                addProperty("id", "story:${story.id}"); addProperty("senderId", story.userId)
                addProperty("type", story.type); addProperty("text", story.text)
                addProperty("timestamp", story.createdAt)
            }) })
        }
        // A temporarily unavailable classifier must not lose the user's report.
        val verdict = runCatching { parseJsonObject(request("POST", "/api/reports/analyze", analysis)) }.getOrNull()
        val record = JsonObject().apply {
            addProperty("reportContext", "story"); addProperty("reporterId", self.id)
            addProperty("reportedId", story.userId); addProperty("storyId", story.id)
            addProperty("storyType", story.type); addProperty("reason", reason)
            addProperty("details", details); addProperty("timestamp", System.currentTimeMillis())
            if (verdict != null) add("aiDecision", verdict)
        }
        request("POST", "/api/store/reports", JsonObject().apply { add("data", record) })
        return verdict?.string("aiAnalysis")?.takeIf(String::isNotBlank) ?: "Şikayet kaydedildi."
    }

    private fun encodePath(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.toString()).replace("+", "%20")
    private fun encodeQuery(value: String): String = encodePath(value)
    private fun realtimeSafeKey(value: String): String = value.map { character ->
        if (character == '.' || character == '#' || character == '$' || character == '[' || character == ']' || character == '/') '_' else character
    }.joinToString("")

    companion object {
        const val API_BASE = tiome.denismedia.com.BuildConfig.TIOME_API_URL
        const val GEO_API_BASE = tiome.denismedia.com.BuildConfig.TIOME_GEO_API_URL
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val EMPTY_JSON_BODY = "{}".toRequestBody(JSON_MEDIA_TYPE)

        private fun genderMatches(preference: String, gender: String): Boolean {
            val wanted = normalizeGender(preference)
            val candidate = normalizeGender(gender)
            return wanted.isBlank() || wanted == "Her İkisi" || (candidate.isNotBlank() && wanted == candidate)
        }

        private fun normalizeGender(value: String): String {
            val normalized = value.trim().lowercase(java.util.Locale.forLanguageTag("tr-TR"))
            return when (normalized) {
                "" -> ""
                "her ikisi", "both", "everyone", "all" -> "Her İkisi"
                "kadın", "kadin", "woman", "women", "female" -> "Kadın"
                "erkek", "man", "men", "male" -> "Erkek"
                else -> value.trim()
            }
        }

        private fun calculateDistanceKm(first: NativeLocation?, second: NativeLocation?): Double? {
            if (first == null || second == null) return null
            val latitudeDistance = Math.toRadians(second.lat - first.lat)
            val longitudeDistance = Math.toRadians(second.lng - first.lng)
            val a = sin(latitudeDistance / 2).pow(2) + cos(Math.toRadians(first.lat)) * cos(Math.toRadians(second.lat)) * sin(longitudeDistance / 2).pow(2)
            return 6371.0 * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        }
    }
}

internal fun nextDiscoveryCursor(records: List<NativeProfile>, currentCursor: Long): Long = records
    .asSequence()
    .map { it.updatedAt }
    .filter { it > 0L }
    .minOrNull()
    ?: currentCursor

internal fun isDiscoveryPageEndReached(
    recordCount: Int,
    requestedSize: Int,
    currentCursor: Long,
    nextCursor: Long,
): Boolean = recordCount <= 0 ||
    recordCount < requestedSize ||
    nextCursor <= 0L ||
    (currentCursor > 0L && nextCursor >= currentCursor)
