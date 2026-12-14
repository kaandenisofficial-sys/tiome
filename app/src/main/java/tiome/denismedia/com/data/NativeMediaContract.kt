package tiome.denismedia.com.data

import java.util.UUID

/** Keep files at the single filename depth allowed by the production Storage rules. */
internal fun nativeMediaStoragePath(uid: String, folder: String, kind: String, extension: String): String {
    require(uid.isNotBlank() && '/' !in uid) { "Invalid media owner." }
    require(folder in setOf("messages", "stories")) { "Invalid media folder." }
    require(kind in setOf("image", "video", "voice")) { "Invalid media kind." }
    require(extension.matches(Regex("[a-z0-9]{2,5}"))) { "Invalid media extension." }
    return "users/$uid/$folder/${kind}_${UUID.randomUUID()}.$extension"
}
