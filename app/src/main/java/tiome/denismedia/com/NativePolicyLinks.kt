package tiome.denismedia.com

import android.content.Context
import android.content.Intent
import android.net.Uri

data class NativePolicyLink(val title: String, val url: String)

object NativePolicyLinks {
    val links = listOf(
        NativePolicyLink("Tiome Child Safety Standards", "https://www.denismedia.uk/tiome-child-safety-standards"),
        NativePolicyLink("Tiome Privacy Policy", "https://www.denismedia.uk/tiome-privacy-policy"),
    )

    /** No WebView, custom tab, forced package, or chooser: use the user's default browser. */
    fun open(context: Context, link: NativePolicyLink): Boolean {
        require(link in links)
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.url)).addCategory(Intent.CATEGORY_BROWSABLE))
        }.isSuccess
    }
}
