package tiome.denismedia.com.data

import android.content.Context
import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class NativeFaceChallenge(val id: String, val order: List<String>, val expiresAt: Long)
data class NativeFaceReceipt(val id: String, val uid: String, val photoSha256: String, val expiresAt: Long) {
    fun isCurrent(owner: String, now: Long = System.currentTimeMillis()): Boolean =
        uid == owner && id.matches(Regex("[a-f0-9]{48}")) && photoSha256.matches(Regex("[a-f0-9]{64}")) && expiresAt > now
}

internal fun nativeFaceHash(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
    .digest(bytes).joinToString("") { "%02x".format(it) }

/** Only server-issued, UID/photo-bound receipts can finish NEW onboarding. */
class NativeFaceVerification(private val auth: FirebaseAuth = FirebaseAuth.getInstance(), private val base: String = BASE) {
    private val client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS).writeTimeout(25, TimeUnit.SECONDS).callTimeout(45, TimeUnit.SECONDS).build()

    private suspend fun send(path: String, body: RequestBody): JsonObject = withTimeout(45_000L) {
        val user = auth.currentUser ?: throw NativeApiException(401, "sign_in")
        val uid = user.uid
        val token = withTimeout(8_000L) { user.getIdToken(false).await().token }.orEmpty()
        if (token.isBlank() || auth.currentUser?.uid != uid) throw NativeApiException(401, "sign_in")
        val request = Request.Builder().url("$base$path").header("Accept", "application/json")
            .header("Authorization", "Bearer $token").post(body).build()
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }
                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use {
                            val raw = it.body?.string().orEmpty()
                            val parsed = runCatching { parseJsonObject(raw) }.getOrNull()
                                ?: throw NativeApiException(503, "verification_unavailable")
                            if (!it.isSuccessful) throw NativeApiException(it.code, parsed.string("error").ifBlank { "verification_unavailable" })
                            if (auth.currentUser?.uid != uid) throw NativeApiException(401, "sign_in")
                            parsed
                        }
                    }
                    if (continuation.isActive) result.fold(continuation::resume, continuation::resumeWithException)
                }
            })
        }
    }

    suspend fun challenge(context: Context, photo: Uri): NativeFaceChallenge = withContext(Dispatchers.IO) {
        val bytes = photoBytes(context, photo)
        val hash = nativeFaceHash(bytes)
        bytes.fill(0)
        val result = send("/api/face/challenge", JsonObject().apply {
            addProperty("photoSha256", hash); addProperty("consent", true)
        }.toString().toRequestBody(JSON))
        val order = result.getAsJsonArray("order")?.map { it.asString }.orEmpty()
        require(order.size == 3 && order.first() == "front" && order.toSet() == setOf("front", "left", "right")) { "verification_unavailable" }
        require(result.string("challengeId").matches(Regex("[a-f0-9]{48}"))) { "verification_unavailable" }
        NativeFaceChallenge(result.string("challengeId"), order, result.long("expiresAt"))
    }

    suspend fun verify(context: Context, photo: Uri, challenge: NativeFaceChallenge, samples: Map<String, ByteArray>): NativeFaceReceipt = withContext(Dispatchers.IO) {
        require(challenge.order.all { samples[it]?.isNotEmpty() == true }) { "three_camera_samples_required" }
        val uid = auth.currentUser?.uid ?: throw NativeApiException(401, "sign_in")
        val bytes = photoBytes(context, photo)
        try {
            val hash = nativeFaceHash(bytes)
            val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("challengeId", challenge.id)
                .addFormDataPart("profile", "profile.jpg", bytes.toRequestBody(JPEG))
            challenge.order.forEach { name ->
                val sample = samples.getValue(name)
                require(sample.size in 1..MAX_BYTES) { "photo_too_large" }
                multipart.addFormDataPart(name, "$name.jpg", sample.toRequestBody(JPEG))
            }
            val result = send("/api/face/verify", multipart.build())
            require(result.boolean("samePerson") && result.string("photoSha256") == hash) { "face_mismatch" }
            NativeFaceReceipt(result.string("receiptId"), uid, hash, result.long("expiresAt")).also {
                require(it.isCurrent(uid)) { "verification_expired" }
            }
        } finally { bytes.fill(0) }
    }

    suspend fun complete(context: Context, profile: NativeProfile, photo: Uri, receipt: NativeFaceReceipt, storagePath: String): NativeProfile = withContext(Dispatchers.IO) {
        require(receipt.isCurrent(auth.currentUser?.uid.orEmpty()) && receipt.uid == profile.id) { "verification_expired" }
        val bytes = photoBytes(context, photo)
        try { require(nativeFaceHash(bytes) == receipt.photoSha256) { "photo_changed" } } finally { bytes.fill(0) }
        val result = send("/api/face/complete", JsonObject().apply {
            addProperty("receiptId", receipt.id); addProperty("storagePath", storagePath)
            add("profile", Gson().toJsonTree(profile))
        }.toString().toRequestBody(JSON))
        val saved = NativeProfile.fromJson(result.getAsJsonObject("profile") ?: error("verification_unavailable"))
        require(saved.id == receipt.uid && saved.isFaceVerified && saved.onboardingCompleted) { "verification_unavailable" }
        saved
    }

    private fun photoBytes(context: Context, uri: Uri): ByteArray = context.contentResolver.openInputStream(uri)?.use {
        val buffer = ByteArray(MAX_BYTES + 1)
        var count = 0
        while (count < buffer.size) {
            val read = it.read(buffer, count, buffer.size - count)
            if (read < 0) break
            count += read
        }
        require(count in 1..MAX_BYTES) { "photo_too_large" }
        buffer.copyOf(count).also { buffer.fill(0) }
    } ?: error("invalid_photo")

    companion object {
        private const val MAX_BYTES = 1024 * 1024
        const val BASE = tiome.denismedia.com.BuildConfig.TIOME_FACE_API_URL
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private val JPEG = "image/jpeg".toMediaType()
    }
}
