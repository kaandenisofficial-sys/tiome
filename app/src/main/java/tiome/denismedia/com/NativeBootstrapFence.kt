package tiome.denismedia.com

/** Prevent late profile responses from an old login/retry from changing the current account. */
internal class NativeBootstrapFence {
    private var revision = 0L
    private var owner = ""
    fun begin(uid: String): Long { owner = uid; return ++revision }
    fun clear() { owner = ""; revision++ }
    fun current(ticket: Long, uid: String, authenticatedUid: String?): Boolean =
        ticket == revision && owner == uid && authenticatedUid == uid
}
