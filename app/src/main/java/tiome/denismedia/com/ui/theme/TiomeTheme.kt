@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package tiome.denismedia.com.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import tiome.denismedia.com.NativeThemeMode
import tiome.denismedia.com.R

private val TiomeBlack = Color(0xFF0A0A0A)
private val TiomeNearBlack = Color(0xFF171717)
private val TiomeWhite = Color(0xFFFFFFFF)
private val TiomeInk = Color(0xFF171717)
private val TiomeCanvas = Color.White
private val TiomePaper = Color(0xFFF5F5F5)
private val TiomeGrey = Color(0xFF737373)

internal val Playfair = FontFamily(
    Font(R.font.playfair_display, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.playfair_display_600, FontWeight.SemiBold),
    Font(R.font.playfair_display_700, FontWeight.Bold),
)
internal val OpenSans = FontFamily(
    Font(R.font.open_sans, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.open_sans_500, FontWeight.Medium),
    Font(R.font.open_sans_600, FontWeight.SemiBold),
    Font(R.font.open_sans_700, FontWeight.Bold),
)
private val Lato = FontFamily(Font(R.font.lato_bold, FontWeight.Bold))

private val DarkColors = darkColorScheme(
    primary = TiomeWhite,
    onPrimary = TiomeBlack,
    secondary = TiomePaper,
    onSecondary = TiomeBlack,
    background = TiomeBlack,
    onBackground = Color(0xFFF5F5F5),
    surface = TiomeNearBlack,
    onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF262626),
    onSurfaceVariant = Color(0xFFA3A3A3),
    outline = Color(0xFF333333),
    outlineVariant = Color(0xFF262626),
    error = Color(0xFFFFB4AB),
)

private val WebFontPadding = PlatformTextStyle(includeFontPadding = false)
private val WebLineHeight = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private val TiomeTypography = Typography(
    displayLarge = TextStyle(platformStyle = WebFontPadding, lineHeightStyle = WebLineHeight, fontFamily = Playfair, fontWeight = FontWeight.SemiBold, fontSize = 48.sp, lineHeight = 52.sp, letterSpacing = (-0.72).sp),
    displayMedium = TextStyle(platformStyle = WebFontPadding, lineHeightStyle = WebLineHeight, fontFamily = Playfair, fontWeight = FontWeight.SemiBold, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.54).sp),
    headlineLarge = TextStyle(platformStyle = WebFontPadding, lineHeightStyle = WebLineHeight, fontFamily = Playfair, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.45).sp),
    headlineMedium = TextStyle(platformStyle = WebFontPadding, lineHeightStyle = WebLineHeight, fontFamily = Playfair, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp, letterSpacing = (-0.36).sp),
    headlineSmall = TextStyle(platformStyle = WebFontPadding, lineHeightStyle = WebLineHeight, fontFamily = Playfair, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(platformStyle = WebFontPadding, lineHeightStyle = WebLineHeight, fontFamily = Lato, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 25.sp, letterSpacing = 0.sp),
    titleMedium = TextStyle(platformStyle = WebFontPadding, lineHeightStyle = WebLineHeight, fontFamily = Lato, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = 0.sp),
    titleSmall = TextStyle(platformStyle = WebFontPadding, lineHeightStyle = WebLineHeight, fontFamily = Lato, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
    bodyLarge = TextStyle(platformStyle = WebFontPadding, lineHeightStyle = WebLineHeight, fontFamily = OpenSans, fontSize = 16.sp, lineHeight = 23.sp, letterSpacing = 0.sp),
    bodyMedium = TextStyle(platformStyle = WebFontPadding, lineHeightStyle = WebLineHeight, fontFamily = OpenSans, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
    bodySmall = TextStyle(platformStyle = WebFontPadding, lineHeightStyle = WebLineHeight, fontFamily = OpenSans, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.sp),
    labelLarge = TextStyle(platformStyle = WebFontPadding, lineHeightStyle = WebLineHeight, fontFamily = OpenSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
    labelMedium = TextStyle(platformStyle = WebFontPadding, lineHeightStyle = WebLineHeight, fontFamily = OpenSans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.sp),
    labelSmall = TextStyle(platformStyle = WebFontPadding, lineHeightStyle = WebLineHeight, fontFamily = OpenSans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.5.sp, letterSpacing = 0.sp),
)

@Composable
fun TiomeNativeTheme(mode: NativeThemeMode, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = TiomeTypography,
        content = content,
    )
}
