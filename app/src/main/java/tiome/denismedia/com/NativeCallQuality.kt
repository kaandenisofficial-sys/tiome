package tiome.denismedia.com

internal data class NativeVideoQuality(val height: Int, val width: Int, val bitrate: Int, val fps: Int = 30)
internal val nativeVideoQualities = listOf(
    NativeVideoQuality(144, 256, 90_000),
    NativeVideoQuality(240, 426, 180_000),
    NativeVideoQuality(360, 640, 420_000),
    NativeVideoQuality(480, 854, 800_000),
    NativeVideoQuality(720, 1280, 1_500_000),
)

internal fun nativeCaptureSize(quality: NativeVideoQuality, supported: List<Pair<Int, Int>>): Pair<Int, Int> =
    supported.filter { it.first >= quality.width && it.second >= quality.height }
        .minByOrNull { it.first.toLong() * it.second }
        ?: supported.maxByOrNull { it.first.toLong() * it.second }
        ?: (quality.width to quality.height)

internal fun nativeVoiceHealthDegraded(loss: Double, jitterSeconds: Double?): Boolean =
    (loss.isFinite() && loss >= .04) ||
        (jitterSeconds?.isFinite() == true && jitterSeconds >= .12)

/** Sample cumulative WebRTC work, without doing any work on each video frame. */
internal class NativeVideoProcessingBudget {
    private var previousSeconds: Double? = null
    private var previousFrames: Long? = null

    fun sample(seconds: Double?, frames: Long?, fps: Int): Boolean {
        if (seconds == null || !seconds.isFinite() || frames == null || frames < 0) return false
        val oldSeconds = previousSeconds
        val oldFrames = previousFrames
        previousSeconds = seconds
        previousFrames = frames
        if (oldSeconds == null || oldFrames == null || frames <= oldFrames || seconds < oldSeconds) return false
        return (seconds - oldSeconds) / (frames - oldFrames) > .85 / fps.coerceAtLeast(1)
    }
}

/** One camera session for the entire call; network adaptation only touches the video source/RTP. */
internal fun nativeCallCaptureQuality(lowRam: Boolean): NativeVideoQuality =
    nativeVideoQualities[if (lowRam) 2 else 4]

internal fun nativeLimitedVideoQuality(requested: NativeVideoQuality, maximumHeight: Int): NativeVideoQuality =
    nativeVideoQualities.lastOrNull { it.height <= minOf(requested.height, maximumHeight) }
        ?: nativeVideoQualities.first()

/** Receiver CPU pressure must constrain the REMOTE encoder, not this device's outgoing camera. */
internal class NativeReceiveVideoBudget {
    var maximumHeight = 720
        private set
    private var pressure = 0
    private var healthy = 0
    fun sample(decodeSlow: Boolean, hasFrames: Boolean, receivedHeight: Int): Int {
        if (!hasFrames) { pressure = 0; healthy = 0; return maximumHeight }
        if (decodeSlow) {
            healthy = 0
            if (++pressure >= 2) {
                val actual = minOf(maximumHeight, receivedHeight)
                maximumHeight = nativeVideoQualities.lastOrNull { it.height < actual }?.height ?: 144
                pressure = 0
            }
        } else {
            pressure = 0
            if (++healthy >= 10) {
                maximumHeight = nativeVideoQualities.firstOrNull { it.height > maximumHeight }?.height ?: 720
                healthy = 0
            }
        }
        return maximumHeight
    }
}

internal const val NATIVE_VIDEO_CONTROL_LABEL = "tiome-video-budget-v1"
internal fun nativeVideoBudgetMessage(height: Int): String = "v1:$height"
internal fun nativeParseVideoBudget(message: String): Int? = message.takeIf { it.length <= 16 }
    ?.removePrefix("v1:")?.toIntOrNull()?.takeIf { nativeVideoBudgetMessage(it) == message && nativeVideoQualities.any { q -> q.height == it } }

/** Ignore stale unreliable feedback; never retain a limit from a previous call. */
internal class NativeRemoteVideoBudget {
    private var height = 720
    private var updatedAt: Long? = null
    @Synchronized fun receive(value: Int, now: Long) { height = value; updatedAt = now }
    @Synchronized fun current(now: Long): Int = if (updatedAt?.let { now - it in 0L..12_000L } == true) height else 720
    @Synchronized fun reset() { height = 720; updatedAt = null }
}

/** Reserve speech bandwidth; sustained evidence, not one jitter spike, changes video resolution. */
internal class NativeCallQuality {
    var index = 2
        private set
    private var healthySamples = 0
    private var pressuredSamples = 0
    val current: NativeVideoQuality get() = nativeVideoQualities[index]

    fun sample(availableBitrate: Double?, loss: Double, roundTripSeconds: Double?, cpuLimited: Boolean, voiceDegraded: Boolean = false): NativeVideoQuality? {
        val budget = availableBitrate?.takeIf { it.isFinite() && it > 0 }?.let { it * .70 - 64_000 }
        val bandwidthIndex = budget?.let { value -> nativeVideoQualities.indexOfLast { it.bitrate <= value }.coerceAtLeast(0) }
        val congested = loss >= .08 || (roundTripSeconds ?: 0.0) >= .45 || cpuLimited || voiceDegraded
        val target = if (congested) minOf((index - 1).coerceAtLeast(0), bandwidthIndex ?: index)
            else bandwidthIndex ?: index
        val severe = voiceDegraded || loss >= .20 || (roundTripSeconds ?: 0.0) >= .9 ||
            (budget != null && budget < current.bitrate * .55)
        val next = if (target < index) {
            healthySamples = 0
            if (++pressuredSamples >= 2 || severe) { pressuredSamples = 0; target } else index
        }
        else if (target > index && loss < .03 && (roundTripSeconds ?: 0.0) < .25 && !voiceDegraded) {
            pressuredSamples = 0
            if (budget != null && budget >= nativeVideoQualities[index + 1].bitrate * 1.25) {
                if (++healthySamples >= 8) { healthySamples = 0; index + 1 } else index
            } else { healthySamples = 0; index }
        } else { healthySamples = 0; pressuredSamples = 0; index }
        if (next == index) return null
        index = next
        return current
    }
}
