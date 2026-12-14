package tiome.denismedia.com

/** Unanswered incoming calls stay visible; minimization never changes signaling. */
fun nativeCallCanMinimize(call: NativeCallUiState?): Boolean = call != null &&
    call.quickMatchSessionId.isBlank() &&
    call.status in setOf("preparing", "connecting", "ringing", "accepted", "connected") &&
    !(call.incoming && call.status == "ringing")

fun nativeCallCoversPage(state: NativeAppState): Boolean = state.callInPictureInPicture ||
    (state.activeCall?.quickMatchSessionId?.isBlank() == true && !state.callMinimized)

fun nativeCallElapsedSeconds(connectedAt: Long, now: Long): Int =
    if (connectedAt <= 0L) 0 else ((now - connectedAt).coerceAtLeast(0L) / 1_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
