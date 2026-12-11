package com.salati.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.salati.app.R
import com.salati.app.domain.model.ThemeMode

val Emerald = Color(0xFF0F5C4D)
val EmeraldLight = Color(0xFF7FD6BF)
val Gold = Color(0xFFC9A253)
val GoldLight = Color(0xFFE8CB8A)

private val LightColors = lightColorScheme(
    primary = Emerald,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEDE3),
    onPrimaryContainer = Color(0xFF00201A),
    secondary = Color(0xFF8A6A2B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6E4BF),
    onSecondaryContainer = Color(0xFF2B1F00),
    tertiary = Color(0xFF3F6374),
    background = Color(0xFFF7F8F5),
    onBackground = Color(0xFF191C1B),
    surface = Color(0xFFF7F8F5),
    onSurface = Color(0xFF191C1B),
    surfaceVariant = Color(0xFFDCE5E0),
    onSurfaceVariant = Color(0xFF404945),
    surfaceContainer = Color(0xFFEDF1EE),
    surfaceContainerHigh = Color(0xFFE6ECE8),
    outline = Color(0xFF707975),
)

private val DarkColors = darkColorScheme(
    primary = EmeraldLight,
    onPrimary = Color(0xFF00382D),
    primaryContainer = Color(0xFF0F5C4D),
    onPrimaryContainer = Color(0xFFCDEDE3),
    secondary = GoldLight,
    onSecondary = Color(0xFF3F2E00),
    secondaryContainer = Color(0xFF5C4512),
    onSecondaryContainer = Color(0xFFF6E4BF),
    tertiary = Color(0xFFA7CCDF),
    background = Color(0xFF0B1412),
    onBackground = Color(0xFFE0E4E1),
    surface = Color(0xFF0B1412),
    onSurface = Color(0xFFE0E4E1),
    surfaceVariant = Color(0xFF26302D),
    onSurfaceVariant = Color(0xFFBFC9C4),
    surfaceContainer = Color(0xFF151F1C),
    surfaceContainerHigh = Color(0xFF1C2724),
    outline = Color(0xFF89938F),
)

val PlexArabic = FontFamily(
    Font(R.font.plex_arabic_regular, FontWeight.Normal),
    Font(R.font.plex_arabic_medium, FontWeight.Medium),
    Font(R.font.plex_arabic_bold, FontWeight.Bold),
)

/** Uthmani script font for Quran text. */
val QuranFont = FontFamily(Font(R.font.amiri_quran, FontWeight.Normal))

private val base = Typography()
private val AppTypography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = PlexArabic),
    displayMedium = base.displayMedium.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Bold),
    displaySmall = base.displaySmall.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Bold),
    headlineLarge = base.headlineLarge.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Bold),
    headlineMedium = base.headlineMedium.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Medium),
    titleLarge = base.titleLarge.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Medium),
    titleSmall = base.titleSmall.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Medium),
    bodyLarge = base.bodyLarge.copy(fontFamily = PlexArabic),
    bodyMedium = base.bodyMedium.copy(fontFamily = PlexArabic),
    bodySmall = base.bodySmall.copy(fontFamily = PlexArabic),
    labelLarge = base.labelLarge.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Medium),
    labelMedium = base.labelMedium.copy(fontFamily = PlexArabic, fontWeight = FontWeight.Medium),
    labelSmall = base.labelSmall.copy(fontFamily = PlexArabic),
)

val QuranTextStyle = TextStyle(fontFamily = QuranFont, fontSize = 26.sp, lineHeight = 52.sp)

@Composable
fun SalatiTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, typography = AppTypography, content = content)
}
