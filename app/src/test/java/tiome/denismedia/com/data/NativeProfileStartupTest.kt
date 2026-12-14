package tiome.denismedia.com.data

import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import tiome.denismedia.com.NativeBootstrapFence
import java.util.concurrent.atomic.AtomicBoolean

class NativeProfileStartupTest {
    private fun raw(body: String) = JsonParser.parseString(body).asJsonObject
    private val legacy = raw("""{"id":"me","name":"Member","username":"member","age":25,"images":["photo"]}""")

    @Test fun `push-only record is not a Tiome account`() {
        val stub = raw("""{"id":"me","pushTokens":["token"],"lastActive":100}""")
        assertEquals("Tiome", NativeProfile.fromJson(stub).displayName) // Reproduces the previous display.
        assertNull(nativeStartupProfile(stub))
        assertFalse(NativeProfile.fromJson(stub).isUsableAccount())
    }
    @Test fun `real legacy account survives missing completion flag`() {
        assertEquals("Member", nativeStartupProfile(legacy)?.displayName)
    }
    @Test fun `old photo URL-only account remains usable`() {
        val photoOnly = legacy.deepCopy().apply { remove("images"); addProperty("photoURL", "photo") }
        assertEquals("photo", nativeStartupProfile(photoOnly)?.primaryImage)
    }
    @Test fun `unfinished registration remains onboarding`() {
        assertNull(nativeStartupProfile(legacy.deepCopy().apply { addProperty("onboardingCompleted", false) }))
    }
    @Test(expected = NativeIncompleteProfileException::class)
    fun `partial established identity recovers instead of becoming a new account`() {
        nativeStartupProfile(raw("""{"id":"me","username":"member","onboardingCompleted":true}"""))
    }
    @Test fun `a partial live record cannot erase cached identity`() {
        val profile = nativeStartupProfile(legacy)!!
        assertEquals(profile, mergeNativeAccountProfile(profile, profile.copy(username = "", updatedAt = 100)))
    }
    @Test fun `fast valid source cancels stalled sibling`() = runBlocking {
        val cancelled = AtomicBoolean()
        val value = firstReliableNativeLookup(sources = listOf(
            { try { awaitCancellation() } finally { cancelled.set(true) } },
            { delay(20); "profile" },
        ))
        assertEquals("profile", value)
        assertTrue(cancelled.get())
    }
    @Test fun `early absence cannot hide a later existing profile`() = runBlocking {
        assertEquals("profile", firstReliableNativeLookup(sources = listOf({ null }, { delay(20); "profile" })))
    }
    @Test fun `both absent sources mean new account`() = runBlocking {
        assertNull(firstReliableNativeLookup<String>(sources = listOf({ null }, { null })))
    }
    @Test fun `one confirmed absence survives a network failure`() = runBlocking {
        assertNull(firstReliableNativeLookup<String>(sources = listOf({ null }, { throw NativeApiException(503, "offline") })))
    }
    @Test fun `failed reads never imply new account`() = runBlocking {
        try {
            firstReliableNativeLookup<String>(sources = listOf({ throw NativeApiException(503, "offline") }, { throw NativeApiException(503, "offline") }))
            fail("A failed lookup was reported as absence")
        } catch (expected: NativeApiException) { assertEquals(503, expected.statusCode) }
    }
    @Test fun `partial identity plus absent replica remains recovery`() = runBlocking {
        try {
            firstReliableNativeLookup<String>(sources = listOf({ null }, { throw NativeIncompleteProfileException() }))
            fail("Existing partial identity was lost")
        } catch (_: NativeIncompleteProfileException) { }
    }
    @Test fun `stalled sources have a bounded timeout`() = runBlocking {
        try {
            firstReliableNativeLookup<String>(timeoutMs = 30, sources = listOf({ awaitCancellation() }))
            fail("Stalled source succeeded")
        } catch (expected: NativeApiException) { assertEquals(503, expected.statusCode) }
    }
    @Test fun `a nested token timeout does not strand the result channel`() = runBlocking {
        assertNull(firstReliableNativeLookup<String>(sources = listOf({ throw CancellationException("token timeout") }, { null })))
    }
    @Test fun `parent cancellation closes sibling work`() = runBlocking {
        val cancelled = AtomicBoolean()
        val job = launch {
            firstReliableNativeLookup<String>(sources = listOf({ try { awaitCancellation() } finally { cancelled.set(true) } }))
        }
        delay(20); job.cancel(); job.join()
        assertTrue(cancelled.get()); assertTrue(job.isCancelled)
    }
    @Test fun `first acknowledged write need not wait for a slow duplicate`() = runBlocking {
        assertEquals(Unit, firstReliableNativeLookup<Unit>(sources = listOf({ awaitCancellation() }, { delay(10); Unit })))
    }
    @Test fun `old login response cannot replace the active account`() {
        val fence = NativeBootstrapFence()
        val old = fence.begin("old")
        val current = fence.begin("current")
        assertFalse(fence.current(old, "old", "current"))
        assertTrue(fence.current(current, "current", "current"))
        fence.clear(); assertFalse(fence.current(current, "current", "current"))
    }
    @Test fun `same account retry invalidates an old attempt`() {
        val fence = NativeBootstrapFence()
        val old = fence.begin("me"); val current = fence.begin("me")
        assertFalse(fence.current(old, "me", "me")); assertTrue(fence.current(current, "me", "me"))
        assertFalse(fence.current(current, "me", "another"))
    }
    @Test fun `Firestore uses the configured database ID`() {
        assertEquals(tiome.denismedia.com.BuildConfig.FIRESTORE_DATABASE_ID, NativeFirestore.DATABASE_ID)
    }
}
