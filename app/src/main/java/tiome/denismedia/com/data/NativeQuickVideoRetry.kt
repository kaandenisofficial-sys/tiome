package tiome.denismedia.com.data

import java.io.IOException

internal fun nativeQuickVideoRetryable(error: Throwable): Boolean =
    error is IOException || error is kotlinx.coroutines.TimeoutCancellationException ||
        (error is NativeApiException && (error.statusCode == 408 || error.statusCode in 500..599))

/** Cached RTDB assignments can be replayed before the server removes an expired session. */
internal fun nativeQuickVideoAssignmentUsable(assignment: NativeQuickVideoAssignment, now: Long): Boolean =
    assignment.sessionId.isNotBlank() && assignment.peerUid.isNotBlank() &&
        assignment.role in setOf("caller", "callee") && assignment.status !in setOf("ended", "rejected", "no_answer") &&
        (assignment.expiresAt <= 0L || assignment.expiresAt > now)
