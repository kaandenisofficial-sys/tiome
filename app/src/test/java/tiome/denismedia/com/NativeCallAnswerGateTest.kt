package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test

class NativeCallAnswerGateTest {
    @Test fun validUserActionCanOnlyAnswerOnce() {
        val nonce = NativeCallAnswerGate.issue("call-a", 100L)
        assertTrue(NativeCallAnswerGate.consume("call-a", nonce, 101L))
        assertFalse(NativeCallAnswerGate.consume("call-a", nonce, 102L))
    }
    @Test fun externalOrDifferentCallIntentCannotAutoAnswer() {
        val nonce = NativeCallAnswerGate.issue("call-b", 100L)
        assertFalse(NativeCallAnswerGate.consume("call-b", "forged", 101L))
        assertFalse(NativeCallAnswerGate.consume("other", nonce, 101L))
        assertTrue(NativeCallAnswerGate.consume("call-b", nonce, 102L))
    }
    @Test fun staleAnswerGrantIsRejected() {
        val nonce = NativeCallAnswerGate.issue("call-c", 100L)
        assertFalse(NativeCallAnswerGate.consume("call-c", nonce, 15_100L))
    }
}
