package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test

class NativePolicyLinksTest {
    @Test fun `exact user-provided document titles and https destinations`() {
        assertEquals(listOf("Tiome Child Safety Standards", "Tiome Privacy Policy"), NativePolicyLinks.links.map { it.title })
        assertEquals(listOf("https://www.denismedia.uk/tiome-child-safety-standards", "https://www.denismedia.uk/tiome-privacy-policy"), NativePolicyLinks.links.map { it.url })
    }
}
