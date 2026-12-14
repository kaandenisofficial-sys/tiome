package tiome.denismedia.com

import org.junit.Assert.*
import org.junit.Test
import tiome.denismedia.com.data.*

class NativeDownloadContractTest {
    private val image = NativeChatMessage("m", "a_b", "a", "b", "A", "", "", "image", "https://example.invalid/photo.jpg", "", "image/jpeg", 1L, true, deleted = false, recalled = false, replyToText = "", replyToSender = "", reactions = emptyMap())
    @Test fun onlyReceivedUnlimitedVisualsAreGallerySaved() {
        assertTrue(nativeShouldSaveMessageToGallery(image, "b")); assertFalse(nativeShouldSaveMessageToGallery(image, "a"))
        assertFalse(nativeShouldSaveMessageToGallery(image.copy(type = "voice"), "b"))
        assertTrue(nativeCanArchiveMessage(image.copy(type = "voice"), "b"))
    }
    @Test fun limitedExpiredRemovedOrForeignContentIsNeverArchived() {
        for (limit in listOf(1, 2)) assertFalse(nativeCanArchiveMessage(image.copy(mediaViewLimit = limit), "b"))
        assertFalse(nativeCanArchiveMessage(image.copy(mediaExpired = true), "b"))
        assertFalse(nativeCanArchiveMessage(image.copy(recalled = true), "b"))
        assertFalse(nativeCanArchiveMessage(image.copy(deleted = true), "b"))
        assertFalse(nativeCanArchiveMessage(image.copy(deletedFor = listOf("b")), "b"))
        assertFalse(nativeCanArchiveMessage(image, "other"))
    }
}
