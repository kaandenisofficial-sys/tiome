package tiome.denismedia.com

/** Only the private, user-operated incoming screen may auto-answer in the exported launcher. */
internal object NativeCallAnswerGate {
    private data class Grant(val id: String, val nonce: String, val expires: Long)
    private var grant: Grant? = null
    @Synchronized fun issue(id: String, now: Long = System.currentTimeMillis()): String = java.util.UUID.randomUUID().toString().also {
        grant = Grant(id, it, now + 15_000L)
    }
    @Synchronized fun consume(id: String, nonce: String, now: Long = System.currentTimeMillis()): Boolean {
        val current = grant ?: return false
        if (current.expires <= now) { grant = null; return false }
        if (current.id != id || current.nonce != nonce) return false
        grant = null
        return true
    }
}
