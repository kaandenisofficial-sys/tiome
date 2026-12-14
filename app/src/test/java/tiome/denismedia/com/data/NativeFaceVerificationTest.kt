package tiome.denismedia.com.data

import org.junit.Assert.*
import org.junit.Test

class NativeFaceVerificationTest {
    @Test fun serverReceiptRequiresCorrectOwnerHashAndUnexpiredTime() {
        val receipt = NativeFaceReceipt("a".repeat(48), "owner", "b".repeat(64), 1000)
        assertTrue(receipt.isCurrent("owner", 999))
        assertFalse(receipt.isCurrent("other", 999))
        assertFalse(receipt.isCurrent("owner", 1000))
        assertFalse(receipt.copy(id = "true").isCurrent("owner", 500))
        assertFalse(receipt.copy(photoSha256 = "").isCurrent("owner", 500))
    }
    @Test fun photoHashIsContentBound() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", nativeFaceHash("abc".toByteArray()))
        assertNotEquals(nativeFaceHash("abc".toByteArray()), nativeFaceHash("abd".toByteArray()))
    }
    @Test fun straightAndTwoOppositeStablePosesAreRequired() {
        val gate = NativeFacePoseSequence()
        assertNull(gate.observe(0f, 0))
        assertEquals(0, gate.observe(0f, 850))
        assertFalse(gate.captured(0))
        assertNull(gate.observe(15f, 1000))
        assertEquals(1, gate.observe(15f, 1850))
        assertFalse(gate.captured(1))
        assertNull(gate.observe(18f, 2000))
        assertNull(gate.observe(-15f, 2100))
        assertEquals(2, gate.observe(-15f, 2950))
        assertTrue(gate.captured(2))
        assertNull(gate.observe(-15f, 4000))
    }
    @Test fun lostFaceOrNonFiniteYawResetsTheHold() {
        val gate = NativeFacePoseSequence()
        gate.observe(0f, 0)
        assertNull(gate.observe(null, 700))
        assertNull(gate.observe(0f, 900))
        assertNull(gate.observe(0f, 1700))
        assertEquals(0, gate.observe(0f, 1750))
        assertNull(gate.observe(Float.NaN, 1800))
        assertNull(gate.observe(0f, 1810))
        assertFalse(gate.captured(2))
    }
    @Test fun errorsNeverBecomeSilentSuccess() {
        assertTrue(tiome.denismedia.com.ui.nativeFaceErrorLabel("face_mismatch").contains("eşleşmedi"))
        assertTrue(tiome.denismedia.com.ui.nativeFaceErrorLabel("unknown_server_failure").contains("ulaşılamadı"))
    }
}
