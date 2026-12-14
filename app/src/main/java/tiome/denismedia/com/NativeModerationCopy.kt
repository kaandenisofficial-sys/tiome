package tiome.denismedia.com

/** Display-only branding: never alters stored evidence, decisions, penalties or API fields. */
internal object NativeModerationCopy {
    private val oldBrand = Regex("(?i)Tiome\\s+Moderatör|(?:yapay\\s+zeka|artificial\\s+intelligence|\\bAI\\b)(?:\\s+(?:moderatör|moderator|denetleyicimiz|reviewer|analizi|analysis))?")
    fun forDisplay(value: String, moderatorName: String = "Tiome Moderatör"): String = oldBrand.replace(value, moderatorName)
}
