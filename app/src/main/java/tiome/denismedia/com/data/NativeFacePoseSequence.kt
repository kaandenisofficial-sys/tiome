package tiome.denismedia.com.data

import kotlin.math.abs

/** A capture timing gate, not an anti-spoofing certificate. Server also checks the images. */
internal class NativeFacePoseSequence {
    var phase: Int = 0
        private set
    private var stableSince: Long? = null
    private var frontYaw = 0f
    private var firstDirection = 0
    private var candidateYaw = 0f

    fun observe(yaw: Float?, elapsedMs: Long): Int? {
        if (phase > 2 || yaw == null || !yaw.isFinite()) { stableSince = null; return null }
        val delta = yaw - frontYaw
        val valid = when (phase) {
            0 -> abs(yaw) <= 8f
            1 -> abs(delta) >= 14f
            else -> abs(delta) >= 14f && firstDirection != 0 && (if (delta > 0) 1 else -1) != firstDirection
        }
        if (!valid) { stableSince = null; return null }
        if (stableSince == null) stableSince = elapsedMs
        candidateYaw = yaw
        return phase.takeIf { elapsedMs - (stableSince ?: elapsedMs) >= 850L }
    }

    fun captured(index: Int): Boolean {
        if (index != phase || phase > 2 || stableSince == null) return false
        if (phase == 0) frontYaw = candidateYaw
        if (phase == 1) firstDirection = if (candidateYaw - frontYaw > 0) 1 else -1
        phase += 1; stableSince = null
        return phase == 3
    }
}
