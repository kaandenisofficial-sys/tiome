package tiome.denismedia.com

import android.content.Context

/** Small persistent choices only; account data remains in Firebase. */
class NativeAppPreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("tiome-native-settings", Context.MODE_PRIVATE)

    fun themeMode(): NativeThemeMode = NativeThemeMode.Dark

    fun languageTag(): String = preferences.getString(KEY_LANGUAGE, "system")
        ?.trim()
        ?.ifBlank { "system" }
        ?.let { if (it == "tr") "tr-TR" else if (it == "en") "en-US" else it }
        ?: "system"

    fun saveTheme(mode: NativeThemeMode) {
        preferences.edit().putString(KEY_THEME, NativeThemeMode.Dark.name).apply()
    }

    fun saveLanguage(tag: String) {
        preferences.edit().putString(KEY_LANGUAGE, tag.trim().ifBlank { "system" }).apply()
    }

    private companion object {
        const val KEY_THEME = "theme"
        const val KEY_LANGUAGE = "language"
    }
}
