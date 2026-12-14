package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test

class NativeCallQualityTest {
    @Test fun cameraDoesNotChooseAnUndersizedFormatAndCrop144pDownTo100p() {
        assertEquals(320 to 240, nativeCaptureSize(nativeVideoQualities.first(), listOf(176 to 144, 320 to 240, 1280 to 720)))
        assertEquals(1280 to 720, nativeCaptureSize(nativeVideoQualities.last(), listOf(320 to 240, 1280 to 720)))
    }
    @Test fun videoRangeAndInitialBudget() {
        assertEquals(144, nativeVideoQualities.first().height)
        assertEquals(720, nativeVideoQualities.last().height)
        assertEquals(360, NativeCallQuality().current.height)
    }
    @Test fun videoCadenceIsSmoothButCappedForDeviceAndNetworkLoad() {
        assertEquals(30, NativeCallQuality().current.fps)
        assertTrue(nativeVideoQualities.all { it.fps == 30 })
    }
    @Test fun voiceBandwidthIsReservedAndWeakNetworkDropsQuickly() {
        val policy = NativeCallQuality()
        assertEquals(144, policy.sample(150_000.0, 0.0, .1, false)?.height)
        repeat(5) { policy.sample(20_000.0, .2, .9, false) }
        assertEquals(144, policy.current.height)
    }
    @Test fun recoveringNetworkDoesNotOscillateAndReaches720() {
        val policy = NativeCallQuality()
        repeat(7) { assertNull(policy.sample(4_000_000.0, 0.0, .05, false)) }
        assertEquals(480, policy.sample(4_000_000.0, 0.0, .05, false)?.height)
        repeat(8) { policy.sample(4_000_000.0, 0.0, .05, false) }
        assertEquals(720, policy.current.height)
        repeat(6) { assertNull(policy.sample(4_000_000.0, 0.0, .05, false)) }
    }
    @Test fun lossOrCpuPressureLowersVideoInsteadOfAudio() {
        val lossPolicy = NativeCallQuality()
        assertNull(lossPolicy.sample(null, .10, .05, false))
        assertEquals(240, lossPolicy.sample(null, .10, .05, false)?.height)
        val cpuPolicy = NativeCallQuality()
        assertNull(cpuPolicy.sample(null, 0.0, .05, true))
        assertEquals(240, cpuPolicy.sample(null, 0.0, .05, true)?.height)
    }
    @Test fun missingOrInvalidNetworkStatsDoNotForceAnUpgrade() {
        val policy = NativeCallQuality()
        repeat(5) { assertNull(policy.sample(Double.NaN, 0.0, null, false)) }
        assertEquals(360, policy.current.height)
    }
    @Test fun poorVoiceReceptionDropsVideoBeforeFurtherHarmingSpeech() {
        val policy = NativeCallQuality()
        assertEquals(240, policy.sample(4_000_000.0, 0.0, .05, false, voiceDegraded = true)?.height)
        repeat(5) { policy.sample(4_000_000.0, 0.0, .05, false, voiceDegraded = true) }
        assertEquals(144, policy.current.height)
    }
    @Test fun voiceHealthUsesSpeechSensitiveLossAndJitterThresholds() {
        assertFalse(nativeVoiceHealthDegraded(.02, .04))
        assertTrue(nativeVoiceHealthDegraded(.05, .04))
        assertTrue(nativeVoiceHealthDegraded(.01, .15))
        assertFalse(nativeVoiceHealthDegraded(Double.NaN, Double.NaN))
    }
    @Test fun processingPressureUsesFrameDeltasAndHandlesCounterReset() {
        val budget = NativeVideoProcessingBudget()
        assertFalse(budget.sample(2.0, 100, 30))
        assertFalse(budget.sample(2.2, 130, 30))
        assertTrue(budget.sample(3.2, 150, 30))
        assertFalse(budget.sample(.1, 2, 30))
        assertFalse(budget.sample(Double.NaN, 3, 30))
    }

    @Test fun isolatedRttSpikesDoNotReconfigureEncoderOrCamera() {
        val policy = NativeCallQuality()
        repeat(40) { index ->
            assertNull(policy.sample(4_000_000.0, 0.0, if (index % 4 == 0) .5 else .05, false))
        }
        assertEquals(360, policy.current.height)
    }

    @Test fun severeCongestionStillProtectsSpeechImmediately() {
        assertEquals(240, NativeCallQuality().sample(null, .25, .05, false)?.height)
        assertEquals(240, NativeCallQuality().sample(null, 0.0, 1.0, false)?.height)
    }

    @Test fun cameraPlanIsChosenBeforeStartingTheCallNotOnEveryQualityChange() {
        assertEquals(720, nativeCallCaptureQuality(false).height)
        assertEquals(360, nativeCallCaptureQuality(true).height)
        repeat(100) { assertEquals(720, nativeCallCaptureQuality(false).height) }
    }

    @Test fun peerAndDeviceLimitsNeverUpsampleOrIncreaseTheRequestedNetworkBudget() {
        assertEquals(240, nativeLimitedVideoQuality(nativeVideoQualities.last(), 240).height)
        assertEquals(144, nativeLimitedVideoQuality(nativeVideoQualities.first(), 720).height)
        assertEquals(360, nativeLimitedVideoQuality(nativeVideoQualities.last(), 400).height)
    }

    @Test fun receiverPressureLowersRemoteBudgetAndRecoversGradually() {
        val receiver = NativeReceiveVideoBudget()
        assertEquals(720, receiver.sample(true, true, 720))
        assertEquals(480, receiver.sample(true, true, 720))
        assertEquals(480, receiver.sample(true, true, 480))
        assertEquals(360, receiver.sample(true, true, 480))
        repeat(9) { assertEquals(360, receiver.sample(false, true, 360)) }
        assertEquals(480, receiver.sample(false, true, 360))
    }

    @Test fun receiveBudgetDoesNotTreatMissingFramesAsCpuEvidenceOrAsRecovery() {
        val receiver = NativeReceiveVideoBudget()
        receiver.sample(true, true, 720)
        repeat(20) { assertEquals(720, receiver.sample(true, false, 720)) }
        receiver.sample(true, true, 144); receiver.sample(true, true, 144)
        repeat(20) { assertEquals(144, receiver.sample(false, false, 144)) }
    }

    @Test fun receiverUsesTheActualDecodedResolutionNotTheUnrelatedLocalCamera() {
        val receiver = NativeReceiveVideoBudget()
        receiver.sample(true, true, 360)
        assertEquals(240, receiver.sample(true, true, 360))
        assertEquals(360, NativeCallQuality().current.height)
    }

    @Test fun videoControlAcceptsOnlyTheVersionedBoundedKnownPresets() {
        for (q in nativeVideoQualities) assertEquals(q.height, nativeParseVideoBudget(nativeVideoBudgetMessage(q.height)))
        for (bad in listOf("240", "v1:999999", "v1:1080", "v1:0240", "v1:-1", "v1:240 ", "v2:240", "v1:" + "9".repeat(32)))
            assertNull(nativeParseVideoBudget(bad))
    }

    @Test fun lostControlMessagesExpireAndANewCallDoesNotInheritPreviousCpuLimits() {
        val budget = NativeRemoteVideoBudget()
        assertEquals(720, budget.current(0))
        budget.receive(240, 100)
        assertEquals(240, budget.current(12_100))
        assertEquals(720, budget.current(12_101))
        budget.receive(144, 13_000); budget.reset()
        assertEquals(720, budget.current(13_001))
    }
}
