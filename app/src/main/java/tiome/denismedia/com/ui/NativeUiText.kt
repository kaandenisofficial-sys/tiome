package tiome.denismedia.com.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import tiome.denismedia.com.NativeI18n
import java.util.Locale

internal val LocalTiomeLanguage = staticCompositionLocalOf { "system" }

@Composable
internal fun tiomeUiLocale(): Locale = Locale.forLanguageTag(NativeI18n.resolvedTag(LocalTiomeLanguage.current))

@Composable
internal fun TiomeLanguageProvider(languageTag: String, content: @Composable () -> Unit) {
    val direction = if (NativeI18n.isRtl(languageTag)) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(
        LocalTiomeLanguage provides languageTag,
        LocalLayoutDirection provides direction,
        content = content,
    )
}

@Composable
internal fun tr(source: String): String = NativeI18n.text(
    context = LocalContext.current,
    languageTag = LocalTiomeLanguage.current,
    value = source,
)

@Composable
internal fun tr(source: String, vararg replacements: Pair<String, Any>): String {
    var value = tr(source)
    replacements.forEach { (key, replacement) -> value = value.replace("{{$key}}", replacement.toString()) }
    return value
}
