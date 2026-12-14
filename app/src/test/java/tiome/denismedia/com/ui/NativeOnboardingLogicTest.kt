package tiome.denismedia.com.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tiome.denismedia.com.NativeUsernameAvailability

class NativeOnboardingLogicTest {
    @Test
    fun usernameNormalizationMatchesWebRules() {
        assertEquals("will.iam_9", normalizeOnboardingUsername("@@Will.Iam_9!?"))
        assertEquals("abcdefghij", normalizeOnboardingUsername("ABCDEFGHIJKLMN"))
    }

    @Test
    fun displayNameNormalizationCollapsesWhitespaceAndBoundsLength() {
        assertEquals("Ada Lovelace", normalizeOnboardingDisplayName("  Ada   Lovelace  "))
        assertEquals(32, normalizeOnboardingDisplayName("a".repeat(40)).length)
    }

    @Test
    fun transientUsernameErrorAllowsButtonOnlyForSameValidName() {
        assertTrue(
            isOnboardingUsernameSubmitEnabled(
                usernameValid = true,
                displayName = "Ada",
                checkedUsername = "ada",
                currentUsername = "ada",
                availability = NativeUsernameAvailability.Error,
            ),
        )
        assertFalse(
            isOnboardingUsernameSubmitEnabled(
                usernameValid = true,
                displayName = "Ada",
                checkedUsername = "old",
                currentUsername = "ada",
                availability = NativeUsernameAvailability.Error,
            ),
        )
        assertFalse(
            isOnboardingUsernameSubmitEnabled(
                usernameValid = true,
                displayName = "Ada",
                checkedUsername = "ada",
                currentUsername = "ada",
                availability = NativeUsernameAvailability.Taken,
            ),
        )
    }
}
