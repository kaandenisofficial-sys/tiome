package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test

class NativeModerationCopyTest {
    @Test fun oldTurkishHeaderUsesTiomeBrand() {
        assertEquals("Tiome Moderatör: Kanıt yetersiz.", NativeModerationCopy.forDisplay("Yapay Zeka Analizi: Kanıt yetersiz."))
    }
    @Test fun englishAiReviewerIsRebrandedWithoutLosingVerdict() {
        assertEquals("Tiome Moderatör: Threat verified.", NativeModerationCopy.forDisplay("AI Reviewer: Threat verified."))
    }
    @Test fun unrelatedWordsAndDecisionAreUnchanged() {
        val text = "Cairo: No ban without evidence."
        assertEquals(text, NativeModerationCopy.forDisplay(text))
    }
}
